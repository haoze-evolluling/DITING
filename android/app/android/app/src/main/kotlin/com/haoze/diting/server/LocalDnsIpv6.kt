package com.haoze.diting.server

import android.content.Context
import android.net.ConnectivityManager
import java.net.Inet6Address

/**
 * 本机 DNS 路径探测：当前生效网络是否下发 IPv6 DNS 服务器。
 *
 * Android 会优先使用网络下发的 IPv6 DNS。内核缺少 `ip6tables nat`
 * （`CONFIG_IP6_NF_NAT` 未编译）时无法重定向 IPv6 查询，这部分本机 DNS
 * 会完全绕过接管与日志。这里只做判断，供状态与界面提示使用，不修改
 * 系统网络配置，也不像旧版那样封禁 IPv6 DNS（netd 会把拒绝当作内部错误，
 * 可能持续选中被拒的服务器导致整机解析中断）。
 */
internal object LocalDnsIpv6 {
    fun activeNetworkUsesIpv6Dns(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val link = runCatching { manager.getLinkProperties(network) }.getOrNull() ?: return false
        return link.dnsServers.any { it is Inet6Address }
    }
}
