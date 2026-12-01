package com.haoze.diting.server

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import com.haoze.diting.platform.singleThreadExecutor
import java.util.concurrent.TimeUnit

/**
 * 当前生效 VPN 网络的属主 UID。
 *
 * 代理类 VPN（Clash、Surge 等）会通过本机 socket 向上游 DNS 发起查询。若本机
 * DNS 接管把这些查询也重定向回内核，内核的上游查询又会进入 VPN 隧道、再次被
 * VPN 的 DNS 劫持，形成无法收敛的环路，两边只能等到超时。规则脚本需要按这个
 * UID 放行，才能在“Root 本机接管 + 其它 VPN”同时运行时保持解析可用。
 *
 * 归属来源分两级：
 * 1. [NetworkCapabilities.getOwnerUid]（Android 11+）只对本应用拥有的网络公开，
 *    别人的 VPN 会脱敏，因此通常拿不到；
 * 2. 拿不到时用 Root 执行 `dumpsys connectivity`，从当前 VPN 网络的
 *    `NetworkAgentInfo` 里读取 `OwnerUid`。结果按 VPN 网络句柄缓存，只在
 *    VPN 连上/断开或失败重试时才真正执行一次。
 */
internal object VpnOwner {
    private const val PROBE_TIMEOUT_MS = 3_000L
    private const val RETRY_INTERVAL_MS = 15_000L

    private val OWNER_UID = Regex("OwnerUid: (\\d+)")

    private val lock = Any()
    private var probedHandle = Long.MIN_VALUE
    private var knownUid = -1
    private var attemptedAt = 0L

    fun activeUid(context: Context): Int = synchronized(lock) {
        val vpn = activeVpnNetwork(context)
        if (vpn == null) {
            reset()
            return -1
        }
        val (handle, capabilities) = vpn
        if (handle == probedHandle && knownUid > 0) return knownUid
        val now = SystemClock.elapsedRealtime()
        if (handle == probedHandle && now - attemptedAt < RETRY_INTERVAL_MS) return -1
        probedHandle = handle
        attemptedAt = now
        val fromApi = publicOwnerUid(context, capabilities)
        knownUid = if (fromApi > 0) {
            fromApi
        } else {
            rootOwnerUid().takeIf { usable(context, it) } ?: -1
        }
        return knownUid
    }

    private fun usable(context: Context, uid: Int): Boolean =
        uid > 0 && uid != context.applicationInfo.uid

    private fun reset() {
        probedHandle = Long.MIN_VALUE
        knownUid = -1
        attemptedAt = 0L
    }

    private fun activeVpnNetwork(context: Context): Pair<Long, NetworkCapabilities>? {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val networks = buildList {
            manager.activeNetwork?.let(::add)
            addAll(manager.allNetworks)
        }
        for (network in networks) {
            val capabilities = manager.getNetworkCapabilities(network) ?: continue
            if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            return network.networkHandle to capabilities
        }
        return null
    }

    /** 只在本应用拥有的 VPN 网络上才有值，第三方 VPN 会被系统清空。 */
    private fun publicOwnerUid(context: Context, capabilities: NetworkCapabilities): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return -1
        val uid = capabilities.ownerUid
        return if (usable(context, uid)) uid else -1
    }

    private fun rootOwnerUid(): Int = runCatching {
        val process = ProcessBuilder(
            "su",
            "-c",
            "dumpsys connectivity | grep -m1 'VpnTransportInfo.*OwnerUid: [0-9]'",
        ).start()
        val reader = singleThreadExecutor("diting-vpn-owner")
        try {
            val dump = reader
                .submit<String> { process.inputStream.bufferedReader().readText() }
                .get(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            parseOwnerUid(dump)
        } finally {
            reader.shutdownNow()
            runCatching { process.destroy() }
        }
    }.getOrDefault(-1)

    /** 从 `NetworkAgentInfo` 文本行里取出 `OwnerUid`；供单元测试复用。 */
    internal fun parseOwnerUid(dump: String): Int = dump
        .lineSequence()
        .firstOrNull { it.contains("VpnTransportInfo") && OWNER_UID.containsMatchIn(it) }
        ?.let { OWNER_UID.find(it)?.groupValues?.getOrNull(1) }
        ?.toIntOrNull()
        ?.takeIf { it > 0 }
        ?: -1
}
