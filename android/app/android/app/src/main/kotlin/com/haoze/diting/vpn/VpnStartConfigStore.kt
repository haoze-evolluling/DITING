package com.haoze.diting.vpn

import android.content.Context
import android.content.Intent
import com.haoze.diting.dataplane.DataPlaneState

/** 一次隧道启动的完整参数集合，普通模式与简洁模式共用。 */
internal data class TunnelStartArgs(
    val dnsConfig: String,
    val proxyJson: String,
    val proxyAppPackage: String,
    val bypassLan: Boolean,
    val ipv6Mode: String,
    val routeAddress: Set<String>,
    val routeExcludeAddress: Set<String>,
    val excludedPackages: Set<String>,
    val blockedPackages: Set<String>,
    val inspectionPackages: Set<String>,
    val inspectionEnabled: Boolean,
)

/**
 * 记录最近一次启动参数，供磁贴/小组件/自动化冷启动与 VpnReclaimer 重连使用。
 *
 * 两种模式各自使用自己的偏好容器（普通 `dns_vpn_prefs`、简洁 `express_vpn_prefs`），
 * 因此需要记忆的字段完全一致。
 */
internal class VpnStartConfigStore(
    private val mode: DataPlaneState.Mode,
    private val prefsName: String,
) {
    /**
     * 最近启动参数单独落一个只由 `:dataplane` 进程写的文件。
     * [prefsName] 同时保存用户设置（主进程写），不能混用。
     */
    private val startPrefsName = prefsName + "_start"

    fun remember(context: Context, args: TunnelStartArgs) {
        context.getSharedPreferences(startPrefsName, Context.MODE_PRIVATE).edit()
            .putString(KEY_LAST_DNS_CONFIG, args.dnsConfig)
            .putString(KEY_LAST_OUTBOUND_PROXY, args.proxyJson)
            .putString(KEY_LAST_PROXY_APP, args.proxyAppPackage)
            .putBoolean(KEY_LAST_BYPASS_LAN, args.bypassLan)
            .putString(KEY_LAST_IPV6_MODE, args.ipv6Mode)
            .putStringSet(KEY_LAST_ROUTE_ADDRESS, args.routeAddress)
            .putStringSet(KEY_LAST_ROUTE_EXCLUDE_ADDRESS, args.routeExcludeAddress)
            .putStringSet(KEY_LAST_EXCLUDED_PACKAGES, args.excludedPackages)
            .putStringSet(KEY_LAST_BLOCKED_PACKAGES, args.blockedPackages)
            .putStringSet(KEY_LAST_INSPECTION_PACKAGES, args.inspectionPackages)
            .putBoolean(KEY_LAST_INSPECTION_ENABLED, args.inspectionEnabled)
            .apply()
    }

    /** 只更新「最近一次 DNS 配置」，供运行中下发配置的路径使用。 */
    fun rememberConfig(context: Context, dnsConfig: String) {
        context.getSharedPreferences(startPrefsName, Context.MODE_PRIVATE).edit()
            .putString(KEY_LAST_DNS_CONFIG, dnsConfig)
            .apply()
    }

    /**
     * 最近一次启动参数：优先读跨进程状态（数据面进程写入，永远是内存里的最新值），
     * 数据面没在跑或还没发布过时回退到磁盘偏好（冷启动场景）。
     */
    fun current(context: Context): TunnelStartArgs? =
        DataPlaneState.startConfig(context, mode)?.let(::fromMap)
            ?: fromPrefs(context)

    fun toMap(args: TunnelStartArgs): Map<String, Any?> = mapOf(
        KEY_LAST_DNS_CONFIG to args.dnsConfig,
        KEY_LAST_OUTBOUND_PROXY to args.proxyJson,
        KEY_LAST_PROXY_APP to args.proxyAppPackage,
        KEY_LAST_BYPASS_LAN to args.bypassLan,
        KEY_LAST_IPV6_MODE to args.ipv6Mode,
        KEY_LAST_ROUTE_ADDRESS to args.routeAddress.toList(),
        KEY_LAST_ROUTE_EXCLUDE_ADDRESS to args.routeExcludeAddress.toList(),
        KEY_LAST_EXCLUDED_PACKAGES to args.excludedPackages.toList(),
        KEY_LAST_BLOCKED_PACKAGES to args.blockedPackages.toList(),
        KEY_LAST_INSPECTION_PACKAGES to args.inspectionPackages.toList(),
        KEY_LAST_INSPECTION_ENABLED to args.inspectionEnabled,
    )

    private fun fromMap(map: Map<String, Any?>): TunnelStartArgs? {
        val dnsConfig = map[KEY_LAST_DNS_CONFIG] as? String
        if (dnsConfig.isNullOrBlank()) return null
        val defaults = VpnPlanNative.startDefaults
        return TunnelStartArgs(
            dnsConfig = dnsConfig,
            proxyJson = map[KEY_LAST_OUTBOUND_PROXY] as? String ?: defaults.outboundProxy,
            proxyAppPackage = map[KEY_LAST_PROXY_APP] as? String ?: "",
            bypassLan = map[KEY_LAST_BYPASS_LAN] as? Boolean ?: defaults.bypassLan,
            ipv6Mode = Ipv6Mode.fromWire(map[KEY_LAST_IPV6_MODE] as? String).wire,
            routeAddress = map[KEY_LAST_ROUTE_ADDRESS].asStringSet()
                ?: defaults.routeAddress.toSet(),
            routeExcludeAddress = map[KEY_LAST_ROUTE_EXCLUDE_ADDRESS].asStringSet()
                ?: defaults.routeExcludeAddress.toSet(),
            excludedPackages = map[KEY_LAST_EXCLUDED_PACKAGES].asStringSet().orEmpty(),
            blockedPackages = map[KEY_LAST_BLOCKED_PACKAGES].asStringSet().orEmpty(),
            inspectionPackages = map[KEY_LAST_INSPECTION_PACKAGES].asStringSet().orEmpty(),
            inspectionEnabled = map[KEY_LAST_INSPECTION_ENABLED] as? Boolean
                ?: defaults.inspectionEnabled,
        )
    }

    private fun fromPrefs(context: Context): TunnelStartArgs? {
        val current = context.getSharedPreferences(startPrefsName, Context.MODE_PRIVATE)
        // 旧版本把启动参数写在设置文件里，升级后回退读取一次。
        val prefs = if (current.contains(KEY_LAST_DNS_CONFIG)) {
            current
        } else {
            context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        }
        val dnsConfig = prefs.getString(KEY_LAST_DNS_CONFIG, null)
        if (dnsConfig.isNullOrBlank()) return null
        val defaults = VpnPlanNative.startDefaults
        return TunnelStartArgs(
            dnsConfig = dnsConfig,
            proxyJson = prefs.getString(KEY_LAST_OUTBOUND_PROXY, null)
                ?: defaults.outboundProxy,
            proxyAppPackage = prefs.getString(KEY_LAST_PROXY_APP, null).orEmpty(),
            bypassLan = prefs.getBoolean(KEY_LAST_BYPASS_LAN, defaults.bypassLan),
            ipv6Mode = Ipv6Mode.fromWire(
                prefs.getString(KEY_LAST_IPV6_MODE, null),
            ).wire,
            routeAddress = prefs.getStringSet(KEY_LAST_ROUTE_ADDRESS, null)
                ?: defaults.routeAddress.toSet(),
            routeExcludeAddress = prefs.getStringSet(KEY_LAST_ROUTE_EXCLUDE_ADDRESS, null)
                ?: defaults.routeExcludeAddress.toSet(),
            excludedPackages = prefs.getStringSet(KEY_LAST_EXCLUDED_PACKAGES, null)
                .orEmpty(),
            blockedPackages = prefs.getStringSet(KEY_LAST_BLOCKED_PACKAGES, null)
                .orEmpty(),
            inspectionPackages = prefs.getStringSet(KEY_LAST_INSPECTION_PACKAGES, null)
                .orEmpty(),
            inspectionEnabled = prefs.getBoolean(
                KEY_LAST_INSPECTION_ENABLED,
                defaults.inspectionEnabled,
            ),
        )
    }

    fun restoreIntent(
        context: Context,
        buildIntent: (TunnelStartArgs) -> Intent,
    ): Intent? = current(context)?.let(buildIntent)

    private fun Any?.asStringSet(): Set<String>? = when (this) {
        is Collection<*> -> mapNotNull { it as? String }.toSet()
        else -> null
    }

    companion object {
        const val KEY_LAST_DNS_CONFIG = "last_dns_config"

        private const val KEY_LAST_OUTBOUND_PROXY = "last_outbound_proxy"
        private const val KEY_LAST_PROXY_APP = "last_outbound_proxy_app"
        private const val KEY_LAST_BYPASS_LAN = "last_bypass_lan"
        private const val KEY_LAST_ROUTE_ADDRESS = "last_route_address"
        private const val KEY_LAST_ROUTE_EXCLUDE_ADDRESS = "last_route_exclude_address"
        private const val KEY_LAST_IPV6_MODE = "last_ipv6_mode"
        private const val KEY_LAST_EXCLUDED_PACKAGES = "last_excluded_packages"
        private const val KEY_LAST_BLOCKED_PACKAGES = "last_blocked_packages"
        private const val KEY_LAST_INSPECTION_PACKAGES = "last_inspection_packages"
        private const val KEY_LAST_INSPECTION_ENABLED = "last_inspection_enabled"
    }
}
