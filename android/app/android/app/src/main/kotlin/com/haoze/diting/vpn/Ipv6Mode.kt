package com.haoze.diting.vpn

import android.content.Context
import android.net.ConnectivityManager

internal enum class Ipv6Mode(val wire: String) {
    IPV4("ipv4"),
    AUTO("auto"),
    IPV6("ipv6");

    companion object {
        fun fromWire(raw: String?): Ipv6Mode =
            entries.firstOrNull { it.wire == raw?.trim()?.lowercase() } ?: IPV4
    }
}

internal data class Ipv6Plan(
    val tunnelIpv6: Boolean,
    val blockIpv6: Boolean,
    val preferIpv6: Boolean,
)

internal object Ipv6Policy {
    fun resolve(mode: Ipv6Mode, hasRoutableIpv6: Boolean, clat: Boolean): Ipv6Plan {
        val tunnel = clat || (mode != Ipv6Mode.IPV4 && hasRoutableIpv6)
        return Ipv6Plan(
            tunnelIpv6 = tunnel,
            blockIpv6 = !tunnel,
            preferIpv6 = tunnel && mode == Ipv6Mode.IPV6,
        )
    }

    fun hasRoutableIpv6(context: Context): Boolean = runCatching {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        NetworkTopology.currentPhysicalLink(manager)?.let(NetworkTopology::hasRoutableIpv6) == true
    }.getOrDefault(false)
}
