package com.haoze.diting.foregroundbackground

import android.content.Context
import com.haoze.diting.networkpages.WorkModePrefs
import com.haoze.diting.vpn.Ipv6Mode
import com.haoze.diting.vpn.VpnModeProfile
import com.haoze.diting.vpn.VpnServiceApi

internal const val FOREGROUND_UI_PREFS = "dns_vpn_prefs"
internal const val KEY_HIDE_FROM_RECENTS = "hide_from_recents_enabled"
internal const val KEY_VPN_WATCHDOG = "vpn_watchdog_enabled"
internal const val KEY_AUTO_START_ON_LAUNCH = "auto_start_on_launch_enabled"
internal const val KEY_AUTO_START_ON_BOOT = "auto_start_on_boot_enabled"
internal const val KEY_BYPASS_LAN = "bypass_lan_enabled"
internal const val KEY_VPN_ROUTE_ADDRESS = "vpn_route_address"
internal const val KEY_VPN_ROUTE_EXCLUDE_ADDRESS = "vpn_route_exclude_address"
internal const val KEY_IPV6_MODE = "vpn_ipv6_mode"

/** 主页面与子页面共享的动态偏好快照。 */
internal data class ForegroundBehaviorState(
    val tunnelMode: Boolean = true,
    val autoStartOnBoot: Boolean = false,
    val autoStartOnLaunch: Boolean = false,
    val vpnWatchdog: Boolean = true,
    val hideFromRecents: Boolean = false,
    val bypassLan: Boolean = true,
    val ipv6Mode: Ipv6Mode = Ipv6Mode.IPV4,
    val routeAddress: List<String> = emptyList(),
    val routeExcludeAddress: List<String> = emptyList(),
)

internal interface ForegroundBehaviorStore {
    fun read(): ForegroundBehaviorState
    fun setAutoStartOnBoot(value: Boolean)
    fun setAutoStartOnLaunch(value: Boolean)
    fun setVpnWatchdog(value: Boolean)
    fun setHideFromRecents(value: Boolean)
    fun setBypassLan(value: Boolean)
    fun setIpv6Mode(mode: Ipv6Mode)
    fun setRouteAddress(routes: List<String>)
    fun setRouteExcludeAddress(routes: List<String>)
}

internal fun normalizeRoutes(values: Iterable<String>): List<String> =
    values.map { it.trim() }.filter { it.isNotEmpty() }.toSet().sorted()

/** 直接读写 Flutter 侧 `dns_vpn_prefs` / 当前工作模式数据集容器。 */
internal class PrefsForegroundBehaviorStore(context: Context) : ForegroundBehaviorStore {
    private val app = context.applicationContext

    private fun uiPrefs() = app.getSharedPreferences(FOREGROUND_UI_PREFS, Context.MODE_PRIVATE)

    private fun datasetPrefs() =
        app.getSharedPreferences(WorkModePrefs.datasetContainer(app), Context.MODE_PRIVATE)

    private fun readRoutes(prefs: android.content.SharedPreferences, key: String): List<String> =
        prefs.getStringSet(key, emptySet())
            .orEmpty()
            .filter { it.isNotEmpty() }
            .sorted()

    override fun read(): ForegroundBehaviorState {
        val ui = uiPrefs()
        val dataset = datasetPrefs()
        val mode = WorkModePrefs.workMode(app)
        return ForegroundBehaviorState(
            tunnelMode = mode == "normal",
            autoStartOnBoot = ui.getBoolean(KEY_AUTO_START_ON_BOOT, false),
            autoStartOnLaunch = ui.getBoolean(KEY_AUTO_START_ON_LAUNCH, false),
            vpnWatchdog = ui.getBoolean(KEY_VPN_WATCHDOG, true),
            hideFromRecents = ui.getBoolean(KEY_HIDE_FROM_RECENTS, false),
            bypassLan = ui.getBoolean(KEY_BYPASS_LAN, true),
            ipv6Mode = Ipv6Mode.fromWire(dataset.getString(KEY_IPV6_MODE, null)),
            routeAddress = readRoutes(ui, KEY_VPN_ROUTE_ADDRESS),
            routeExcludeAddress = readRoutes(ui, KEY_VPN_ROUTE_EXCLUDE_ADDRESS),
        )
    }

    override fun setAutoStartOnBoot(value: Boolean) {
        uiPrefs().edit().putBoolean(KEY_AUTO_START_ON_BOOT, value).apply()
    }

    override fun setAutoStartOnLaunch(value: Boolean) {
        uiPrefs().edit().putBoolean(KEY_AUTO_START_ON_LAUNCH, value).apply()
    }

    override fun setVpnWatchdog(value: Boolean) {
        uiPrefs().edit().putBoolean(KEY_VPN_WATCHDOG, value).apply()
    }

    override fun setHideFromRecents(value: Boolean) {
        uiPrefs().edit().putBoolean(KEY_HIDE_FROM_RECENTS, value).apply()
    }

    override fun setBypassLan(value: Boolean) {
        uiPrefs().edit().putBoolean(KEY_BYPASS_LAN, value).apply()
    }

    override fun setIpv6Mode(mode: Ipv6Mode) {
        datasetPrefs().edit().putString(KEY_IPV6_MODE, mode.wire).apply()
        // 与 Flutter `requestVpnIpv6ModeUpdate` 一致：隧道运行时通知服务即时切换。
        runCatching {
            VpnServiceApi.requestIpv6Mode(app, VpnModeProfile.NORMAL, mode.wire)
        }
    }

    override fun setRouteAddress(routes: List<String>) {
        uiPrefs().edit().putStringSet(KEY_VPN_ROUTE_ADDRESS, normalizeRoutes(routes).toSet()).apply()
    }

    override fun setRouteExcludeAddress(routes: List<String>) {
        uiPrefs().edit()
            .putStringSet(KEY_VPN_ROUTE_EXCLUDE_ADDRESS, normalizeRoutes(routes).toSet())
            .apply()
    }
}

/** 与 Flutter `lib/data/vpn/cidr_text.dart` 的 `isCidrText` 对齐的 CIDR 校验。 */
internal fun isCidrText(input: String): Boolean {
    val text = input.trim()
    val slash = text.indexOf('/')
    if (slash <= 0 || slash != text.lastIndexOf('/')) return false
    val address = text.substring(0, slash)
    val prefixText = text.substring(slash + 1)
    if (!isPrefixNumber(prefixText)) return false
    val prefix = prefixText.toIntOrNull() ?: return false
    if (isIpv4Address(address)) return prefix <= 32
    if (address.contains('%') || address.contains(' ')) return false
    if (!address.contains(':') || !address.matches(Regex("[0-9a-fA-F:.]+"))) return false
    val parsed = runCatching { java.net.InetAddress.getByName(address) }.getOrNull() ?: return false
    return parsed is java.net.Inet6Address && prefix <= 128
}

private fun isPrefixNumber(text: String): Boolean {
    if (text.isEmpty() || !text.all { it in '0'..'9' }) return false
    return text.length == 1 || !text.startsWith('0')
}

private fun isIpv4Address(address: String): Boolean {
    val parts = address.split('.')
    if (parts.size != 4) return false
    for (part in parts) {
        if (!isPrefixNumber(part)) return false
        val value = part.toIntOrNull() ?: return false
        if (value > 255) return false
    }
    return true
}
