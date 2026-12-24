package com.haoze.diting.httpsinspection

import com.haoze.diting.composeshared.AppListLabels
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.bool
import com.haoze.diting.composeshared.string

internal data class HttpsInspectionUiState(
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
        val title: String = "HTTPS 检查",
        val groupStatus: String = "检查状态",
        val groupSettings: String = "检查设置",
        val checkingCa: String = "正在检查根证书…",
        val enable: String = "启用 HTTPS 检查",
        val caCert: String = "CA 证书",
        val caStatusMissing: String = "尚未生成：引擎还没有产出 ca.crt",
        val caStatusUntrusted: String = "已生成，但未装进系统信任存储",
        val caStatusTrusted: String = "已生成且已被系统信任",
        val targetApps: String = "目标应用",
        val noApps: String = "未选择任何应用",
        val noAppsHint: String = "未选择目标应用，仅保留 DNS 过滤",
        val selectedAppsTemplate: String = "已选择 {count} 个应用",
        val selectedHintTemplate: String = "已选 {count} 个应用，其余直接转发",
        val hostScopePageTitle: String = "域名范围",
        val hostScopeEmptySubtitle: String = "沿用默认：检查白名单应用访问的公共 80/443 主机",
        val ruleCountTemplate: String = "{count} 条规则",
        val bypassPageTitle: String = "绕过规则",
        val bypassEmpty: String = "未配置自定义绕过规则",
        val advancedTitle: String = "高级设置",
        val needEnable: String = "需先启用 HTTPS 检查",
        val advancedNone: String = "仅解密，不应用附加规则",
        val advancedSummaryTemplate: String = "已启用 {items}",
        val advancedUrlShort: String = "URL 规则",
        val advancedHttp3Short: String = "HTTP/3 (QUIC)",
        val advancedDotShort: String = "加密 DNS (DoT)",
        val caRequiredTitle: String = "需要先安装根证书",
        val caRequiredBodyTemplate: String =
            "HTTPS 检查要把解密后的明文交回应用，必须由系统的根证书信任链认可谛听的根证书。当前是「{problem}」，所以还不能选择目标应用。\n\n去 CA 证书页生成并安装证书？",
        val goInstall: String = "前往安装",
        val caReadingBody: String = "正在读取根证书状态，请稍后再试。",
        val caMissing: String = "尚未生成根证书：前往 CA 证书页生成",
        val caNotInstalled: String = "证书已生成但未安装到系统信任存储",
        val caReadyShort: String = "证书已就绪",
        val needDomainRulesTitle: String = "还需要开启域名规则",
        val needDomainRulesBody: String =
            "HTTPS 检查负责解密，域名规则负责决定解密后的流量怎么处理。当前域名规则是关闭状态，只开检查不会有任何拦截效果。\n\n是否同时开启域名规则？",
        val enableAll: String = "全部开启",
        val cancel: String = "取消",
        val later: String = "稍后",
        val gotIt: String = "知道了",
        val add: String = "添加",
        val delete: String = "删除",
        val copy: String = "复制",
        val close: String = "关闭",
        val unknownReason: String = "未知原因",
        val noticeInfo: String = "提示",
        val noticeSuccess: String = "成功",
        val noticeWarning: String = "警告",
        val noticeError: String = "错误",
        // CA 页面
        val caTitle: String = "CA 证书设置",
        val caSectionStatus: String = "证书状态",
        val caRootStatus: String = "根证书状态",
        val caVerified: String = "已验证",
        val caUnverified: String = "未验证",
        val caReadFailed: String = "读取失败",
        val caFingerprint: String = "证书指纹",
        val caNoFingerprint: String = "尚未生成证书时没有指纹",
        val caFingerprintSubtitle: String = "SHA-256（点击查看完整指纹）",
        val caViewPem: String = "查看证书内容",
        val caSectionActions: String = "证书操作",
        val caGuide: String = "安装与卸载指南",
        val caDownload: String = "下载根证书",
        val caInstalled: String = "已安装",
        val caNotInstalledLabel: String = "未安装",
        val caNoCertificate: String = "还没有可用证书，请先点「重新生成根证书」",
        val caRegenerate: String = "重新生成根证书",
        val caDownloadsDir: String = "下载目录",
        val caSaveFailedTemplate: String = "证书文件保存失败（{error}）。",
        val caSavedHintTemplate: String =
            "已保存到 {name}，可在「加密与凭据 → 安装证书」里选中它",
        val caRegenerateTitle: String = "重新生成根证书？",
        val caRegenerateBody: String =
            "会删除现有的 ca.crt / ca.key 与黑名单缓存。已安装的旧证书随即失效，之前被信任的所有连接都需要重新安装新证书，HTTPS 检查也会被自动关闭。",
        val caRegenerateAction: String = "重新生成",
        val caGenerateFailedTemplate: String = "生成失败：{error}",
        val caGenerated: String = "已生成新证书，请前往系统设置安装",
        val caFingerprintTitle: String = "证书指纹（SHA-256）",
        val caFingerprintCopied: String = "指纹已复制",
        val caPemTitle: String = "根证书 PEM",
        val caPemCopied: String = "证书内容已复制",
        val caOperationError: String = "系统服务异常 · 错误码 SY99",
        // CA 指南
        val caGuideTitle: String = "CA 证书指南",
        val caWhyTitle: String = "为什么需要安装",
        val caWhyBody: String =
            "HTTPS 流量检查需要在设备上建立一条本地解密通道。系统只信任「用户」证书区里手工安装的根证书，应用无法代替你点这一步。",
        val caStepsTitle: String = "安装步骤",
        val caStep1: String =
            "1. 在「CA 证书设置」里点「安装根证书」，应用会把证书文件存进下载目录，再交给系统安装器。",
        val caStep2: String =
            "2. Android 11 起系统安装器通常只提示前往设置，这是平台限制，不是应用故障。请从「设置 → 安全 → 加密与凭据 → 安装证书 → CA 证书」里选中下载目录里的那个 .crt 文件。",
        val caStep3: String = "3. 安装时系统会要求屏幕锁或指纹；设备没有锁屏时无法安装，需先设一个 PIN。",
        val caStep4: String = "4. 回到本页，状态应变成「已验证」；没变就退出重进该页重新检查。",
        val caWhichAppsTitle: String = "哪些应用能被检查",
        val caWhichAppsBody: String =
            "系统只信任「用户」证书区的根证书，而 targetSdk 24（Android 7.0）及以上的应用默认不信任用户证书。只有自带网络安全配置允许用户 CA 的应用，其 HTTPS 才能被解密并看到明文。",
        val caWhichAppsWarning: String =
            "其余应用的 HTTPS 请求会被记录为「失败 / client_tls」，这是应用的证书绑定或系统策略导致的，属于预期行为；这类应用应加入绕过规则。",
        val caRiskTitle: String = "卸载与风险",
        val caRiskWarning: String =
            "根证书一旦装进用户信任区，任何持有对应私钥的软件都能解密本机流量。不再使用时请到系统设置里删除它，并在本页「重新生成根证书」作废旧私钥。",
        val caRiskPinning: String =
            "部分应用使用证书绑定（SSL Pinning），装证书后仍会连接失败；这类应用应加入绕过规则，而不是反复重装证书。",
        // 高级设置
        val protocolSection: String = "协议与兼容性",
        val blockHttp3: String = "拦截 HTTP/3 (QUIC)",
        val blockHttp3Subtitle: String = "阻断 QUIC 促使回退至 TCP 以便解密；若异常请关闭",
        val blockDot: String = "阻断加密 DNS (DoT)",
        val blockDotSubtitle: String = "阻断 TCP 853 端口，防止绕过域名规则",
        // 绕过规则
        val bypassTitleTemplate: String = "HTTPS 绕过规则（{count}）",
        val bypassAddTitle: String = "添加绕过域名",
        val bypassSuffix: String = "域名后缀",
        val bypassSuffixBody: String = "匹配该后缀及其子域名；不参与 HTTPS 解密",
        // 域名范围
        val hostScopeTitleTemplate: String = "检查域名范围（{count}）",
        val hostScopeEmpty: String = "未配置域名范围",
        val hostScopeRowSubtitle: String = "命中此条目的主机才会被解密",
        val hostScopeExcludeSubtitle: String = "排除项 · 命中后不再解密，直接透传",
        val hostScopeAddTitle: String = "添加域名范围规则",
        val hostScopeAdd: String = "添加",
        val hostScopeField: String = "域名或匹配语法",
        val hostScopeHelper: String =
            "支持 example.com、*.example.com、host:port 与 <ip-address>；前缀 !、- 或 @@ 表示排除",
        val hostScopeOrderHint: String = "规则按列表顺序求值，排除项需要写在更宽的包含项之前",
        val hostScopeAcceptedTemplate: String = "引擎已接受 {count} 条规则",
        val hostScopeRejectedTemplate: String = "{count} 条规则无法解析：{detail}",
        val hostScopeSavedOnly: String = "隧道未运行，规则已保存，将在下次启动时下发",
        val hostScopeApplyFailedTemplate: String = "主机范围未能下发：{reason}",
        val hostScopeDuplicate: String = "该规则已存在",
        val hostScopeMalformedError: String = "配置内容无效 · 错误码 CF01",
        val hostScopeTransportError: String = "系统服务异常 · 错误码 SY99",
        // 应用选择
        val appsTitle: String = "选择检查应用",
        val selectVisible: String = "全选当前结果",
        val deselectVisible: String = "取消当前结果",
        val appsCountTemplate: String = "已选择 {selected} 个应用（可见 {visible}）",
        val search: String = "搜索",
        val clearSearch: String = "清除搜索",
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

        fun selectedApps(count: Int) = fill(selectedAppsTemplate, "count" to count.toString())
        fun selectedHint(count: Int) = fill(selectedHintTemplate, "count" to count.toString())
        fun ruleCount(count: Int) = fill(ruleCountTemplate, "count" to count.toString())
        fun advancedSummary(items: String) = fill(advancedSummaryTemplate, "items" to items)
        fun caRequiredBody(problem: String) = fill(caRequiredBodyTemplate, "problem" to problem)
        fun caSaveFailed(error: String) = fill(caSaveFailedTemplate, "error" to error)
        fun caSavedHint(name: String) = fill(caSavedHintTemplate, "name" to name)
        fun caGenerateFailed(error: String) = fill(caGenerateFailedTemplate, "error" to error)
        fun bypassTitle(count: Int) = fill(bypassTitleTemplate, "count" to count.toString())
        fun hostScopeTitle(count: Int) = fill(hostScopeTitleTemplate, "count" to count.toString())
        fun hostScopeAccepted(count: Int) = fill(hostScopeAcceptedTemplate, "count" to count.toString())
        fun hostScopeRejected(count: Int, detail: String) = fill(
            hostScopeRejectedTemplate,
            "count" to count.toString(),
            "detail" to detail,
        )
        fun hostScopeApplyFailed(reason: String) =
            fill(hostScopeApplyFailedTemplate, "reason" to reason)
        fun appsCount(selected: Int, visible: Int) = fill(
            appsCountTemplate,
            "selected" to selected.toString(),
            "visible" to visible.toString(),
        )
    }

    companion object {
        fun default(): HttpsInspectionUiState = HttpsInspectionUiState(
            chrome = ComposePageChrome.fromPayload(null),
            strings = Strings(),
        )

        fun fromPayload(payload: Map<*, *>?): HttpsInspectionUiState {
            val fallback = default()
            if (payload == null) return fallback
            val base = fallback.strings
            fun str(key: String, default: String) = payload.string(key, default)
            return HttpsInspectionUiState(
                chrome = ComposePageChrome.fromPayload(payload),
                initialScreen = str(KEY_INITIAL_SCREEN, fallback.initialScreen),
                strings = Strings(
                    title = str(KEY_TITLE, base.title),
                    groupStatus = str(KEY_GROUP_STATUS, base.groupStatus),
                    groupSettings = str(KEY_GROUP_SETTINGS, base.groupSettings),
                    checkingCa = str(KEY_CHECKING_CA, base.checkingCa),
                    enable = str(KEY_ENABLE, base.enable),
                    caCert = str(KEY_CA_CERT, base.caCert),
                    caStatusMissing = str(KEY_CA_STATUS_MISSING, base.caStatusMissing),
                    caStatusUntrusted = str(KEY_CA_STATUS_UNTRUSTED, base.caStatusUntrusted),
                    caStatusTrusted = str(KEY_CA_STATUS_TRUSTED, base.caStatusTrusted),
                    targetApps = str(KEY_TARGET_APPS, base.targetApps),
                    noApps = str(KEY_NO_APPS, base.noApps),
                    noAppsHint = str(KEY_NO_APPS_HINT, base.noAppsHint),
                    selectedAppsTemplate = str(KEY_SELECTED_APPS, base.selectedAppsTemplate),
                    selectedHintTemplate = str(KEY_SELECTED_HINT, base.selectedHintTemplate),
                    hostScopePageTitle = str(KEY_HOST_SCOPE_PAGE_TITLE, base.hostScopePageTitle),
                    hostScopeEmptySubtitle = str(KEY_HOST_SCOPE_EMPTY_SUBTITLE, base.hostScopeEmptySubtitle),
                    ruleCountTemplate = str(KEY_RULE_COUNT, base.ruleCountTemplate),
                    bypassPageTitle = str(KEY_BYPASS_PAGE_TITLE, base.bypassPageTitle),
                    bypassEmpty = str(KEY_BYPASS_EMPTY, base.bypassEmpty),
                    advancedTitle = str(KEY_ADVANCED_TITLE, base.advancedTitle),
                    needEnable = str(KEY_NEED_ENABLE, base.needEnable),
                    advancedNone = str(KEY_ADVANCED_NONE, base.advancedNone),
                    advancedSummaryTemplate = str(KEY_ADVANCED_SUMMARY, base.advancedSummaryTemplate),
                    advancedUrlShort = str(KEY_ADVANCED_URL_SHORT, base.advancedUrlShort),
                    advancedHttp3Short = str(KEY_ADVANCED_HTTP3_SHORT, base.advancedHttp3Short),
                    advancedDotShort = str(KEY_ADVANCED_DOT_SHORT, base.advancedDotShort),
                    caRequiredTitle = str(KEY_CA_REQUIRED_TITLE, base.caRequiredTitle),
                    caRequiredBodyTemplate = str(KEY_CA_REQUIRED_BODY, base.caRequiredBodyTemplate),
                    goInstall = str(KEY_GO_INSTALL, base.goInstall),
                    caReadingBody = str(KEY_CA_READING_BODY, base.caReadingBody),
                    caMissing = str(KEY_CA_MISSING, base.caMissing),
                    caNotInstalled = str(KEY_CA_NOT_INSTALLED, base.caNotInstalled),
                    caReadyShort = str(KEY_CA_READY_SHORT, base.caReadyShort),
                    needDomainRulesTitle = str(KEY_NEED_DOMAIN_RULES_TITLE, base.needDomainRulesTitle),
                    needDomainRulesBody = str(KEY_NEED_DOMAIN_RULES_BODY, base.needDomainRulesBody),
                    enableAll = str(KEY_ENABLE_ALL, base.enableAll),
                    cancel = str(KEY_CANCEL, base.cancel),
                    later = str(KEY_LATER, base.later),
                    gotIt = str(KEY_GOT_IT, base.gotIt),
                    add = str(KEY_ADD, base.add),
                    delete = str(KEY_DELETE, base.delete),
                    copy = str(KEY_COPY, base.copy),
                    close = str(KEY_CLOSE, base.close),
                    unknownReason = str(KEY_UNKNOWN_REASON, base.unknownReason),
                    noticeInfo = str(KEY_NOTICE_INFO, base.noticeInfo),
                    noticeSuccess = str(KEY_NOTICE_SUCCESS, base.noticeSuccess),
                    noticeWarning = str(KEY_NOTICE_WARNING, base.noticeWarning),
                    noticeError = str(KEY_NOTICE_ERROR, base.noticeError),
                    caTitle = str(KEY_CA_TITLE, base.caTitle),
                    caSectionStatus = str(KEY_CA_SECTION_STATUS, base.caSectionStatus),
                    caRootStatus = str(KEY_CA_ROOT_STATUS, base.caRootStatus),
                    caVerified = str(KEY_CA_VERIFIED, base.caVerified),
                    caUnverified = str(KEY_CA_UNVERIFIED, base.caUnverified),
                    caReadFailed = str(KEY_CA_READ_FAILED, base.caReadFailed),
                    caFingerprint = str(KEY_CA_FINGERPRINT, base.caFingerprint),
                    caNoFingerprint = str(KEY_CA_NO_FINGERPRINT, base.caNoFingerprint),
                    caFingerprintSubtitle = str(KEY_CA_FINGERPRINT_SUBTITLE, base.caFingerprintSubtitle),
                    caViewPem = str(KEY_CA_VIEW_PEM, base.caViewPem),
                    caSectionActions = str(KEY_CA_SECTION_ACTIONS, base.caSectionActions),
                    caGuide = str(KEY_CA_GUIDE, base.caGuide),
                    caDownload = str(KEY_CA_DOWNLOAD, base.caDownload),
                    caInstalled = str(KEY_CA_INSTALLED, base.caInstalled),
                    caNotInstalledLabel = str(KEY_CA_NOT_INSTALLED_LABEL, base.caNotInstalledLabel),
                    caNoCertificate = str(KEY_CA_NO_CERTIFICATE, base.caNoCertificate),
                    caRegenerate = str(KEY_CA_REGENERATE, base.caRegenerate),
                    caDownloadsDir = str(KEY_CA_DOWNLOADS_DIR, base.caDownloadsDir),
                    caSaveFailedTemplate = str(KEY_CA_SAVE_FAILED, base.caSaveFailedTemplate),
                    caSavedHintTemplate = str(KEY_CA_SAVED_HINT, base.caSavedHintTemplate),
                    caRegenerateTitle = str(KEY_CA_REGENERATE_TITLE, base.caRegenerateTitle),
                    caRegenerateBody = str(KEY_CA_REGENERATE_BODY, base.caRegenerateBody),
                    caRegenerateAction = str(KEY_CA_REGENERATE_ACTION, base.caRegenerateAction),
                    caGenerateFailedTemplate = str(KEY_CA_GENERATE_FAILED, base.caGenerateFailedTemplate),
                    caGenerated = str(KEY_CA_GENERATED, base.caGenerated),
                    caFingerprintTitle = str(KEY_CA_FINGERPRINT_TITLE, base.caFingerprintTitle),
                    caFingerprintCopied = str(KEY_CA_FINGERPRINT_COPIED, base.caFingerprintCopied),
                    caPemTitle = str(KEY_CA_PEM_TITLE, base.caPemTitle),
                    caPemCopied = str(KEY_CA_PEM_COPIED, base.caPemCopied),
                    caOperationError = str(KEY_CA_OPERATION_ERROR, base.caOperationError),
                    caGuideTitle = str(KEY_CA_GUIDE_TITLE, base.caGuideTitle),
                    caWhyTitle = str(KEY_CA_WHY_TITLE, base.caWhyTitle),
                    caWhyBody = str(KEY_CA_WHY_BODY, base.caWhyBody),
                    caStepsTitle = str(KEY_CA_STEPS_TITLE, base.caStepsTitle),
                    caStep1 = str(KEY_CA_STEP1, base.caStep1),
                    caStep2 = str(KEY_CA_STEP2, base.caStep2),
                    caStep3 = str(KEY_CA_STEP3, base.caStep3),
                    caStep4 = str(KEY_CA_STEP4, base.caStep4),
                    caWhichAppsTitle = str(KEY_CA_WHICH_APPS_TITLE, base.caWhichAppsTitle),
                    caWhichAppsBody = str(KEY_CA_WHICH_APPS_BODY, base.caWhichAppsBody),
                    caWhichAppsWarning = str(KEY_CA_WHICH_APPS_WARNING, base.caWhichAppsWarning),
                    caRiskTitle = str(KEY_CA_RISK_TITLE, base.caRiskTitle),
                    caRiskWarning = str(KEY_CA_RISK_WARNING, base.caRiskWarning),
                    caRiskPinning = str(KEY_CA_RISK_PINNING, base.caRiskPinning),
                    protocolSection = str(KEY_PROTOCOL_SECTION, base.protocolSection),
                    blockHttp3 = str(KEY_BLOCK_HTTP3, base.blockHttp3),
                    blockHttp3Subtitle = str(KEY_BLOCK_HTTP3_SUBTITLE, base.blockHttp3Subtitle),
                    blockDot = str(KEY_BLOCK_DOT, base.blockDot),
                    blockDotSubtitle = str(KEY_BLOCK_DOT_SUBTITLE, base.blockDotSubtitle),
                    bypassTitleTemplate = str(KEY_BYPASS_TITLE, base.bypassTitleTemplate),
                    bypassAddTitle = str(KEY_BYPASS_ADD_TITLE, base.bypassAddTitle),
                    bypassSuffix = str(KEY_BYPASS_SUFFIX, base.bypassSuffix),
                    bypassSuffixBody = str(KEY_BYPASS_SUFFIX_BODY, base.bypassSuffixBody),
                    hostScopeTitleTemplate = str(KEY_HOST_SCOPE_TITLE, base.hostScopeTitleTemplate),
                    hostScopeEmpty = str(KEY_HOST_SCOPE_EMPTY, base.hostScopeEmpty),
                    hostScopeRowSubtitle = str(KEY_HOST_SCOPE_ROW_SUBTITLE, base.hostScopeRowSubtitle),
                    hostScopeExcludeSubtitle = str(KEY_HOST_SCOPE_EXCLUDE_SUBTITLE, base.hostScopeExcludeSubtitle),
                    hostScopeAddTitle = str(KEY_HOST_SCOPE_ADD_TITLE, base.hostScopeAddTitle),
                    hostScopeAdd = str(KEY_HOST_SCOPE_ADD, base.hostScopeAdd),
                    hostScopeField = str(KEY_HOST_SCOPE_FIELD, base.hostScopeField),
                    hostScopeHelper = str(KEY_HOST_SCOPE_HELPER, base.hostScopeHelper),
                    hostScopeOrderHint = str(KEY_HOST_SCOPE_ORDER_HINT, base.hostScopeOrderHint),
                    hostScopeAcceptedTemplate = str(KEY_HOST_SCOPE_ACCEPTED, base.hostScopeAcceptedTemplate),
                    hostScopeRejectedTemplate = str(KEY_HOST_SCOPE_REJECTED, base.hostScopeRejectedTemplate),
                    hostScopeSavedOnly = str(KEY_HOST_SCOPE_SAVED_ONLY, base.hostScopeSavedOnly),
                    hostScopeApplyFailedTemplate = str(KEY_HOST_SCOPE_APPLY_FAILED, base.hostScopeApplyFailedTemplate),
                    hostScopeDuplicate = str(KEY_HOST_SCOPE_DUPLICATE, base.hostScopeDuplicate),
                    hostScopeMalformedError = str(KEY_HOST_SCOPE_MALFORMED, base.hostScopeMalformedError),
                    hostScopeTransportError = str(KEY_HOST_SCOPE_TRANSPORT, base.hostScopeTransportError),
                    appsTitle = str(KEY_APPS_TITLE, base.appsTitle),
                    selectVisible = str(KEY_SELECT_VISIBLE, base.selectVisible),
                    deselectVisible = str(KEY_DESELECT_VISIBLE, base.deselectVisible),
                    appsCountTemplate = str(KEY_APPS_COUNT, base.appsCountTemplate),
                    search = str(KEY_SEARCH, base.search),
                    clearSearch = str(KEY_CLEAR_SEARCH, base.clearSearch),
                    noAppsAvailable = str(KEY_NO_APPS_AVAILABLE, base.noAppsAvailable),
                    noMatch = str(KEY_NO_MATCH, base.noMatch),
                    filter = str(KEY_FILTER, base.filter),
                    sort = str(KEY_SORT, base.sort),
                    filterAll = str(KEY_FILTER_ALL, base.filterAll),
                    filterSystem = str(KEY_FILTER_SYSTEM, base.filterSystem),
                    filterUser = str(KEY_FILTER_USER, base.filterUser),
                    filterSelected = str(KEY_FILTER_SELECTED, base.filterSelected),
                    sortLabelAsc = str(KEY_SORT_LABEL_ASC, base.sortLabelAsc),
                    sortLabelDesc = str(KEY_SORT_LABEL_DESC, base.sortLabelDesc),
                    sortPackageAsc = str(KEY_SORT_PACKAGE_ASC, base.sortPackageAsc),
                    sortPackageDesc = str(KEY_SORT_PACKAGE_DESC, base.sortPackageDesc),
                    selectAll = str(KEY_SELECT_ALL, base.selectAll),
                    clear = str(KEY_CLEAR, base.clear),
                    invert = str(KEY_INVERT, base.invert),
                ),
            )
        }

        const val KEY_INITIAL_SCREEN = "initialScreen"
        const val KEY_TITLE = "title"
        const val KEY_GROUP_STATUS = "groupStatus"
        const val KEY_GROUP_SETTINGS = "groupSettings"
        const val KEY_CHECKING_CA = "checkingCa"
        const val KEY_ENABLE = "enable"
        const val KEY_CA_CERT = "caCert"
        const val KEY_CA_STATUS_MISSING = "caStatusMissing"
        const val KEY_CA_STATUS_UNTRUSTED = "caStatusUntrusted"
        const val KEY_CA_STATUS_TRUSTED = "caStatusTrusted"
        const val KEY_TARGET_APPS = "targetApps"
        const val KEY_NO_APPS = "noApps"
        const val KEY_NO_APPS_HINT = "noAppsHint"
        const val KEY_SELECTED_APPS = "selectedApps"
        const val KEY_SELECTED_HINT = "selectedHint"
        const val KEY_HOST_SCOPE_PAGE_TITLE = "hostScopePageTitle"
        const val KEY_HOST_SCOPE_EMPTY_SUBTITLE = "hostScopeEmptySubtitle"
        const val KEY_RULE_COUNT = "ruleCount"
        const val KEY_BYPASS_PAGE_TITLE = "bypassPageTitle"
        const val KEY_BYPASS_EMPTY = "bypassEmpty"
        const val KEY_ADVANCED_TITLE = "advancedTitle"
        const val KEY_NEED_ENABLE = "needEnable"
        const val KEY_ADVANCED_NONE = "advancedNone"
        const val KEY_ADVANCED_SUMMARY = "advancedSummary"
        const val KEY_ADVANCED_URL_SHORT = "advancedUrlShort"
        const val KEY_ADVANCED_HTTP3_SHORT = "advancedHttp3Short"
        const val KEY_ADVANCED_DOT_SHORT = "advancedDotShort"
        const val KEY_CA_REQUIRED_TITLE = "caRequiredTitle"
        const val KEY_CA_REQUIRED_BODY = "caRequiredBody"
        const val KEY_GO_INSTALL = "goInstall"
        const val KEY_CA_READING_BODY = "caReadingBody"
        const val KEY_CA_MISSING = "caMissing"
        const val KEY_CA_NOT_INSTALLED = "caNotInstalled"
        const val KEY_CA_READY_SHORT = "caReadyShort"
        const val KEY_NEED_DOMAIN_RULES_TITLE = "needDomainRulesTitle"
        const val KEY_NEED_DOMAIN_RULES_BODY = "needDomainRulesBody"
        const val KEY_ENABLE_ALL = "enableAll"
        const val KEY_CANCEL = "cancel"
        const val KEY_LATER = "later"
        const val KEY_GOT_IT = "gotIt"
        const val KEY_ADD = "add"
        const val KEY_DELETE = "delete"
        const val KEY_COPY = "copy"
        const val KEY_CLOSE = "close"
        const val KEY_UNKNOWN_REASON = "unknownReason"
        const val KEY_NOTICE_INFO = "noticeInfo"
        const val KEY_NOTICE_SUCCESS = "noticeSuccess"
        const val KEY_NOTICE_WARNING = "noticeWarning"
        const val KEY_NOTICE_ERROR = "noticeError"
        const val KEY_CA_TITLE = "caTitle"
        const val KEY_CA_SECTION_STATUS = "caSectionStatus"
        const val KEY_CA_ROOT_STATUS = "caRootStatus"
        const val KEY_CA_VERIFIED = "caVerified"
        const val KEY_CA_UNVERIFIED = "caUnverified"
        const val KEY_CA_READ_FAILED = "caReadFailed"
        const val KEY_CA_FINGERPRINT = "caFingerprint"
        const val KEY_CA_NO_FINGERPRINT = "caNoFingerprint"
        const val KEY_CA_FINGERPRINT_SUBTITLE = "caFingerprintSubtitle"
        const val KEY_CA_VIEW_PEM = "caViewPem"
        const val KEY_CA_SECTION_ACTIONS = "caSectionActions"
        const val KEY_CA_GUIDE = "caGuide"
        const val KEY_CA_DOWNLOAD = "caDownload"
        const val KEY_CA_INSTALLED = "caInstalled"
        const val KEY_CA_NOT_INSTALLED_LABEL = "caNotInstalledLabel"
        const val KEY_CA_NO_CERTIFICATE = "caNoCertificate"
        const val KEY_CA_REGENERATE = "caRegenerate"
        const val KEY_CA_DOWNLOADS_DIR = "caDownloadsDir"
        const val KEY_CA_SAVE_FAILED = "caSaveFailed"
        const val KEY_CA_SAVED_HINT = "caSavedHint"
        const val KEY_CA_REGENERATE_TITLE = "caRegenerateTitle"
        const val KEY_CA_REGENERATE_BODY = "caRegenerateBody"
        const val KEY_CA_REGENERATE_ACTION = "caRegenerateAction"
        const val KEY_CA_GENERATE_FAILED = "caGenerateFailed"
        const val KEY_CA_GENERATED = "caGenerated"
        const val KEY_CA_FINGERPRINT_TITLE = "caFingerprintTitle"
        const val KEY_CA_FINGERPRINT_COPIED = "caFingerprintCopied"
        const val KEY_CA_PEM_TITLE = "caPemTitle"
        const val KEY_CA_PEM_COPIED = "caPemCopied"
        const val KEY_CA_OPERATION_ERROR = "caOperationError"
        const val KEY_CA_GUIDE_TITLE = "caGuideTitle"
        const val KEY_CA_WHY_TITLE = "caWhyTitle"
        const val KEY_CA_WHY_BODY = "caWhyBody"
        const val KEY_CA_STEPS_TITLE = "caStepsTitle"
        const val KEY_CA_STEP1 = "caStep1"
        const val KEY_CA_STEP2 = "caStep2"
        const val KEY_CA_STEP3 = "caStep3"
        const val KEY_CA_STEP4 = "caStep4"
        const val KEY_CA_WHICH_APPS_TITLE = "caWhichAppsTitle"
        const val KEY_CA_WHICH_APPS_BODY = "caWhichAppsBody"
        const val KEY_CA_WHICH_APPS_WARNING = "caWhichAppsWarning"
        const val KEY_CA_RISK_TITLE = "caRiskTitle"
        const val KEY_CA_RISK_WARNING = "caRiskWarning"
        const val KEY_CA_RISK_PINNING = "caRiskPinning"
        const val KEY_PROTOCOL_SECTION = "protocolSection"
        const val KEY_BLOCK_HTTP3 = "blockHttp3"
        const val KEY_BLOCK_HTTP3_SUBTITLE = "blockHttp3Subtitle"
        const val KEY_BLOCK_DOT = "blockDot"
        const val KEY_BLOCK_DOT_SUBTITLE = "blockDotSubtitle"
        const val KEY_BYPASS_TITLE = "bypassTitle"
        const val KEY_BYPASS_ADD_TITLE = "bypassAddTitle"
        const val KEY_BYPASS_SUFFIX = "bypassSuffix"
        const val KEY_BYPASS_SUFFIX_BODY = "bypassSuffixBody"
        const val KEY_HOST_SCOPE_TITLE = "hostScopeTitle"
        const val KEY_HOST_SCOPE_EMPTY = "hostScopeEmpty"
        const val KEY_HOST_SCOPE_ROW_SUBTITLE = "hostScopeRowSubtitle"
        const val KEY_HOST_SCOPE_EXCLUDE_SUBTITLE = "hostScopeExcludeSubtitle"
        const val KEY_HOST_SCOPE_ADD_TITLE = "hostScopeAddTitle"
        const val KEY_HOST_SCOPE_ADD = "hostScopeAdd"
        const val KEY_HOST_SCOPE_FIELD = "hostScopeField"
        const val KEY_HOST_SCOPE_HELPER = "hostScopeHelper"
        const val KEY_HOST_SCOPE_ORDER_HINT = "hostScopeOrderHint"
        const val KEY_HOST_SCOPE_ACCEPTED = "hostScopeAccepted"
        const val KEY_HOST_SCOPE_REJECTED = "hostScopeRejected"
        const val KEY_HOST_SCOPE_SAVED_ONLY = "hostScopeSavedOnly"
        const val KEY_HOST_SCOPE_APPLY_FAILED = "hostScopeApplyFailed"
        const val KEY_HOST_SCOPE_DUPLICATE = "hostScopeDuplicate"
        const val KEY_HOST_SCOPE_MALFORMED = "hostScopeMalformed"
        const val KEY_HOST_SCOPE_TRANSPORT = "hostScopeTransport"
        const val KEY_APPS_TITLE = "appsTitle"
        const val KEY_SELECT_VISIBLE = "selectVisible"
        const val KEY_DESELECT_VISIBLE = "deselectVisible"
        const val KEY_APPS_COUNT = "appsCount"
        const val KEY_SEARCH = "search"
        const val KEY_CLEAR_SEARCH = "clearSearch"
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
    }
}
