package com.haoze.diting.developersettings

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string
import org.json.JSONArray

internal data class DeveloperActionItem(
    val key: String,
    val glyphName: String,
    val destructive: Boolean,
    val title: String,
    val subtitle: String,
)

internal data class DeveloperUiState(
    val chrome: ComposePageChrome,
    val strings: Strings,
    val actions: List<DeveloperActionItem>,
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
        val title: String = "开发者选项",
        val warningTitle: String = "开发者模式",
        val unlocked: String = "实验动作已解锁",
        val locked: String = "关闭时下面的动作不可用",
        val warning: String = "",
        val storageTitle: String = "存储状态",
        val storageFilesTemplate: String = "{count} 个数据库共 {kb} KB",
        val experimental: String = "实验动作",
        val running: String = "执行中…",
        val footerWarning: String = "",
        val cancel: String = "取消",
        val run: String = "执行",
        val confirmBodyTemplate: String = "{action}\n\n该操作会真正改写本机数据，无法撤销。",
        val restartNeeded: String = "需要重启",
        val later: String = "稍后",
        val quitNow: String = "立即退出",
        val clearAllDone: String = "",
        val noticeInfo: String = "提示",
        val noticeSuccess: String = "成功",
        val noticeWarning: String = "警告",
        val noticeError: String = "错误",
        val gotIt: String = "知道了",
    )

    companion object {
        fun default(): DeveloperUiState = DeveloperUiState(
            chrome = ComposePageChrome.fromPayload(null),
            strings = Strings(),
            actions = emptyList(),
        )

        fun fromPayload(payload: Map<*, *>?): DeveloperUiState {
            val fallback = default()
            if (payload == null) return fallback
            val base = fallback.strings
            return DeveloperUiState(
                chrome = ComposePageChrome.fromPayload(payload),
                strings = Strings(
                    title = payload.string(KEY_TITLE, base.title),
                    warningTitle = payload.string(KEY_WARNING_TITLE, base.warningTitle),
                    unlocked = payload.string(KEY_UNLOCKED, base.unlocked),
                    locked = payload.string(KEY_LOCKED, base.locked),
                    warning = payload.string(KEY_WARNING, base.warning),
                    storageTitle = payload.string(KEY_STORAGE_TITLE, base.storageTitle),
                    storageFilesTemplate = payload.string(
                        KEY_STORAGE_FILES_TEMPLATE,
                        base.storageFilesTemplate,
                    ),
                    experimental = payload.string(KEY_EXPERIMENTAL, base.experimental),
                    running = payload.string(KEY_RUNNING, base.running),
                    footerWarning = payload.string(KEY_FOOTER_WARNING, base.footerWarning),
                    cancel = payload.string(KEY_CANCEL, base.cancel),
                    run = payload.string(KEY_RUN, base.run),
                    confirmBodyTemplate = payload.string(
                        KEY_CONFIRM_BODY_TEMPLATE,
                        base.confirmBodyTemplate,
                    ),
                    restartNeeded = payload.string(KEY_RESTART_NEEDED, base.restartNeeded),
                    later = payload.string(KEY_LATER, base.later),
                    quitNow = payload.string(KEY_QUIT_NOW, base.quitNow),
                    clearAllDone = payload.string(KEY_CLEAR_ALL_DONE, base.clearAllDone),
                    noticeInfo = payload.string(KEY_NOTICE_INFO, base.noticeInfo),
                    noticeSuccess = payload.string(KEY_NOTICE_SUCCESS, base.noticeSuccess),
                    noticeWarning = payload.string(KEY_NOTICE_WARNING, base.noticeWarning),
                    noticeError = payload.string(KEY_NOTICE_ERROR, base.noticeError),
                    gotIt = payload.string(KEY_GOT_IT, base.gotIt),
                ),
                actions = parseDeveloperActions(payload[KEY_ACTIONS] as? String),
            )
        }

        const val KEY_TITLE = "title"
        const val KEY_WARNING_TITLE = "warningTitle"
        const val KEY_UNLOCKED = "unlocked"
        const val KEY_LOCKED = "locked"
        const val KEY_WARNING = "warning"
        const val KEY_STORAGE_TITLE = "storageTitle"
        const val KEY_STORAGE_FILES_TEMPLATE = "storageFilesTemplate"
        const val KEY_EXPERIMENTAL = "experimental"
        const val KEY_RUNNING = "running"
        const val KEY_FOOTER_WARNING = "footerWarning"
        const val KEY_CANCEL = "cancel"
        const val KEY_RUN = "run"
        const val KEY_CONFIRM_BODY_TEMPLATE = "confirmBodyTemplate"
        const val KEY_RESTART_NEEDED = "restartNeeded"
        const val KEY_LATER = "later"
        const val KEY_QUIT_NOW = "quitNow"
        const val KEY_CLEAR_ALL_DONE = "clearAllDone"
        const val KEY_NOTICE_INFO = "noticeInfo"
        const val KEY_NOTICE_SUCCESS = "noticeSuccess"
        const val KEY_NOTICE_WARNING = "noticeWarning"
        const val KEY_NOTICE_ERROR = "noticeError"
        const val KEY_GOT_IT = "gotIt"
        const val KEY_ACTIONS = "actions"
    }
}

internal fun parseDeveloperActions(raw: String?): List<DeveloperActionItem> {
    if (raw.isNullOrEmpty()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val key = item.optString("key")
                if (key.isEmpty()) continue
                add(
                    DeveloperActionItem(
                        key = key,
                        glyphName = item.optString("glyph"),
                        destructive = item.optBoolean("destructive", false),
                        title = item.optString("title"),
                        subtitle = item.optString("subtitle"),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())
}
