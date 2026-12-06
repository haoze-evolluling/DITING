package com.haoze.diting.server

import android.content.Context
import android.net.ConnectivityManager
import java.net.Inet6Address

internal object LocalDnsIpv6 {
    fun activeNetworkUsesIpv6Dns(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val link = runCatching { manager.getLinkProperties(network) }.getOrNull() ?: return false
        return link.dnsServers.any { it is Inet6Address }
    }
}
