package com.haoze.diting.datacleanup

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string

internal data class CleanupActionSpec(
    val name: String,
    val title: String,
    val confirm: String,
    val exitsApp: Boolean,
)

internal data class CleanupCategorySpec(
    val id: String,
    val title: String,
    val actions: List<CleanupActionSpec>,
)

internal data class DataCleanupUiState(
    val chrome: ComposePageChrome,
    val screen: String,
    val categoryId: String,
    val categories: List<CleanupCategorySpec>,
    val danger: CleanupActionSpec?,
    val strings: Strings,
) {
    val colors get() = chrome.colors
    val textScale get() = chrome.textScale
    val topInset get() = chrome.topInset
    val listTopPadding get() = chrome.listTopPadding
    val bottomInset get() = chrome.bottomInset
    val fontFamily get() = chrome.fontFamily
    val fontPath get() = chrome.fontPath
    val locale get() = chrome.locale

    data class Strings(
        val title: String = "数据清理",
        val categorySection: String = "清理分类",
        val itemsSection: String = "清理项",
        val dangerSection: String = "危险操作",
        val running: String = "正在执行：{title}",
        val itemCount: String = "共 {count} 项",
        val restartTitle: String = "需要重启应用",
        val restartBody: String = "清理已完成。新手引导与使用协议已重置，应用需要重新启动才会生效。",
        val quitNow: String = "立即退出",
        val commonConfirm: String = "确定",
        val cancel: String = "取消",
        val infoTitle: String = "提示",
        val successTitle: String = "成功",
        val warningTitle: String = "警告",
        val errorTitle: String = "错误",
        val gotIt: String = "知道了",
    )

    fun category(id: String?): CleanupCategorySpec =
        categories.firstOrNull { it.id == id } ?: categories.firstOrNull()
            ?: CleanupCategorySpec("runtime", strings.categorySection, emptyList())

    fun runningText(action: CleanupActionSpec): String =
        strings.running.replace("{title}", action.title)

    fun itemCountText(count: Int): String =
        strings.itemCount.replace("{count}", count.toString())

    companion object {
        fun fromPayload(payload: Map<*, *>?): DataCleanupUiState {
            val p = payload ?: emptyMap<String, Any?>()
            val raw = p["strings"] as? Map<*, *> ?: emptyMap<String, Any?>()
            val defaults = Strings()
            val s = Strings(
                title = raw.string("title", defaults.title),
                categorySection = raw.string("categorySection", defaults.categorySection),
                itemsSection = raw.string("itemsSection", defaults.itemsSection),
                dangerSection = raw.string("dangerSection", defaults.dangerSection),
                running = raw.string("running", defaults.running),
                itemCount = raw.string("itemCount", defaults.itemCount),
                restartTitle = raw.string("restartTitle", defaults.restartTitle),
                restartBody = raw.string("restartBody", defaults.restartBody),
                quitNow = raw.string("quitNow", defaults.quitNow),
                commonConfirm = raw.string("commonConfirm", defaults.commonConfirm),
                cancel = raw.string("cancel", defaults.cancel),
                infoTitle = raw.string("infoTitle", defaults.infoTitle),
                successTitle = raw.string("successTitle", defaults.successTitle),
                warningTitle = raw.string("warningTitle", defaults.warningTitle),
                errorTitle = raw.string("errorTitle", defaults.errorTitle),
                gotIt = raw.string("gotIt", defaults.gotIt),
            )
            fun action(rawAction: Any?): CleanupActionSpec? {
                val map = rawAction as? Map<*, *> ?: return null
                val name = map.string("name", "")
                if (name.isEmpty()) return null
                return CleanupActionSpec(
                    name = name,
                    title = map.string("title", name),
                    confirm = map.string("confirm", ""),
                    exitsApp = map["exitsApp"] as? Boolean ?: false,
                )
            }
            val categories = (p["categories"] as? List<*>).orEmpty().mapNotNull { rawCategory ->
                val map = rawCategory as? Map<*, *> ?: return@mapNotNull null
                val id = map.string("id", "")
                if (id.isEmpty()) return@mapNotNull null
                CleanupCategorySpec(
                    id = id,
                    title = map.string("title", id),
                    actions = (map["actions"] as? List<*>).orEmpty().mapNotNull(::action),
                )
            }
            return DataCleanupUiState(
                chrome = ComposePageChrome.fromPayload(p),
                screen = p.string("screen", "main"),
                categoryId = p.string("categoryId", "runtime"),
                categories = categories,
                danger = action(p["danger"]),
                strings = s,
            )
        }
    }
}
