package com.haoze.diting.vpn

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.RouteInfo
import android.os.Build
import java.net.Inet4Address
import java.net.Inet6Address

internal object NetworkTopology {
    /** Android 464XLAT 使用的固定 CLAT 地址（192.0.0.4/29）。 */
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

    /** 有可用 IPv6 地址和单播默认路由；直连网段不能证明 IPv6 外网可达。 */
    fun hasRoutableIpv6(link: LinkProperties): Boolean =
        hasGlobalIpv6(link) && link.routes.any { route ->
            val address = route.destination.address
            address is Inet6Address && route.isDefaultRoute && route.type == RouteInfo.RTN_UNICAST
        }

    /**
     * 物理网络是否只在 CLAT 之上提供 IPv4：有全局 IPv6、没有原生 IPv4，
     * 且存在 NAT64 前缀或 192.0.0.4/29 / v4- 虚拟接口。
     */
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
