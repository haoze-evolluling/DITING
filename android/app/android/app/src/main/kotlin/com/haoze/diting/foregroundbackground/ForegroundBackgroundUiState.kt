package com.haoze.diting.foregroundbackground

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string

/**
 * 「前后台行为」页及其子页面的界面快照：主题、字号、字体与全部本地化文案。
 * 动态偏好（开关、路由、IPv6 模式）由原生侧直接读写 SharedPreferences。
 */
internal data class ForegroundBackgroundUiState(
    val chrome: ComposePageChrome,
    val strings: Strings,
    val initialScreen: String = "main",
) {
    val colors get() = chrome.colors
    val textScale get() = chrome.textScale
    val topInset get() = chrome.topInset
    val listTopPadding get() = chrome.listTopPadding
    val bottomInset get() = chrome.bottomInset
    val showBack get() = chrome.showBack
    val fontFamily get() = chrome.fontFamily
    val fontPath get() = chrome.fontPath
    val locale get() = chrome.locale

    data class Strings(
        val title: String = "前后台行为",
        val startupSection: String = "启动与连接",
        val bootAutoStartTitle: String = "开机自启动",
        val autoStartTitle: String = "启动时自动开启",
        val vpnWatchdogTitle: String = "VPN 看门狗",
        val routingSection: String = "路由与协议",
        val bypassLan: String = "绕过局域网",
        val backgroundPermissionsSection: String = "后台与权限",
        val hideFromRecents: String = "后台隐藏",
        val ignoreBattery: String = "忽略电池优化",
        val ipv6ModeTitle: String = "IPv6",
        val ipv6ModeSection: String = "IPv6 模式",
        val ipv6ModeIpv4: String = "仅 IPv4",
        val ipv6ModeAuto: String = "自动",
        val ipv6ModeIpv6: String = "IPv6 优先",
        val routeIncludeTitle: String = "自定义路由",
        val routeExcludeTitle: String = "排除路由",
        val routeIncludeAll: String = "全部流量",
        val routeCidrCountTemplate: String = "已添加 {count} 条",
        val routeCidrAddTitle: String = "添加网段",
        val routeCidrLabel: String = "CIDR",
        val routeCidrHint: String = "例如 10.0.0.0/8 或 2001:db8::/32",
        val routeCidrInvalid: String = "请输入合法的 CIDR",
        val routeCidrDuplicate: String = "该网段已存在",
        val routeCidrEmpty: String = "还没有自定义网段",
        val configCancel: String = "取消",
        val commonCancel: String = "取消",
        val commonSave: String = "保存",
        val commonDelete: String = "删除",
    ) {
        fun routeCidrCount(count: Int): String =
            routeCidrCountTemplate.replace("{count}", count.toString())
    }

    companion object {
        fun default(): ForegroundBackgroundUiState = ForegroundBackgroundUiState(
            chrome = ComposePageChrome.fromPayload(null),
            strings = Strings(),
        )

        fun fromPayload(payload: Map<*, *>?): ForegroundBackgroundUiState {
            val fallback = default()
            if (payload == null) return fallback
            val base = fallback.strings
            return ForegroundBackgroundUiState(
                chrome = ComposePageChrome.fromPayload(payload),
                strings = Strings(
                    title = payload.string(KEY_TITLE, base.title),
                    startupSection = payload.string(KEY_STARTUP_SECTION, base.startupSection),
                    bootAutoStartTitle = payload.string(KEY_BOOT_AUTO_START_TITLE, base.bootAutoStartTitle),
                    autoStartTitle = payload.string(KEY_AUTO_START_TITLE, base.autoStartTitle),
                    vpnWatchdogTitle = payload.string(KEY_VPN_WATCHDOG_TITLE, base.vpnWatchdogTitle),
                    routingSection = payload.string(KEY_ROUTING_SECTION, base.routingSection),
                    bypassLan = payload.string(KEY_BYPASS_LAN, base.bypassLan),
                    backgroundPermissionsSection = payload.string(
                        KEY_BACKGROUND_PERMISSIONS_SECTION,
                        base.backgroundPermissionsSection,
                    ),
                    hideFromRecents = payload.string(KEY_HIDE_FROM_RECENTS, base.hideFromRecents),
                    ignoreBattery = payload.string(KEY_IGNORE_BATTERY, base.ignoreBattery),
                    ipv6ModeTitle = payload.string(KEY_IPV6_MODE_TITLE, base.ipv6ModeTitle),
                    ipv6ModeSection = payload.string(KEY_IPV6_MODE_SECTION, base.ipv6ModeSection),
                    ipv6ModeIpv4 = payload.string(KEY_IPV6_MODE_IPV4, base.ipv6ModeIpv4),
                    ipv6ModeAuto = payload.string(KEY_IPV6_MODE_AUTO, base.ipv6ModeAuto),
                    ipv6ModeIpv6 = payload.string(KEY_IPV6_MODE_IPV6, base.ipv6ModeIpv6),
                    routeIncludeTitle = payload.string(KEY_ROUTE_INCLUDE_TITLE, base.routeIncludeTitle),
                    routeExcludeTitle = payload.string(KEY_ROUTE_EXCLUDE_TITLE, base.routeExcludeTitle),
                    routeIncludeAll = payload.string(KEY_ROUTE_INCLUDE_ALL, base.routeIncludeAll),
                    routeCidrCountTemplate = payload.string(
                        KEY_ROUTE_CIDR_COUNT_TEMPLATE,
                        base.routeCidrCountTemplate,
                    ),
                    routeCidrAddTitle = payload.string(KEY_ROUTE_CIDR_ADD_TITLE, base.routeCidrAddTitle),
                    routeCidrLabel = payload.string(KEY_ROUTE_CIDR_LABEL, base.routeCidrLabel),
                    routeCidrHint = payload.string(KEY_ROUTE_CIDR_HINT, base.routeCidrHint),
                    routeCidrInvalid = payload.string(KEY_ROUTE_CIDR_INVALID, base.routeCidrInvalid),
                    routeCidrDuplicate = payload.string(KEY_ROUTE_CIDR_DUPLICATE, base.routeCidrDuplicate),
                    routeCidrEmpty = payload.string(KEY_ROUTE_CIDR_EMPTY, base.routeCidrEmpty),
                    configCancel = payload.string(KEY_CONFIG_CANCEL, base.configCancel),
                    commonCancel = payload.string(KEY_COMMON_CANCEL, base.commonCancel),
                    commonSave = payload.string(KEY_COMMON_SAVE, base.commonSave),
                    commonDelete = payload.string(KEY_COMMON_DELETE, base.commonDelete),
                ),
                initialScreen = payload.string(KEY_INITIAL_SCREEN, fallback.initialScreen),
            )
        }

        const val KEY_TITLE = "title"
        const val KEY_STARTUP_SECTION = "startupSection"
        const val KEY_BOOT_AUTO_START_TITLE = "bootAutoStartTitle"
        const val KEY_AUTO_START_TITLE = "autoStartTitle"
        const val KEY_VPN_WATCHDOG_TITLE = "vpnWatchdogTitle"
        const val KEY_ROUTING_SECTION = "routingSection"
        const val KEY_BYPASS_LAN = "bypassLan"
        const val KEY_BACKGROUND_PERMISSIONS_SECTION = "backgroundPermissionsSection"
        const val KEY_HIDE_FROM_RECENTS = "hideFromRecents"
        const val KEY_IGNORE_BATTERY = "ignoreBattery"
        const val KEY_IPV6_MODE_TITLE = "ipv6ModeTitle"
        const val KEY_IPV6_MODE_SECTION = "ipv6ModeSection"
        const val KEY_IPV6_MODE_IPV4 = "ipv6ModeIpv4"
        const val KEY_IPV6_MODE_AUTO = "ipv6ModeAuto"
        const val KEY_IPV6_MODE_IPV6 = "ipv6ModeIpv6"
        const val KEY_ROUTE_INCLUDE_TITLE = "routeIncludeTitle"
        const val KEY_ROUTE_EXCLUDE_TITLE = "routeExcludeTitle"
        const val KEY_ROUTE_INCLUDE_ALL = "routeIncludeAll"
        const val KEY_ROUTE_CIDR_COUNT_TEMPLATE = "routeCidrCountTemplate"
        const val KEY_ROUTE_CIDR_ADD_TITLE = "routeCidrAddTitle"
        const val KEY_ROUTE_CIDR_LABEL = "routeCidrLabel"
        const val KEY_ROUTE_CIDR_HINT = "routeCidrHint"
        const val KEY_ROUTE_CIDR_INVALID = "routeCidrInvalid"
        const val KEY_ROUTE_CIDR_DUPLICATE = "routeCidrDuplicate"
        const val KEY_ROUTE_CIDR_EMPTY = "routeCidrEmpty"
        const val KEY_CONFIG_CANCEL = "configCancel"
        const val KEY_COMMON_CANCEL = "commonCancel"
        const val KEY_COMMON_SAVE = "commonSave"
        const val KEY_COMMON_DELETE = "commonDelete"
        const val KEY_INITIAL_SCREEN = "initialScreen"
    }
}
