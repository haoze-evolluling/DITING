package com.haoze.diting.outboundproxy

import androidx.compose.ui.graphics.Color
import com.haoze.diting.composeshared.AppListLabels
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeTokens

/**
 * 出站代理页（主页面 + 两个子页面）的界面状态快照，由 Flutter 侧经 Intent extras 下发。
 *
 * Flutter 仍是主题、字号缩放、字体与本地化文案的唯一数据源；配置数据由原生 Activity
 * 直接读写 SharedPreferences，从而保持独立运行。
 */
internal data class OutboundProxyUiState(
    val strings: Strings,
    val colors: ComposeColors,
    val textScale: Float,
    val topInset: Float,
    val listTopPadding: Float,
    val bottomInset: Float,
    val showBack: Boolean,
    val fontFamily: String?,
    val fontPath: String?,
    val excludedPackages: List<String>,
) {
    data class Strings(
        val title: String = "出站代理",
        val resetMenu: String = "重置出站代理",
        val sectionProxy: String = "代理",
        val enable: String = "启用出站代理功能",
        val app: String = "代理应用",
        val noApp: String = "未选择",
        val scopeTitle: String = "代理范围",
        val scopeAll: String = "全部应用",
        val scopeApps: String = "仅选中应用",
        val targets: String = "走代理的应用",
        val targetsTitle: String = "选择走代理的应用",
        val targetsEmpty: String = "尚未选择应用",
        val targetsCount: String = "已选择 {count} 个应用",
        val proxyServerSection: String = "代理服务器",
        val protocol: String = "协议",
        val hostLabel: String = "地址",
        val hostHelper: String = "仅支持 127.0.0.1 或 ::1",
        val port: String = "端口",
        val username: String = "账号（可选）",
        val password: String = "密码（可选）",
        val save: String = "保存",
        val resetTitle: String = "重置出站代理？",
        val resetBody: String = "将删除全部九个出站代理键（包括已加密保存的账号与密码）。",
        val cancel: String = "取消",
        val reset: String = "重置",
        val saved: String = "出站代理设置已保存，启动隧道后生效",
        val resetDone: String = "已重置出站代理",
        val statusOff: String = "未运行",
        val statusConnecting: String = "正在连接",
        val statusReady: String = "代理可用",
        val statusFailed: String = "连接失败",
        val footerError: String = "引擎上报的错误会一直保留到下一次隧道启动，便于回看原因。",
        val footerReady: String = "引擎已确认代理可用；修改配置后需要重启隧道才会重新校验。",
        val footerConnecting: String = "隧道启动时会校验代理连通性，结果会实时显示在这里。",
        val errorHost: String = "代理地址仅支持 127.0.0.1 或 ::1",
        val errorPort: String = "代理端口必须在 1 到 65535 之间",
        val errorAppRequired: String = "请选择提供本地代理端口的应用",
        val errorAppSelf: String = "不能选择 DITING 自身作为代理应用",
        val errorAppMissing: String = "所选代理应用未安装",
        val errorCredentials: String = "代理账号或密码过长",
        val errorTargets: String = "「仅选中应用」模式下请至少选择一个走代理的应用",
        val showPassword: String = "显示密码",
        val hidePassword: String = "隐藏密码",
        val appsTitle: String = "选择代理应用",
        val appsCount: String = "已安装应用（{count}）",
        val appsEmpty: String = "设备上没有可选的代理应用",
        val noAppsAvailable: String = "设备上没有可选的应用",
        val noMatch: String = "未找到匹配应用",
        val filter: String = "过滤",
        val sort: String = "排序",
        val filterAll: String = "全部应用",
        val filterSystem: String = "系统应用",
        val filterUser: String = "用户应用",
        val filterSelected: String = "已勾选应用",
        val sortLabelAsc: String = "应用名称 A-Z",
        val sortLabelDesc: String = "应用名称 Z-A",
        val sortPackageAsc: String = "包名 A-Z",
        val sortPackageDesc: String = "包名 Z-A",
        val selectAll: String = "全选",
        val clear: String = "清除",
        val invert: String = "反选",
        val search: String = "搜索",
        val clearSearch: String = "清除搜索",
        val noticeInfo: String = "提示",
        val noticeSuccess: String = "成功",
        val noticeWarning: String = "警告",
        val noticeError: String = "错误",
        val gotIt: String = "知道了",
    ) {
        val appListLabels: AppListLabels
            get() = AppListLabels(
                filter = filter,
                sort = sort,
                filterAll = filterAll,
                filterSystem = filterSystem,
                filterUser = filterUser,
                filterSelected = filterSelected,
                sortLabelAsc = sortLabelAsc,
                sortLabelDesc = sortLabelDesc,
                sortPackageAsc = sortPackageAsc,
                sortPackageDesc = sortPackageDesc,
                selectAll = selectAll,
                clear = clear,
                invert = invert,
            )
    }

    fun validationMessage(code: String?): String? = when (code) {
        "host" -> strings.errorHost
        "port" -> strings.errorPort
        "proxyAppRequired" -> strings.errorAppRequired
        "proxyAppSelf" -> strings.errorAppSelf
        "proxyAppMissing" -> strings.errorAppMissing
        "credentials" -> strings.errorCredentials
        "targets" -> strings.errorTargets
        else -> null
    }

    companion object {
        fun default(): OutboundProxyUiState = OutboundProxyUiState(
            strings = Strings(),
            colors = ComposeColors(),
            textScale = 1f,
            topInset = 0f,
            listTopPadding = ComposeTokens.PAGE_TOOLBAR_HEIGHT,
            bottomInset = ComposeTokens.PAGE_BOTTOM_GAP,
            showBack = true,
            fontFamily = null,
            fontPath = null,
            excludedPackages = emptyList(),
        )

        fun fromPayload(payload: Map<*, *>?): OutboundProxyUiState {
            val fallback = default()
            if (payload == null) return fallback
            fun string(key: String, default: String): String =
                (payload[key] as? String)?.takeIf { it.isNotEmpty() } ?: default

            fun color(key: String, default: Color): Color =
                (payload[key] as? Number)?.toLong()?.let { Color((it and 0xFFFFFFFFL).toInt()) } ?: default

            fun float(key: String, default: Float): Float =
                (payload[key] as? Number)?.toFloat() ?: default

            fun bool(key: String, default: Boolean): Boolean =
                payload[key] as? Boolean ?: default

            val base = fallback.strings
            val baseColors = fallback.colors
            val colors = ComposeColors(
                page = color(KEY_PAGE_COLOR, baseColors.page),
                card = color(KEY_CARD_COLOR, baseColors.card),
                block = color(KEY_BLOCK_COLOR, baseColors.block),
                inset = color(KEY_INSET_COLOR, baseColors.inset),
                floating = color(KEY_FLOATING_COLOR, baseColors.floating),
                onSurface = color(KEY_ON_SURFACE, baseColors.onSurface),
                onSurfaceVariant = color(KEY_ON_SURFACE_VARIANT, baseColors.onSurfaceVariant),
                primary = color(KEY_PRIMARY, baseColors.primary),
                onPrimary = color(KEY_ON_PRIMARY, baseColors.onPrimary),
                primaryContainer = color(KEY_PRIMARY_CONTAINER, baseColors.primaryContainer),
                onPrimaryContainer = color(KEY_ON_PRIMARY_CONTAINER, baseColors.onPrimaryContainer),
                tertiary = color(KEY_TERTIARY, baseColors.tertiary),
                tertiaryContainer = color(KEY_TERTIARY_CONTAINER, baseColors.tertiaryContainer),
                error = color(KEY_ERROR, baseColors.error),
                onError = color(KEY_ON_ERROR, baseColors.onError),
                errorContainer = color(KEY_ERROR_CONTAINER, baseColors.errorContainer),
                onErrorContainer = color(KEY_ON_ERROR_CONTAINER, baseColors.onErrorContainer),
                success = color(KEY_SUCCESS, baseColors.success),
                successContainer = color(KEY_SUCCESS_CONTAINER, baseColors.successContainer),
                onSuccessContainer = color(KEY_ON_SUCCESS_CONTAINER, baseColors.onSuccessContainer),
                warning = color(KEY_WARNING, baseColors.warning),
                warningContainer = color(KEY_WARNING_CONTAINER, baseColors.warningContainer),
                onWarningContainer = color(KEY_ON_WARNING_CONTAINER, baseColors.onWarningContainer),
                destructive = color(KEY_DESTRUCTIVE, baseColors.destructive),
                outline = color(KEY_OUTLINE, baseColors.outline),
                surface = color(KEY_SURFACE, baseColors.surface),
                surfaceContainerHighest = color(
                    KEY_SURFACE_CONTAINER_HIGHEST,
                    baseColors.surfaceContainerHighest,
                ),
                shadow = color(KEY_SHADOW, baseColors.shadow),
                scrim = color(KEY_SCRIM, baseColors.scrim),
                brightnessDark = bool(KEY_BRIGHTNESS_DARK, baseColors.brightnessDark),
            )
            val excluded = (payload[KEY_EXCLUDED_PACKAGES] as? String)
                ?.split('\n')
                ?.filter { it.isNotEmpty() }
                ?: fallback.excludedPackages
            return OutboundProxyUiState(
                strings = Strings(
                    title = string(KEY_TITLE, base.title),
                    resetMenu = string(KEY_RESET_MENU, base.resetMenu),
                    sectionProxy = string(KEY_SECTION_PROXY, base.sectionProxy),
                    enable = string(KEY_ENABLE, base.enable),
                    app = string(KEY_APP, base.app),
                    noApp = string(KEY_NO_APP, base.noApp),
                    scopeTitle = string(KEY_SCOPE_TITLE, base.scopeTitle),
                    scopeAll = string(KEY_SCOPE_ALL, base.scopeAll),
                    scopeApps = string(KEY_SCOPE_APPS, base.scopeApps),
                    targets = string(KEY_TARGETS, base.targets),
                    targetsTitle = string(KEY_TARGETS_TITLE, base.targetsTitle),
                    targetsEmpty = string(KEY_TARGETS_EMPTY, base.targetsEmpty),
                    targetsCount = string(KEY_TARGETS_COUNT, base.targetsCount),
                    proxyServerSection = string(KEY_PROXY_SERVER_SECTION, base.proxyServerSection),
                    protocol = string(KEY_PROTOCOL, base.protocol),
                    hostLabel = string(KEY_HOST_LABEL, base.hostLabel),
                    hostHelper = string(KEY_HOST_HELPER, base.hostHelper),
                    port = string(KEY_PORT, base.port),
                    username = string(KEY_USERNAME, base.username),
                    password = string(KEY_PASSWORD, base.password),
                    save = string(KEY_SAVE, base.save),
                    resetTitle = string(KEY_RESET_TITLE, base.resetTitle),
                    resetBody = string(KEY_RESET_BODY, base.resetBody),
                    cancel = string(KEY_CANCEL, base.cancel),
                    reset = string(KEY_RESET, base.reset),
                    saved = string(KEY_SAVED, base.saved),
                    resetDone = string(KEY_RESET_DONE, base.resetDone),
                    statusOff = string(KEY_STATUS_OFF, base.statusOff),
                    statusConnecting = string(KEY_STATUS_CONNECTING, base.statusConnecting),
                    statusReady = string(KEY_STATUS_READY, base.statusReady),
                    statusFailed = string(KEY_STATUS_FAILED, base.statusFailed),
                    footerError = string(KEY_FOOTER_ERROR, base.footerError),
                    footerReady = string(KEY_FOOTER_READY, base.footerReady),
                    footerConnecting = string(KEY_FOOTER_CONNECTING, base.footerConnecting),
                    errorHost = string(KEY_ERROR_HOST, base.errorHost),
                    errorPort = string(KEY_ERROR_PORT, base.errorPort),
                    errorAppRequired = string(KEY_ERROR_APP_REQUIRED, base.errorAppRequired),
                    errorAppSelf = string(KEY_ERROR_APP_SELF, base.errorAppSelf),
                    errorAppMissing = string(KEY_ERROR_APP_MISSING, base.errorAppMissing),
                    errorCredentials = string(KEY_ERROR_CREDENTIALS, base.errorCredentials),
                    errorTargets = string(KEY_ERROR_TARGETS, base.errorTargets),
                    showPassword = string(KEY_SHOW_PASSWORD, base.showPassword),
                    hidePassword = string(KEY_HIDE_PASSWORD, base.hidePassword),
                    appsTitle = string(KEY_APPS_TITLE, base.appsTitle),
                    appsCount = string(KEY_APPS_COUNT, base.appsCount),
                    appsEmpty = string(KEY_APPS_EMPTY, base.appsEmpty),
                    noAppsAvailable = string(KEY_NO_APPS_AVAILABLE, base.noAppsAvailable),
                    noMatch = string(KEY_NO_MATCH, base.noMatch),
                    filter = string(KEY_FILTER, base.filter),
                    sort = string(KEY_SORT, base.sort),
                    filterAll = string(KEY_FILTER_ALL, base.filterAll),
                    filterSystem = string(KEY_FILTER_SYSTEM, base.filterSystem),
                    filterUser = string(KEY_FILTER_USER, base.filterUser),
                    filterSelected = string(KEY_FILTER_SELECTED, base.filterSelected),
                    sortLabelAsc = string(KEY_SORT_LABEL_ASC, base.sortLabelAsc),
                    sortLabelDesc = string(KEY_SORT_LABEL_DESC, base.sortLabelDesc),
                    sortPackageAsc = string(KEY_SORT_PACKAGE_ASC, base.sortPackageAsc),
                    sortPackageDesc = string(KEY_SORT_PACKAGE_DESC, base.sortPackageDesc),
                    selectAll = string(KEY_SELECT_ALL, base.selectAll),
                    clear = string(KEY_CLEAR, base.clear),
                    invert = string(KEY_INVERT, base.invert),
                    search = string(KEY_SEARCH, base.search),
                    clearSearch = string(KEY_CLEAR_SEARCH, base.clearSearch),
                    noticeInfo = string(KEY_NOTICE_INFO, base.noticeInfo),
                    noticeSuccess = string(KEY_NOTICE_SUCCESS, base.noticeSuccess),
                    noticeWarning = string(KEY_NOTICE_WARNING, base.noticeWarning),
                    noticeError = string(KEY_NOTICE_ERROR, base.noticeError),
                    gotIt = string(KEY_GOT_IT, base.gotIt),
                ),
                colors = colors,
                textScale = float(KEY_TEXT_SCALE, fallback.textScale),
                topInset = float(KEY_TOP_INSET, fallback.topInset),
                listTopPadding = float(KEY_LIST_TOP_PADDING, fallback.listTopPadding),
                bottomInset = float(KEY_BOTTOM_INSET, fallback.bottomInset),
                showBack = bool(KEY_SHOW_BACK, fallback.showBack),
                fontFamily = payload[KEY_FONT_FAMILY] as? String,
                fontPath = payload[KEY_FONT_PATH] as? String,
                excludedPackages = excluded,
            )
        }

        const val KEY_TITLE = "title"
        const val KEY_RESET_MENU = "resetMenu"
        const val KEY_SECTION_PROXY = "sectionProxy"
        const val KEY_ENABLE = "enable"
        const val KEY_APP = "app"
        const val KEY_NO_APP = "noApp"
        const val KEY_SCOPE_TITLE = "scopeTitle"
        const val KEY_SCOPE_ALL = "scopeAll"
        const val KEY_SCOPE_APPS = "scopeApps"
        const val KEY_TARGETS = "targets"
        const val KEY_TARGETS_TITLE = "targetsTitle"
        const val KEY_TARGETS_EMPTY = "targetsEmpty"
        const val KEY_TARGETS_COUNT = "targetsCount"
        const val KEY_PROXY_SERVER_SECTION = "proxyServerSection"
        const val KEY_PROTOCOL = "protocol"
        const val KEY_HOST_LABEL = "hostLabel"
        const val KEY_HOST_HELPER = "hostHelper"
        const val KEY_PORT = "port"
        const val KEY_USERNAME = "username"
        const val KEY_PASSWORD = "password"
        const val KEY_SAVE = "save"
        const val KEY_RESET_TITLE = "resetTitle"
        const val KEY_RESET_BODY = "resetBody"
        const val KEY_CANCEL = "cancel"
        const val KEY_RESET = "reset"
        const val KEY_SAVED = "saved"
        const val KEY_RESET_DONE = "resetDone"
        const val KEY_STATUS_OFF = "statusOff"
        const val KEY_STATUS_CONNECTING = "statusConnecting"
        const val KEY_STATUS_READY = "statusReady"
        const val KEY_STATUS_FAILED = "statusFailed"
        const val KEY_FOOTER_ERROR = "footerError"
        const val KEY_FOOTER_READY = "footerReady"
        const val KEY_FOOTER_CONNECTING = "footerConnecting"
        const val KEY_ERROR_HOST = "errorHost"
        const val KEY_ERROR_PORT = "errorPort"
        const val KEY_ERROR_APP_REQUIRED = "errorAppRequired"
        const val KEY_ERROR_APP_SELF = "errorAppSelf"
        const val KEY_ERROR_APP_MISSING = "errorAppMissing"
        const val KEY_ERROR_CREDENTIALS = "errorCredentials"
        const val KEY_ERROR_TARGETS = "errorTargets"
        const val KEY_SHOW_PASSWORD = "showPassword"
        const val KEY_HIDE_PASSWORD = "hidePassword"
        const val KEY_APPS_TITLE = "appsTitle"
        const val KEY_APPS_COUNT = "appsCount"
        const val KEY_APPS_EMPTY = "appsEmpty"
        const val KEY_NO_APPS_AVAILABLE = "noAppsAvailable"
        const val KEY_NO_MATCH = "noMatch"
        const val KEY_FILTER = "filter"
        const val KEY_SORT = "sort"
        const val KEY_FILTER_ALL = "filterAll"
        const val KEY_FILTER_SYSTEM = "filterSystem"
        const val KEY_FILTER_USER = "filterUser"
        const val KEY_FILTER_SELECTED = "filterSelected"
        const val KEY_SORT_LABEL_ASC = "sortLabelAsc"
        const val KEY_SORT_LABEL_DESC = "sortLabelDesc"
        const val KEY_SORT_PACKAGE_ASC = "sortPackageAsc"
        const val KEY_SORT_PACKAGE_DESC = "sortPackageDesc"
        const val KEY_SELECT_ALL = "selectAll"
        const val KEY_CLEAR = "clear"
        const val KEY_INVERT = "invert"
        const val KEY_SEARCH = "search"
        const val KEY_CLEAR_SEARCH = "clearSearch"
        const val KEY_NOTICE_INFO = "noticeInfo"
        const val KEY_NOTICE_SUCCESS = "noticeSuccess"
        const val KEY_NOTICE_WARNING = "noticeWarning"
        const val KEY_NOTICE_ERROR = "noticeError"
        const val KEY_GOT_IT = "gotIt"
        const val KEY_PAGE_COLOR = "pageColor"
        const val KEY_CARD_COLOR = "cardColor"
        const val KEY_BLOCK_COLOR = "blockColor"
        const val KEY_INSET_COLOR = "insetColor"
        const val KEY_FLOATING_COLOR = "floatingColor"
        const val KEY_ON_SURFACE = "onSurface"
        const val KEY_ON_SURFACE_VARIANT = "onSurfaceVariant"
        const val KEY_PRIMARY = "primary"
        const val KEY_ON_PRIMARY = "onPrimary"
        const val KEY_PRIMARY_CONTAINER = "primaryContainer"
        const val KEY_ON_PRIMARY_CONTAINER = "onPrimaryContainer"
        const val KEY_TERTIARY = "tertiary"
        const val KEY_TERTIARY_CONTAINER = "tertiaryContainer"
        const val KEY_ERROR = "error"
        const val KEY_ON_ERROR = "onError"
        const val KEY_ERROR_CONTAINER = "errorContainer"
        const val KEY_ON_ERROR_CONTAINER = "onErrorContainer"
        const val KEY_SUCCESS = "success"
        const val KEY_SUCCESS_CONTAINER = "successContainer"
        const val KEY_ON_SUCCESS_CONTAINER = "onSuccessContainer"
        const val KEY_WARNING = "warning"
        const val KEY_WARNING_CONTAINER = "warningContainer"
        const val KEY_ON_WARNING_CONTAINER = "onWarningContainer"
        const val KEY_DESTRUCTIVE = "destructive"
        const val KEY_OUTLINE = "outline"
        const val KEY_SURFACE = "surface"
        const val KEY_SURFACE_CONTAINER_HIGHEST = "surfaceContainerHighest"
        const val KEY_SHADOW = "shadow"
        const val KEY_SCRIM = "scrim"
        const val KEY_BRIGHTNESS_DARK = "brightnessDark"
        const val KEY_TEXT_SCALE = "textScale"
        const val KEY_TOP_INSET = "topInset"
        const val KEY_LIST_TOP_PADDING = "listTopPadding"
        const val KEY_BOTTOM_INSET = "bottomInset"
        const val KEY_SHOW_BACK = "showBack"
        const val KEY_FONT_FAMILY = "fontFamily"
        const val KEY_FONT_PATH = "fontPath"
        const val KEY_EXCLUDED_PACKAGES = "excludedPackages"
    }
}
