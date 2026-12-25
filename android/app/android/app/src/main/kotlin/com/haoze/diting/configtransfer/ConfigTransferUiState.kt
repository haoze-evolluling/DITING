package com.haoze.diting.configtransfer

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string
import org.json.JSONArray

/** 配置备份分组（`BackupGroup`）在界面快照里的静态文案。 */
internal data class ConfigTransferGroup(val key: String, val title: String)

internal data class ConfigTransferHistoryItem(
    val name: String,
    val title: String,
    val subtitle: String,
)

/** 导入/恢复结果对话框里的一行文本。 */
internal data class ConfigTransferDialogLine(val style: String, val text: String)

internal data class ConfigTransferImportDialog(
    val title: String,
    val statusLabel: String,
    val failed: Boolean,
    val fatalError: String,
    val lines: List<ConfigTransferDialogLine>,
    val doneLabel: String,
) {
    companion object {
        fun fromMap(map: Map<*, *>?): ConfigTransferImportDialog? {
            if (map == null) return null
            val title = map["title"] as? String ?: return null
            return ConfigTransferImportDialog(
                title = title,
                statusLabel = map["statusLabel"] as? String ?: "",
                failed = map["failed"] == true,
                fatalError = map["fatalError"] as? String ?: "",
                lines = parseDialogLines(map["linesJson"] as? String),
                doneLabel = map["doneLabel"] as? String ?: "完成",
            )
        }
    }
}

private fun parseDialogLines(raw: String?): List<ConfigTransferDialogLine> {
    if (raw.isNullOrEmpty()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val text = item.optString("text")
                if (text.isNotEmpty()) {
                    add(
                        ConfigTransferDialogLine(
                            style = item.optString("style", "body"),
                            text = text,
                        ),
                    )
                }
            }
        }
    }.getOrDefault(emptyList())
}

