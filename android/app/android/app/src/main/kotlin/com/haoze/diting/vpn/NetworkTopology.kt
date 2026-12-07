package com.haoze.diting.vpn

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.os.Build
import java.net.Inet4Address
import java.net.Inet6Address

internal object NetworkTopology {
    const val CLAT_ADDRESS = "192.0.0.4"

    fun currentPhysicalLink(manager: ConnectivityManager): LinkProperties? =
        PhysicalNetworkSelection.current(manager)?.link

    fun hasGlobalIpv6(link: LinkProperties): Boolean =
        link.linkAddresses.any { linkAddress ->
            val address = linkAddress.address
            address is Inet6Address &&
                !address.isAnyLocalAddress &&
                !address.isLoopbackAddress &&
                !address.isLinkLocalAddress &&
                !address.isMulticastAddress
        }

    fun hasRoutableIpv6(link: LinkProperties): Boolean =
        hasGlobalIpv6(link) && link.routes.any { route ->
            val address = route.destination.address
            // isDefaultRoute already excludes non-unicast routes on every supported API.
            address is Inet6Address && route.isDefaultRoute
        }

    fun clatOnly(link: LinkProperties): Boolean {
        if (!hasGlobalIpv6(link)) return false
        val nativeIpv4 = link.linkAddresses.any { linkAddress ->
            val address = linkAddress.address
            address is Inet4Address &&
                !address.isAnyLocalAddress &&
                !address.isLoopbackAddress &&
                !address.isLinkLocalAddress &&
                address.hostAddress != CLAT_ADDRESS
        }
        if (nativeIpv4) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && link.nat64Prefix != null) {
            return true
        }
        val clatAddress = link.linkAddresses.any { linkAddress ->
            linkAddress.address.hostAddress == CLAT_ADDRESS && linkAddress.prefixLength == 29
        }
        val clatRoute = link.routes.any { route ->
            route.`interface`?.startsWith("v4-") == true
        }
        return clatAddress || clatRoute
    }
}
