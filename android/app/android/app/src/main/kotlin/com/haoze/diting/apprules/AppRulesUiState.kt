package com.haoze.diting.apprules

import com.haoze.diting.composeshared.AppListLabels
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string

internal data class AppRulesUiState(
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
        val titleMain: String = "应用规则",
        val titleBlocked: String = "禁止联网应用",
        val titleExcluded: String = "排除应用",
        val masterSection: String = "总开关",
        val masterToggle: String = "启用单应用域名放行",
        val noConfigured: String = "暂未配置任何应用独立规则",
        val configuredSummaryTemplate: String = "已配置 {apps} 个应用 · 放行 {domains} 个域名",
        val moduleMore: String = "更多功能",
        val blockedApps: String = "禁止联网应用",
        val excludedApps: String = "排除应用",
        val appsCountTemplate: String = "应用（{count}）",
        val configuredChip: String = "已配置",
        val systemChip: String = "系统",
        val allowCountTemplate: String = "{package} · {count} 个放行域名",
        val noConfigurableApps: String = "设备上没有可配置的应用",
        val search: String = "搜索",
        val clearSearch: String = "清除搜索",
        val noMatch: String = "未找到匹配应用",
        val filter: String = "过滤",
        val sort: String = "排序",
        val uiSort: String = "排序",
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
        val save: String = "保存",
        val discard: String = "不保存",
        val cancel: String = "取消",
        val delete: String = "删除",
        val saveChangesTitle: String = "保存更改？",
        val saveChangesMessage: String = "「应用规则」的选择还没保存。保存后离开，还是放弃这些修改？",
        val appRulesSaved: String = "已保存，启动 DNS VPN 后生效",
        val ruleExists: String = "规则已存在或规则库不可用",
        val ruleAddedTemplate: String = "已添加{kind}规则",
        val ruleKindBlock: String = "黑名单",
        val ruleKindAllow: String = "白名单",
        val addDomainTitle: String = "添加放行域名",
        val domainLabel: String = "域名",
        val domainHint: String = "只填裸域名；包含子域名，不需要写通配符或 @@ 前缀",
        val domainFieldHint: String = "api.example.com",
        val appRulesCancel: String = "取消",
        val add: String = "添加",
        val addAllowDomain: String = "添加放行域名",
        val allowDomainTitleTemplate: String = "专属放行域名（网络层） ({count})",
        val noAllowDomains: String = "未配置网络放行域名",
        val noAllowDomainsSubtitle: String = "网络层白名单为空时，该应用不受额外限制",
        val deleteTooltip: String = "删除",
        val dnsScopeSection: String = "DNS 专属黑/白名单",
        val scopedCountTemplate: String = "DNS 专属黑/白名单（{count}）",
        val addDnsRule: String = "添加 DNS 规则",
        val readingRules: String = "正在读取规则库",
        val wait: String = "稍候",
        val ruleDbUnreadable: String = "读不到规则库",
        val ruleDbUnavailable: String = "当前环境无法读写规则库",
        val noScopedRules: String = "未配置 DNS 专属规则",
        val noScopedRulesSubtitle: String = "添加后仅对本应用生效，不影响其他应用",
        val allowlistRow: String = "白名单（放行）",
        val blocklistRow: String = "黑名单（拦截）",
        val important: String = "重要",
        val disable: String = "停用",
        val enable: String = "启用",
        val deleteRuleTitle: String = "删除这条规则？",
        val addRuleTitle: String = "添加 DNS 规则",
        val ruleDomainHint: String = "只填裸域名；仅对本应用生效",
        val ruleFieldHint: String = "ads.example.com",
        val blocklist: String = "黑名单",
        val allowlist: String = "白名单",
        val isolationSection: String = "外联与隔离模式",
        val fullBlockToggle: String = "默认拦截全部外联",
        val fullBlockOnTitle: String = "已开启全阻断模式",
        val fullBlockOnBody: String = "请确保已添加必要的放行白名单，否则应用可能无法联网。",
        val fullBlockOn: String = "已开启全外联拦截模式",
        val fullBlockOff: String = "已关闭全外联拦截模式",
        val selectionSave: String = "保存",
        val selectionSaveTitle: String = "保存更改？",
        val selectionSaveBodyTemplate: String = "「{title}」的选择还没保存。保存后离开，还是放弃这些修改？",
        val selectionSaved: String = "已保存，启动 DNS VPN 后生效",
        val selectionNoAppsAvailable: String = "设备上没有可选的应用",
        val selectionNoAppsYet: String = "尚未选择应用",
        val selectionCountTemplate: String = "已选择 {count} 个应用",
        val selectionSwitch: String = "开关",
        val blockToggle: String = "启用禁止联网",
        val blockToggleEmpty: String = "尚未选择应用；开启后不会阻断流量",
        val blockSelection: String = "禁止联网的应用",
        val excludeSelection: String = "排除的应用",
        val appListUnavailable: String = "读不到应用列表",
        val grantPermission: String = "去授权",
        val rulesDbUnavailable: String = "当前环境无法读写规则库",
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

        fun fill(template: String, vararg pairs: Pair<String, String>): String =
            pairs.fold(template) { text, (key, value) -> text.replace("{$key}", value) }

        fun configuredSummary(apps: Int, domains: Int): String = fill(
            configuredSummaryTemplate,
            "apps" to apps.toString(),
            "domains" to domains.toString(),
        )

        fun appsCount(count: Int): String =
            fill(appsCountTemplate, "count" to count.toString())

        fun allowCount(packageName: String, count: Int): String = fill(
            allowCountTemplate,
            "package" to packageName,
            "count" to count.toString(),
        )

        fun allowDomainTitle(count: Int): String =
            fill(allowDomainTitleTemplate, "count" to count.toString())

        fun scopedCount(count: Int): String =
            fill(scopedCountTemplate, "count" to count.toString())

        fun ruleAdded(kind: String): String =
            fill(ruleAddedTemplate, "kind" to kind)

        fun selectionSaveBody(title: String): String =
            fill(selectionSaveBodyTemplate, "title" to title)

        fun selectionCount(count: Int): String =
            fill(selectionCountTemplate, "count" to count.toString())
    }

    companion object {
        fun default(): AppRulesUiState = AppRulesUiState(
            chrome = ComposePageChrome.fromPayload(null),
            strings = Strings(),
        )

        fun fromPayload(payload: Map<*, *>?): AppRulesUiState {
            val fallback = default()
            if (payload == null) return fallback
            val b = fallback.strings
            return AppRulesUiState(
                chrome = ComposePageChrome.fromPayload(payload),
                strings = Strings(
                    titleMain = payload.string(KEY_TITLE_MAIN, b.titleMain),
                    titleBlocked = payload.string(KEY_TITLE_BLOCKED, b.titleBlocked),
                    titleExcluded = payload.string(KEY_TITLE_EXCLUDED, b.titleExcluded),
                    masterSection = payload.string(KEY_MASTER_SECTION, b.masterSection),
                    masterToggle = payload.string(KEY_MASTER_TOGGLE, b.masterToggle),
                    noConfigured = payload.string(KEY_NO_CONFIGURED, b.noConfigured),
                    configuredSummaryTemplate = payload.string(
                        KEY_CONFIGURED_SUMMARY,
                        b.configuredSummaryTemplate,
                    ),
                    moduleMore = payload.string(KEY_MODULE_MORE, b.moduleMore),
                    blockedApps = payload.string(KEY_BLOCKED_APPS, b.blockedApps),
                    excludedApps = payload.string(KEY_EXCLUDED_APPS, b.excludedApps),
                    appsCountTemplate = payload.string(KEY_APPS_COUNT, b.appsCountTemplate),
                    configuredChip = payload.string(KEY_CONFIGURED_CHIP, b.configuredChip),
                    systemChip = payload.string(KEY_SYSTEM_CHIP, b.systemChip),
                    allowCountTemplate = payload.string(KEY_ALLOW_COUNT, b.allowCountTemplate),
                    noConfigurableApps = payload.string(
                        KEY_NO_CONFIGURABLE_APPS,
                        b.noConfigurableApps,
                    ),
                    search = payload.string(KEY_SEARCH, b.search),
                    clearSearch = payload.string(KEY_CLEAR_SEARCH, b.clearSearch),
                    noMatch = payload.string(KEY_NO_MATCH, b.noMatch),
                    filter = payload.string(KEY_FILTER, b.filter),
                    sort = payload.string(KEY_SORT, b.sort),
                    uiSort = payload.string(KEY_UI_SORT, b.uiSort),
                    filterAll = payload.string(KEY_FILTER_ALL, b.filterAll),
                    filterSystem = payload.string(KEY_FILTER_SYSTEM, b.filterSystem),
                    filterUser = payload.string(KEY_FILTER_USER, b.filterUser),
                    filterSelected = payload.string(KEY_FILTER_SELECTED, b.filterSelected),
                    sortLabelAsc = payload.string(KEY_SORT_LABEL_ASC, b.sortLabelAsc),
                    sortLabelDesc = payload.string(KEY_SORT_LABEL_DESC, b.sortLabelDesc),
                    sortPackageAsc = payload.string(KEY_SORT_PACKAGE_ASC, b.sortPackageAsc),
                    sortPackageDesc = payload.string(KEY_SORT_PACKAGE_DESC, b.sortPackageDesc),
                    selectAll = payload.string(KEY_SELECT_ALL, b.selectAll),
                    clear = payload.string(KEY_CLEAR, b.clear),
                    invert = payload.string(KEY_INVERT, b.invert),
                    save = payload.string(KEY_SAVE, b.save),
                    discard = payload.string(KEY_DISCARD, b.discard),
                    cancel = payload.string(KEY_CANCEL, b.cancel),
                    delete = payload.string(KEY_DELETE, b.delete),
                    saveChangesTitle = payload.string(KEY_SAVE_CHANGES_TITLE, b.saveChangesTitle),
                    saveChangesMessage = payload.string(KEY_SAVE_CHANGES_MESSAGE, b.saveChangesMessage),
                    appRulesSaved = payload.string(KEY_APP_RULES_SAVED, b.appRulesSaved),
                    ruleExists = payload.string(KEY_RULE_EXISTS, b.ruleExists),
                    ruleAddedTemplate = payload.string(KEY_RULE_ADDED, b.ruleAddedTemplate),
                    ruleKindBlock = payload.string(KEY_RULE_KIND_BLOCK, b.ruleKindBlock),
                    ruleKindAllow = payload.string(KEY_RULE_KIND_ALLOW, b.ruleKindAllow),
                    addDomainTitle = payload.string(KEY_ADD_DOMAIN_TITLE, b.addDomainTitle),
                    domainLabel = payload.string(KEY_DOMAIN_LABEL, b.domainLabel),
                    domainHint = payload.string(KEY_DOMAIN_HINT, b.domainHint),
                    domainFieldHint = payload.string(KEY_DOMAIN_FIELD_HINT, b.domainFieldHint),
                    appRulesCancel = payload.string(KEY_APP_RULES_CANCEL, b.appRulesCancel),
                    add = payload.string(KEY_ADD, b.add),
                    addAllowDomain = payload.string(KEY_ADD_ALLOW_DOMAIN, b.addAllowDomain),
                    allowDomainTitleTemplate = payload.string(
                        KEY_ALLOW_DOMAIN_TITLE,
                        b.allowDomainTitleTemplate,
                    ),
                    noAllowDomains = payload.string(KEY_NO_ALLOW_DOMAINS, b.noAllowDomains),
                    noAllowDomainsSubtitle = payload.string(
                        KEY_NO_ALLOW_DOMAINS_SUBTITLE,
                        b.noAllowDomainsSubtitle,
                    ),
                    deleteTooltip = payload.string(KEY_DELETE_TOOLTIP, b.deleteTooltip),
                    dnsScopeSection = payload.string(KEY_DNS_SCOPE_SECTION, b.dnsScopeSection),
                    scopedCountTemplate = payload.string(KEY_SCOPED_COUNT, b.scopedCountTemplate),
                    addDnsRule = payload.string(KEY_ADD_DNS_RULE, b.addDnsRule),
                    readingRules = payload.string(KEY_READING_RULES, b.readingRules),
                    wait = payload.string(KEY_WAIT, b.wait),
                    ruleDbUnreadable = payload.string(KEY_RULE_DB_UNREADABLE, b.ruleDbUnreadable),
                    ruleDbUnavailable = payload.string(KEY_RULE_DB_UNAVAILABLE, b.ruleDbUnavailable),
                    noScopedRules = payload.string(KEY_NO_SCOPED_RULES, b.noScopedRules),
                    noScopedRulesSubtitle = payload.string(
                        KEY_NO_SCOPED_RULES_SUBTITLE,
                        b.noScopedRulesSubtitle,
                    ),
                    allowlistRow = payload.string(KEY_ALLOWLIST_ROW, b.allowlistRow),
                    blocklistRow = payload.string(KEY_BLOCKLIST_ROW, b.blocklistRow),
                    important = payload.string(KEY_IMPORTANT, b.important),
                    disable = payload.string(KEY_DISABLE, b.disable),
                    enable = payload.string(KEY_ENABLE, b.enable),
                    deleteRuleTitle = payload.string(KEY_DELETE_RULE_TITLE, b.deleteRuleTitle),
                    addRuleTitle = payload.string(KEY_ADD_RULE_TITLE, b.addRuleTitle),
                    ruleDomainHint = payload.string(KEY_RULE_DOMAIN_HINT, b.ruleDomainHint),
                    ruleFieldHint = payload.string(KEY_RULE_FIELD_HINT, b.ruleFieldHint),
                    blocklist = payload.string(KEY_BLOCKLIST, b.blocklist),
                    allowlist = payload.string(KEY_ALLOWLIST, b.allowlist),
                    isolationSection = payload.string(KEY_ISOLATION_SECTION, b.isolationSection),
                    fullBlockToggle = payload.string(KEY_FULL_BLOCK_TOGGLE, b.fullBlockToggle),
                    fullBlockOnTitle = payload.string(KEY_FULL_BLOCK_ON_TITLE, b.fullBlockOnTitle),
                    fullBlockOnBody = payload.string(KEY_FULL_BLOCK_ON_BODY, b.fullBlockOnBody),
                    fullBlockOn = payload.string(KEY_FULL_BLOCK_ON, b.fullBlockOn),
                    fullBlockOff = payload.string(KEY_FULL_BLOCK_OFF, b.fullBlockOff),
                    selectionSave = payload.string(KEY_SELECTION_SAVE, b.selectionSave),
                    selectionSaveTitle = payload.string(
                        KEY_SELECTION_SAVE_TITLE,
                        b.selectionSaveTitle,
                    ),
                    selectionSaveBodyTemplate = payload.string(
                        KEY_SELECTION_SAVE_BODY,
                        b.selectionSaveBodyTemplate,
                    ),
                    selectionSaved = payload.string(KEY_SELECTION_SAVED, b.selectionSaved),
                    selectionNoAppsAvailable = payload.string(
                        KEY_SELECTION_NO_APPS_AVAILABLE,
                        b.selectionNoAppsAvailable,
                    ),
                    selectionNoAppsYet = payload.string(
                        KEY_SELECTION_NO_APPS_YET,
                        b.selectionNoAppsYet,
                    ),
                    selectionCountTemplate = payload.string(
                        KEY_SELECTION_COUNT,
                        b.selectionCountTemplate,
                    ),
                    selectionSwitch = payload.string(KEY_SELECTION_SWITCH, b.selectionSwitch),
                    blockToggle = payload.string(KEY_BLOCK_TOGGLE, b.blockToggle),
                    blockToggleEmpty = payload.string(KEY_BLOCK_TOGGLE_EMPTY, b.blockToggleEmpty),
                    blockSelection = payload.string(KEY_BLOCK_SELECTION, b.blockSelection),
                    excludeSelection = payload.string(KEY_EXCLUDE_SELECTION, b.excludeSelection),
                    appListUnavailable = payload.string(KEY_APP_LIST_UNAVAILABLE, b.appListUnavailable),
                    grantPermission = payload.string(KEY_GRANT_PERMISSION, b.grantPermission),
                    rulesDbUnavailable = payload.string(KEY_RULES_DB_UNAVAILABLE, b.rulesDbUnavailable),
                    noticeInfo = payload.string(KEY_NOTICE_INFO, b.noticeInfo),
                    noticeSuccess = payload.string(KEY_NOTICE_SUCCESS, b.noticeSuccess),
                    noticeWarning = payload.string(KEY_NOTICE_WARNING, b.noticeWarning),
                    noticeError = payload.string(KEY_NOTICE_ERROR, b.noticeError),
                    gotIt = payload.string(KEY_GOT_IT, b.gotIt),
                ),
                initialScreen = payload.string(KEY_INITIAL_SCREEN, fallback.initialScreen),
            )
        }

        const val KEY_INITIAL_SCREEN = "initialScreen"
        const val KEY_TITLE_MAIN = "titleMain"
        const val KEY_TITLE_BLOCKED = "titleBlocked"
        const val KEY_TITLE_EXCLUDED = "titleExcluded"
        const val KEY_MASTER_SECTION = "masterSection"
        const val KEY_MASTER_TOGGLE = "masterToggle"
        const val KEY_NO_CONFIGURED = "noConfigured"
        const val KEY_CONFIGURED_SUMMARY = "configuredSummary"
        const val KEY_MODULE_MORE = "moduleMore"
        const val KEY_BLOCKED_APPS = "blockedApps"
        const val KEY_EXCLUDED_APPS = "excludedApps"
        const val KEY_APPS_COUNT = "appsCount"
        const val KEY_CONFIGURED_CHIP = "configuredChip"
        const val KEY_SYSTEM_CHIP = "systemChip"
        const val KEY_ALLOW_COUNT = "allowCount"
        const val KEY_NO_CONFIGURABLE_APPS = "noConfigurableApps"
        const val KEY_SEARCH = "search"
        const val KEY_CLEAR_SEARCH = "clearSearch"
        const val KEY_NO_MATCH = "noMatch"
        const val KEY_FILTER = "filter"
        const val KEY_SORT = "sort"
        const val KEY_UI_SORT = "uiSort"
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
        const val KEY_SAVE = "save"
        const val KEY_DISCARD = "discard"
        const val KEY_CANCEL = "cancel"
        const val KEY_DELETE = "delete"
        const val KEY_SAVE_CHANGES_TITLE = "saveChangesTitle"
        const val KEY_SAVE_CHANGES_MESSAGE = "saveChangesMessage"
        const val KEY_APP_RULES_SAVED = "appRulesSaved"
        const val KEY_RULE_EXISTS = "ruleExists"
        const val KEY_RULE_ADDED = "ruleAdded"
        const val KEY_RULE_KIND_BLOCK = "ruleKindBlock"
        const val KEY_RULE_KIND_ALLOW = "ruleKindAllow"
        const val KEY_ADD_DOMAIN_TITLE = "addDomainTitle"
        const val KEY_DOMAIN_LABEL = "domainLabel"
        const val KEY_DOMAIN_HINT = "domainHint"
        const val KEY_DOMAIN_FIELD_HINT = "domainFieldHint"
        const val KEY_APP_RULES_CANCEL = "appRulesCancel"
        const val KEY_ADD = "add"
        const val KEY_ADD_ALLOW_DOMAIN = "addAllowDomain"
        const val KEY_ALLOW_DOMAIN_TITLE = "allowDomainTitle"
        const val KEY_NO_ALLOW_DOMAINS = "noAllowDomains"
        const val KEY_NO_ALLOW_DOMAINS_SUBTITLE = "noAllowDomainsSubtitle"
        const val KEY_DELETE_TOOLTIP = "deleteTooltip"
        const val KEY_DNS_SCOPE_SECTION = "dnsScopeSection"
        const val KEY_SCOPED_COUNT = "scopedCount"
        const val KEY_ADD_DNS_RULE = "addDnsRule"
        const val KEY_READING_RULES = "readingRules"
        const val KEY_WAIT = "wait"
        const val KEY_RULE_DB_UNREADABLE = "ruleDbUnreadable"
        const val KEY_RULE_DB_UNAVAILABLE = "ruleDbUnavailable"
        const val KEY_NO_SCOPED_RULES = "noScopedRules"
        const val KEY_NO_SCOPED_RULES_SUBTITLE = "noScopedRulesSubtitle"
        const val KEY_ALLOWLIST_ROW = "allowlistRow"
        const val KEY_BLOCKLIST_ROW = "blocklistRow"
        const val KEY_IMPORTANT = "important"
        const val KEY_DISABLE = "disable"
        const val KEY_ENABLE = "enable"
        const val KEY_DELETE_RULE_TITLE = "deleteRuleTitle"
        const val KEY_ADD_RULE_TITLE = "addRuleTitle"
        const val KEY_RULE_DOMAIN_HINT = "ruleDomainHint"
        const val KEY_RULE_FIELD_HINT = "ruleFieldHint"
        const val KEY_BLOCKLIST = "blocklist"
        const val KEY_ALLOWLIST = "allowlist"
        const val KEY_ISOLATION_SECTION = "isolationSection"
        const val KEY_FULL_BLOCK_TOGGLE = "fullBlockToggle"
        const val KEY_FULL_BLOCK_ON_TITLE = "fullBlockOnTitle"
        const val KEY_FULL_BLOCK_ON_BODY = "fullBlockOnBody"
        const val KEY_FULL_BLOCK_ON = "fullBlockOn"
        const val KEY_FULL_BLOCK_OFF = "fullBlockOff"
        const val KEY_SELECTION_SAVE = "selectionSave"
        const val KEY_SELECTION_SAVE_TITLE = "selectionSaveTitle"
        const val KEY_SELECTION_SAVE_BODY = "selectionSaveBody"
        const val KEY_SELECTION_SAVED = "selectionSaved"
        const val KEY_SELECTION_NO_APPS_AVAILABLE = "selectionNoAppsAvailable"
        const val KEY_SELECTION_NO_APPS_YET = "selectionNoAppsYet"
        const val KEY_SELECTION_COUNT = "selectionCount"
        const val KEY_SELECTION_SWITCH = "selectionSwitch"
        const val KEY_BLOCK_TOGGLE = "blockToggle"
        const val KEY_BLOCK_TOGGLE_EMPTY = "blockToggleEmpty"
        const val KEY_BLOCK_SELECTION = "blockSelection"
        const val KEY_EXCLUDE_SELECTION = "excludeSelection"
        const val KEY_APP_LIST_UNAVAILABLE = "appListUnavailable"
        const val KEY_GRANT_PERMISSION = "grantPermission"
        const val KEY_RULES_DB_UNAVAILABLE = "rulesDbUnavailable"
        const val KEY_NOTICE_INFO = "noticeInfo"
        const val KEY_NOTICE_SUCCESS = "noticeSuccess"
        const val KEY_NOTICE_WARNING = "noticeWarning"
        const val KEY_NOTICE_ERROR = "noticeError"
        const val KEY_GOT_IT = "gotIt"
    }
}