/** 由 Flutter 侧推送的动态状态快照（自动备份设置、信息、历史记录与 WebDAV 状态）。 */
internal data class ConfigTransferState(
    val autoEnabled: Boolean = true,
    val autoIntervalHours: Int = 24,
    val autoRetentionDays: Int = 10,
    val intervalMin: Int = 1,
    val intervalMax: Int = 720,
    val retentionMin: Int = 1,
    val retentionMax: Int = 365,
    val autoIntervalText: String = "每 24 小时备份一次",
    val autoRetentionText: String = "保留最近 10 天",
    val autoStatusText: String = "还没有自动备份",
    val autoRestoreSubtitle: String = "还没有可恢复的自动备份",
    val autoLatestTime: String = "",
    val mainAutoSubtitle: String = "每 24 小时备份一次",
    val mainHistorySubtitle: String = "暂无备份记录",
    val historyStatus: String = "loading",
    val historyError: String = "",
    val history: List<ConfigTransferHistoryItem> = emptyList(),
    val davServer: String = "",
    val davUsername: String = "",
    val davPassword: String = "",
    val davPath: String = "/diting/",
    val davStatus: String = "idle",
    val davMessage: String = "",
) {
    val hasLatestBackup: Boolean get() = autoLatestTime.isNotEmpty()

    val davConfigured: Boolean get() = davServer.isNotEmpty() && davUsername.isNotEmpty()

    companion object {
        fun fromMap(map: Map<*, *>?): ConfigTransferState {
            val fallback = ConfigTransferState()
            if (map == null) return fallback
            fun int(key: String, default: Int): Int =
                (map[key] as? Number)?.toInt() ?: default

            return ConfigTransferState(
                autoEnabled = map["autoEnabled"] as? Boolean ?: fallback.autoEnabled,
                autoIntervalHours = int("autoIntervalHours", fallback.autoIntervalHours),
                autoRetentionDays = int("autoRetentionDays", fallback.autoRetentionDays),
                intervalMin = int("intervalMin", fallback.intervalMin),
                intervalMax = int("intervalMax", fallback.intervalMax),
                retentionMin = int("retentionMin", fallback.retentionMin),
                retentionMax = int("retentionMax", fallback.retentionMax),
                autoIntervalText = map.string("autoIntervalText", fallback.autoIntervalText),
                autoRetentionText = map.string("autoRetentionText", fallback.autoRetentionText),
                autoStatusText = map.string("autoStatusText", fallback.autoStatusText),
                autoRestoreSubtitle = map.string("autoRestoreSubtitle", fallback.autoRestoreSubtitle),
                autoLatestTime = (map["autoLatestTime"] as? String) ?: "",
                mainAutoSubtitle = map.string("mainAutoSubtitle", fallback.mainAutoSubtitle),
                mainHistorySubtitle = map.string("mainHistorySubtitle", fallback.mainHistorySubtitle),
                historyStatus = map.string("historyStatus", fallback.historyStatus),
                historyError = (map["historyError"] as? String) ?: "",
                history = parseHistory(map["historyJson"] as? String),
                davServer = (map["davServer"] as? String) ?: "",
                davUsername = (map["davUsername"] as? String) ?: "",
                davPassword = (map["davPassword"] as? String) ?: "",
                davPath = (map["davPath"] as? String) ?: "",
                davStatus = map.string("davStatus", fallback.davStatus),
                davMessage = (map["davMessage"] as? String) ?: "",
            )
        }

        private fun parseHistory(raw: String?): List<ConfigTransferHistoryItem> {
            if (raw.isNullOrEmpty()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                buildList {
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: continue
                        val name = item.optString("name")
                        if (name.isEmpty()) continue
                        add(
                            ConfigTransferHistoryItem(
                                name = name,
                                title = item.optString("title"),
                                subtitle = item.optString("subtitle"),
                            ),
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}

/** 备份与迁移各页面的本地化文案。 */
internal data class ConfigTransferStrings(
    val titleMain: String = "备份与迁移",
    val titleIo: String = "配置导入导出",
    val titleAuto: String = "自动备份",
    val titleHistory: String = "备份历史",
    val titleWebdav: String = "WebDAV 云同步",
    val autoDisabled: String = "未启用自动备份",
    val historyEmpty: String = "暂无备份记录",
    val historyEmptyHint: String = "开启自动备份，或在「自动备份」中点击「立即备份」后，历史记录会显示在这里。",
    val historyLoading: String = "正在读取备份记录…",
    val historyLoadFailed: String = "无法读取备份记录",
    val historySection: String = "本机自动备份",
    val historyRestoreTitle: String = "恢复此备份",
    val historyRestoreBodyTemplate: String = "将把 {time} 的备份合并恢复到本机。恢复会新增或更新备份中的条目，并跳过本机已存在的项。",
    val ioSelectAll: String = "全选",
    val ioDeselectAll: String = "全不选",
    val ioSectionAppConfig: String = "应用配置备份",
    val ioSectionRules: String = "规则与订阅配置",
    val ioSectionAppControl: String = "应用控制与流量管理",
    val ioSectionPersonal: String = "个性化与通用设置",
    val ioSectionImportExport: String = "导入导出",
    val ioExport: String = "导出应用配置 (JSON)",
    val ioExportHintNone: String = "请先勾选要导出的分组",
    val ioExportHintTemplate: String = "将勾选的 {count} 组配置保存为 JSON 文件",
    val ioImport: String = "导入应用配置 (JSON)",
    val ioBusyExporting: String = "正在生成备份文件…",
    val ioBusyPickingImport: String = "等待选择备份文件…",
    val ioImportTitle: String = "导入应用配置",
    val ioImportCancelled: String = "已取消导入",
    val groupProviders: String = "自定义 DNS 服务商",
    val groupBootstrap: String = "自定义 Bootstrap IP",
    val groupCache: String = "DNS 缓存策略",
    val groupOutbound: String = "出站代理配置",
    val groupSubscriptions: String = "网络规则订阅",
    val groupDomainRules: String = "自定义屏蔽域名规则",
    val groupRewriteDomain: String = "自定义复写域名规则",
    val groupRewriteCname: String = "自定义复写 CNAME 规则",
    val groupAddressRules: String = "自定义屏蔽地址规则",
    val groupExcluded: String = "排除应用名单",
    val groupBlocked: String = "禁止联网名单",
    val groupAllowlist: String = "应用独立规则与放行",
    val groupHttpInspection: String = "HTTPS 抓包检测配置",
    val groupAppearance: String = "外观与界面个性化",
    val groupSystem: String = "系统与通用设置",
    val autoSettingsSection: String = "备份设置",
    val autoSwitch: String = "启用自动备份",
    val autoInterval: String = "备份间隔",
    val autoIntervalDialogTitle: String = "自动备份间隔（小时）",
    val autoHoursUnit: String = "小时",
    val autoIntervalInvalid: String = "请输入 1–720 之间的小时数",
    val autoRetention: String = "保留时间",
    val autoRetentionDialogTitle: String = "备份保留天数",
    val autoDaysUnit: String = "天",
    val autoRetentionInvalid: String = "请输入 1–365 之间的天数",
    val autoStatus: String = "自动备份状态",
    val autoNever: String = "还没有自动备份",
    val autoNow: String = "立即备份",
    val autoBusy: String = "正在生成自动备份…",
    val autoRestoreLast: String = "立即恢复上次备份",
    val autoRestoreNoBackup: String = "还没有可恢复的自动备份",
    val autoRestoreConfirmTitle: String = "恢复上次备份",
    val autoRestoreConfirmBodyTemplate: String = "将把 {time} 的自动备份合并恢复到本机。恢复会新增或更新备份中的条目，并跳过本机已存在的项。",
    val restore: String = "恢复",
    val autoRestoreBusy: String = "正在恢复上次备份…",
    val restoreResultTitle: String = "恢复结果",
    val restoreDoneChip: String = "恢复完成",
    val restoreFailedChip: String = "恢复失败",
    val webdavClearConfig: String = "清空配置",
    val webdavServer: String = "服务器",
    val webdavUsername: String = "用户名",
    val webdavPassword: String = "密码",
    val webdavPath: String = "远端路径",
    val webdavTest: String = "测试连接",
    val webdavUpload: String = "上传备份",
    val webdavDownload: String = "下载恢复",
    val webdavHintIdle: String = "配置服务器信息后可测试连接",
    val webdavHintConnecting: String = "正在握手，请稍候",
    val webdavHintConnected: String = "可上传备份或从云端恢复配置",
    val webdavHintFailed: String = "检查地址、账号与证书后重试",
    val davStatusIdle: String = "未连接",
    val davStatusConnecting: String = "连接中",
    val davStatusConnected: String = "连接成功",
    val davStatusFailed: String = "连接失败",
    val showPassword: String = "显示密码",
    val hidePassword: String = "隐藏密码",
    val cancel: String = "取消",
    val confirm: String = "确定",
    val done: String = "完成",
    val submit: String = "提交",
    val gotIt: String = "知道了",
    val noticeInfo: String = "提示",
    val noticeSuccess: String = "成功",
    val noticeWarning: String = "警告",
    val noticeError: String = "错误",
    val genericRetry: String = "操作失败，请稍后重试",
)

internal data class ConfigTransferUiState(
    val chrome: ComposePageChrome,
    val strings: ConfigTransferStrings,
    val state: ConfigTransferState,
    val initialScreen: String,
) {
    val colors get() = chrome.colors
    val textScale get() = chrome.textScale
    val topInset get() = chrome.topInset
    val listTopPadding get() = chrome.listTopPadding
    val bottomInset get() = chrome.bottomInset
    val fontFamily get() = chrome.fontFamily
    val fontPath get() = chrome.fontPath
    val locale get() = chrome.locale

    fun applyState(map: Map<*, *>): ConfigTransferUiState =
        copy(state = ConfigTransferState.fromMap(map))

    companion object {
        fun default(): ConfigTransferUiState = ConfigTransferUiState(
            chrome = ComposePageChrome.fromPayload(null),
            strings = ConfigTransferStrings(),
            state = ConfigTransferState(),
            initialScreen = "main",
        )

        fun fromPayload(payload: Map<*, *>?): ConfigTransferUiState {
            val fallback = default()
            if (payload == null) return fallback
            val base = fallback.strings
            val strings = ConfigTransferStrings(
                titleMain = payload.string("titleMain", base.titleMain),
                titleIo = payload.string("titleIo", base.titleIo),
                titleAuto = payload.string("titleAuto", base.titleAuto),
                titleHistory = payload.string("titleHistory", base.titleHistory),
                titleWebdav = payload.string("titleWebdav", base.titleWebdav),
                autoDisabled = payload.string("autoDisabled", base.autoDisabled),
                historyEmpty = payload.string("historyEmpty", base.historyEmpty),
                historyEmptyHint = payload.string("historyEmptyHint", base.historyEmptyHint),
                historyLoading = payload.string("historyLoading", base.historyLoading),
                historyLoadFailed = payload.string("historyLoadFailed", base.historyLoadFailed),
                historySection = payload.string("historySection", base.historySection),
                historyRestoreTitle = payload.string("historyRestoreTitle", base.historyRestoreTitle),
                historyRestoreBodyTemplate = payload.string(
                    "historyRestoreBodyTemplate",
                    base.historyRestoreBodyTemplate,
                ),
                ioSelectAll = payload.string("ioSelectAll", base.ioSelectAll),
                ioDeselectAll = payload.string("ioDeselectAll", base.ioDeselectAll),
                ioSectionAppConfig = payload.string("ioSectionAppConfig", base.ioSectionAppConfig),
                ioSectionRules = payload.string("ioSectionRules", base.ioSectionRules),
                ioSectionAppControl = payload.string("ioSectionAppControl", base.ioSectionAppControl),
                ioSectionPersonal = payload.string("ioSectionPersonal", base.ioSectionPersonal),
                ioSectionImportExport = payload.string(
                    "ioSectionImportExport",
                    base.ioSectionImportExport,
                ),
                ioExport = payload.string("ioExport", base.ioExport),
                ioExportHintNone = payload.string("ioExportHintNone", base.ioExportHintNone),
                ioExportHintTemplate = payload.string("ioExportHintTemplate", base.ioExportHintTemplate),
                ioImport = payload.string("ioImport", base.ioImport),
                ioBusyExporting = payload.string("ioBusyExporting", base.ioBusyExporting),
                ioBusyPickingImport = payload.string("ioBusyPickingImport", base.ioBusyPickingImport),
                ioImportTitle = payload.string("ioImportTitle", base.ioImportTitle),
                ioImportCancelled = payload.string("ioImportCancelled", base.ioImportCancelled),
                groupProviders = payload.string("groupProviders", base.groupProviders),
                groupBootstrap = payload.string("groupBootstrap", base.groupBootstrap),
                groupCache = payload.string("groupCache", base.groupCache),
                groupOutbound = payload.string("groupOutbound", base.groupOutbound),
                groupSubscriptions = payload.string("groupSubscriptions", base.groupSubscriptions),
                groupDomainRules = payload.string("groupDomainRules", base.groupDomainRules),
                groupRewriteDomain = payload.string("groupRewriteDomain", base.groupRewriteDomain),
                groupRewriteCname = payload.string("groupRewriteCname", base.groupRewriteCname),
                groupAddressRules = payload.string("groupAddressRules", base.groupAddressRules),
                groupExcluded = payload.string("groupExcluded", base.groupExcluded),
                groupBlocked = payload.string("groupBlocked", base.groupBlocked),
                groupAllowlist = payload.string("groupAllowlist", base.groupAllowlist),
                groupHttpInspection = payload.string("groupHttpInspection", base.groupHttpInspection),
                groupAppearance = payload.string("groupAppearance", base.groupAppearance),
                groupSystem = payload.string("groupSystem", base.groupSystem),
                autoSettingsSection = payload.string("autoSettingsSection", base.autoSettingsSection),
                autoSwitch = payload.string("autoSwitch", base.autoSwitch),
                autoInterval = payload.string("autoInterval", base.autoInterval),
                autoIntervalDialogTitle = payload.string(
                    "autoIntervalDialogTitle",
                    base.autoIntervalDialogTitle,
                ),
                autoHoursUnit = payload.string("autoHoursUnit", base.autoHoursUnit),
                autoIntervalInvalid = payload.string("autoIntervalInvalid", base.autoIntervalInvalid),
                autoRetention = payload.string("autoRetention", base.autoRetention),
                autoRetentionDialogTitle = payload.string(
                    "autoRetentionDialogTitle",
                    base.autoRetentionDialogTitle,
                ),
                autoDaysUnit = payload.string("autoDaysUnit", base.autoDaysUnit),
                autoRetentionInvalid = payload.string("autoRetentionInvalid", base.autoRetentionInvalid),
                autoStatus = payload.string("autoStatus", base.autoStatus),
                autoNever = payload.string("autoNever", base.autoNever),
                autoNow = payload.string("autoNow", base.autoNow),
                autoBusy = payload.string("autoBusy", base.autoBusy),
                autoRestoreLast = payload.string("autoRestoreLast", base.autoRestoreLast),
                autoRestoreNoBackup = payload.string("autoRestoreNoBackup", base.autoRestoreNoBackup),
                autoRestoreConfirmTitle = payload.string(
                    "autoRestoreConfirmTitle",
                    base.autoRestoreConfirmTitle,
                ),
                autoRestoreConfirmBodyTemplate = payload.string(
                    "autoRestoreConfirmBodyTemplate",
                    base.autoRestoreConfirmBodyTemplate,
                ),
                restore = payload.string("restore", base.restore),
                autoRestoreBusy = payload.string("autoRestoreBusy", base.autoRestoreBusy),
                restoreResultTitle = payload.string("restoreResultTitle", base.restoreResultTitle),
                restoreDoneChip = payload.string("restoreDoneChip", base.restoreDoneChip),
                restoreFailedChip = payload.string("restoreFailedChip", base.restoreFailedChip),
                webdavClearConfig = payload.string("webdavClearConfig", base.webdavClearConfig),
                webdavServer = payload.string("webdavServer", base.webdavServer),
                webdavUsername = payload.string("webdavUsername", base.webdavUsername),
                webdavPassword = payload.string("webdavPassword", base.webdavPassword),
                webdavPath = payload.string("webdavPath", base.webdavPath),
                webdavTest = payload.string("webdavTest", base.webdavTest),
                webdavUpload = payload.string("webdavUpload", base.webdavUpload),
                webdavDownload = payload.string("webdavDownload", base.webdavDownload),
                webdavHintIdle = payload.string("webdavHintIdle", base.webdavHintIdle),
                webdavHintConnecting = payload.string(
                    "webdavHintConnecting",
                    base.webdavHintConnecting,
                ),
                webdavHintConnected = payload.string("webdavHintConnected", base.webdavHintConnected),
                webdavHintFailed = payload.string("webdavHintFailed", base.webdavHintFailed),
                davStatusIdle = payload.string("davStatusIdle", base.davStatusIdle),
                davStatusConnecting = payload.string("davStatusConnecting", base.davStatusConnecting),
                davStatusConnected = payload.string("davStatusConnected", base.davStatusConnected),
                davStatusFailed = payload.string("davStatusFailed", base.davStatusFailed),
                showPassword = payload.string("showPassword", base.showPassword),
                hidePassword = payload.string("hidePassword", base.hidePassword),
                cancel = payload.string("cancel", base.cancel),
                confirm = payload.string("confirm", base.confirm),
                done = payload.string("done", base.done),
                submit = payload.string("submit", base.submit),
                gotIt = payload.string("gotIt", base.gotIt),
                noticeInfo = payload.string("noticeInfo", base.noticeInfo),
                noticeSuccess = payload.string("noticeSuccess", base.noticeSuccess),
                noticeWarning = payload.string("noticeWarning", base.noticeWarning),
                noticeError = payload.string("noticeError", base.noticeError),
                genericRetry = payload.string("genericRetry", base.genericRetry),
            )
            return fallback.copy(
                chrome = ComposePageChrome.fromPayload(payload),
                strings = strings,
                state = ConfigTransferState.fromMap(payload),
                initialScreen = payload.string("initialScreen", fallback.initialScreen),
            )
        }
    }
}
