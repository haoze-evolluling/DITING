package com.haoze.diting.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.util.Log
import com.haoze.diting.engine.Engine
import com.haoze.diting.platform.mainThreadHandler

internal class UnderlyingNetworkMonitor(
    context: Context,
    private val service: VpnService,
    private val onChanged: (State, Boolean) -> Unit,
) {
    data class State(
        val networkKey: Long,
        val dnsServers: List<String>,
        val routableIpv6: Boolean,
        val clatOnly: Boolean,
    )

    private val handler = mainThreadHandler()
    private val connectivity = context.applicationContext
        .getSystemService(ConnectivityManager::class.java)
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var lastNetwork: Network? = null
    private var boundNetwork: Network? = null
    private var lastState: State? = null
    private var lastLink: LinkProperties? = null
    private var lastValidated = false
    private val capabilities = mutableMapOf<Network, NetworkCapabilities>()
    private val links = mutableMapOf<Network, LinkProperties>()

    val currentState: State? get() = lastState

    fun rebind() {
        boundNetwork = null
        lastNetwork?.let(::bindUnderlying)
    }

    fun start() {
        if (callback != null) return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = Unit

            override fun onLost(network: Network) {
                if (callback !== this) return
                capabilities.remove(network)
                links.remove(network)
                refresh()
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                if (callback !== this) return
                links[network] = linkProperties
                refresh()
            }

            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities,
            ) {
                if (callback !== this) return
                this@UnderlyingNetworkMonitor.capabilities[network] = NetworkCapabilities(capabilities)
                refresh()
            }
        }
        val manager = connectivity
        if (manager == null) {
            Log.w(TAG, "ConnectivityManager unavailable; system DNS fallback stays static")
            return
        }
        manager.allNetworks.forEach { network ->
            manager.getNetworkCapabilities(network)?.let { capabilities[network] = it }
            manager.getLinkProperties(network)?.let { links[network] = it }
        }
        runCatching { manager.registerNetworkCallback(request, cb, handler) }
            .onSuccess { callback = cb }
            .onFailure { Log.w(TAG, "registerNetworkCallback failed; polling stays off", it) }
        refresh()
    }

    fun stop() {
        callback?.let { cb -> runCatching { connectivity?.unregisterNetworkCallback(cb) } }
        callback = null
        lastNetwork = null
        boundNetwork = null
        lastState = null
        lastLink = null
        lastValidated = false
        capabilities.clear()
        links.clear()
    }

    private fun refresh() {
        val manager = connectivity ?: return
        val selected = PhysicalNetworkSelection.select(
            capabilities.mapNotNull { (network, caps) ->
                links[network]?.let { PhysicalNetwork(network, caps, it) }
            },
            manager.activeNetwork,
        )
        if (selected == null) {
            if (lastState == null) return
            runCatching { service.setUnderlyingNetworks(null) }
                .onFailure { Log.w(TAG, "clear underlying networks failed", it) }
            lastNetwork = null
            boundNetwork = null
            lastState = null
            lastLink = null
            lastValidated = false
            onChanged(State(0, emptyList(), false, false), true)
            return
        }
        val physical = selected.network
        val link = selected.link
        val previousLink = lastLink
        val routeChanged = previousLink != null &&
            (previousLink.interfaceName != link.interfaceName ||
                previousLink.linkAddresses != link.linkAddresses || previousLink.routes != link.routes)
        val recovered = selected.validated && !lastValidated
        val networkChanged = physical != lastNetwork || routeChanged || recovered
        if (physical != boundNetwork) {
            bindUnderlying(physical)
        }
        lastNetwork = physical
        lastLink = link
        lastValidated = selected.validated
        val state = State(
            networkKey = physical.networkHandle,
            dnsServers = dnsServersOf(link),
            routableIpv6 = NetworkTopology.hasRoutableIpv6(link),
            clatOnly = NetworkTopology.clatOnly(link),
        )
        if (state == lastState && !networkChanged) return
        lastState = state
        onChanged(state, networkChanged)
    }

    private fun bindUnderlying(network: Network) {
        runCatching { service.setUnderlyingNetworks(arrayOf(network)) }
            .onSuccess { applied ->
                if (applied) boundNetwork = network
                else Log.w(TAG, "setUnderlyingNetworks rejected; retry on next callback")
            }
            .onFailure { Log.w(TAG, "setUnderlyingNetworks failed", it) }
    }

    private fun dnsServersOf(link: LinkProperties): List<String> =
        link.dnsServers.mapNotNull { address ->
            when {
                address.isAnyLocalAddress -> null
                address.isLoopbackAddress -> null
                address.isLinkLocalAddress -> null
                else -> address.hostAddress?.substringBefore('%')?.takeIf { it.isNotBlank() }
            }
        }.distinct()

    companion object {
        private const val TAG = "UnderlyingNetworkMonitor"
    }
}

internal fun UnderlyingNetworkMonitor.State.applyTo(engine: Engine, networkChanged: Boolean) {
    engine.setSystemDns(dnsServers.joinToString("\n"))
    engine.resetResolverHealth()
    if (networkChanged) engine.resetDataPlane()
}
