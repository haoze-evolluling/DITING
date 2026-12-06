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

/**
 * 跟踪 VPN 底层的物理网络：把当前网络下发的 DNS 交给引擎做兜底，
 * 并在切换时告知系统 underlying network，避免沿用手抓网络留下的解析链路。
 */
internal class UnderlyingNetworkMonitor(
    context: Context,
    private val service: VpnService,
    /** 网络/DNS 变化时回调；第二个参数表示旧连接是否必须下线；networkKey=0 表示断网。 */
    private val onChanged: (State, Boolean) -> Unit,
) {
    data class State(
        val networkKey: Long,
        val dnsServers: List<String>,
        /** 当前链路是否具备可路由 IPv6；地址/路由变化时 IPv6 策略需要重算。 */
        val routableIpv6: Boolean,
        /** 当前链路是否只在 CLAT 上提供 IPv4；决定隧道是否必须保留 IPv6。 */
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

    /** Builder.establish 会替换 VPN 配置，热切 TUN 后重新声明底层出口。 */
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
            // 等 capabilities 和 link 回调齐全再选出口，避免回调内同步查询读到旧快照。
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
        // 同步读取仅用于启动快照；后续完全使用系统回调携带的状态。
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
            // 断网必须清除旧出口和比较基线；同一 Network 恢复时也要重新建连。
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
        // networkKey 参与相等判断：即使新老网络下发的 DNS 相同，切换本身也要通知引擎。
        // IPv6 可用性与 CLAT 形态同样参与比较：同一网络原地获得/失去 IPv6 时，
        // 也必须让上层重算策略，否则隧道与 DNS 会停在旧形态。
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

/**
 * 把当前物理网络状态写入引擎；网络切换后重置上游健康度与加密连接池，
 * 并下线旧链路上的所有数据面连接，避免继续复用已失效的 socket。
 */
internal fun UnderlyingNetworkMonitor.State.applyTo(engine: Engine, networkChanged: Boolean) {
    engine.setSystemDns(dnsServers.joinToString("\n"))
    engine.resetResolverHealth()
    if (networkChanged) engine.resetDataPlane()
}
