package com.haoze.diting.vpn

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities

internal data class PhysicalNetwork(
    val network: Network,
    val capabilities: NetworkCapabilities,
    val link: LinkProperties,
) {
    val validated: Boolean
        get() = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

/** VPN 成为 activeNetwork 后，不能再靠 allNetworks 的枚举顺序决定物理出口。 */
internal object PhysicalNetworkSelection {
    fun select(candidates: Collection<PhysicalNetwork>, active: Network?): PhysicalNetwork? {
        val physical = candidates.filter {
            val caps = it.capabilities
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        }
        val usable = physical.filter { it.validated }.ifEmpty { physical }
        usable.firstOrNull { it.network == active }?.let { return it }
        return usable.minWithOrNull(compareBy<PhysicalNetwork> {
            when {
                it.capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 0
                it.capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 1
                else -> 2
            }
        }.thenBy { it.network.networkHandle })
    }

    fun current(manager: ConnectivityManager): PhysicalNetwork? = select(
        manager.allNetworks.mapNotNull { network ->
            val caps = manager.getNetworkCapabilities(network) ?: return@mapNotNull null
            val link = manager.getLinkProperties(network) ?: return@mapNotNull null
            PhysicalNetwork(network, caps, link)
        },
        manager.activeNetwork,
    )
}
