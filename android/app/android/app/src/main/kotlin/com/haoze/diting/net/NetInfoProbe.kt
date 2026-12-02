package com.haoze.diting.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import java.net.Inet4Address
import java.net.Inet6Address

internal object NetInfoProbe {

    fun snapshot(context: Context): Map<String, Any?> {
        val manager = runCatching {
            context.getSystemService(ConnectivityManager::class.java)
        }.getOrNull() ?: return empty()

        return runCatching { read(manager) }.getOrDefault(empty())
    }

    @Suppress("DEPRECATION")
    private fun read(manager: ConnectivityManager): Map<String, Any?> {
        val networks = manager.allNetworks.toList()
        val vpnActive = networks.any { network ->
            manager.getNetworkCapabilities(network)
                ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }

        val active = manager.activeNetwork
        val candidate = if (active != null && isPhysical(manager, active)) {
            active
        } else {
            networks.firstOrNull { network ->
                network != active &&
                    isPhysical(manager, network) &&
                    manager.getNetworkCapabilities(network)
                        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            } ?: networks.firstOrNull { isPhysical(manager, it) }
        } ?: return empty(vpnActive = vpnActive)

        val link = manager.getLinkProperties(candidate) ?: return empty(vpnActive = vpnActive)

        val ipv4 = mutableListOf<String>()
        val ipv6 = mutableListOf<String>()
        link.linkAddresses.forEach { linkAddress ->
            val address = linkAddress.address
            if (address.isLoopbackAddress) return@forEach
            val host = address.hostAddress ?: return@forEach
            when (address) {
                is Inet4Address -> ipv4.add(host)
                is Inet6Address -> if (!address.isLinkLocalAddress) ipv6.add(host)
            }
        }

        return mapOf(
            "interfaceName" to (link.interfaceName ?: ""),
            "localIpv4" to (ipv4.firstOrNull() ?: ""),
            "localIpv6" to ipv6.firstOrNull(),
            "dnsServers" to link.dnsServers.mapNotNull { it.hostAddress },
            "gateway" to link.routes.firstOrNull { it.gateway != null }?.gateway?.hostAddress,
            "vpnActive" to vpnActive,
            "privateDns" to privateDnsLabel(link),
        )
    }

    private fun privateDnsLabel(link: LinkProperties): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return "off"
        val active = runCatching { link.isPrivateDnsActive }.getOrDefault(false)
        if (!active) return "off"
        val name = runCatching { link.privateDnsServerName }.getOrNull()
        return if (name.isNullOrEmpty()) "opportunistic" else "hostname"
    }

    private fun isPhysical(manager: ConnectivityManager, network: Network): Boolean {
        val caps = manager.getNetworkCapabilities(network) ?: return false
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return false
        return caps.hasPhysicalTransport()
    }

    private fun empty(vpnActive: Boolean = false): Map<String, Any?> = mapOf(
        "interfaceName" to "",
        "localIpv4" to "",
        "localIpv6" to null,
        "dnsServers" to emptyList<String>(),
        "gateway" to null,
        "vpnActive" to vpnActive,
        "privateDns" to "off",
    )
}

/** 是否由 Wi-Fi / 蜂窝 / 以太网承载。 */
internal fun NetworkCapabilities.hasPhysicalTransport(): Boolean =
    hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
        hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
