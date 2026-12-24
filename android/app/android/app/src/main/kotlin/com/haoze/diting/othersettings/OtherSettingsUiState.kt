package com.haoze.diting.othersettings

import androidx.compose.ui.graphics.Color

/**
 * 「其他设置」页的界面状态，由 Flutter 侧通过 PlatformView 创建参数与 MethodChannel 下发。
 *
 * Flutter 仍是主题（动态配色 / 深色 / 纯黑 / 字体 / 字号缩放）与本地化文案的唯一数据源，
 * 这里只保存解析后的快照，从而保证 Compose 渲染与原页面逐像素一致。
 */
internal data class OtherSettingsUiState(
    val strings: Strings,
    val pageColor: Color,
    val cardColor: Color,
    val insetColor: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val textScale: Float,
    /** 状态栏高度（dp）。 */
    val topInset: Float,
    /** 列表顶部内边距（dp），对应 Flutter 侧 `context.appBarInset`。 */
    val listTopPadding: Float,
    /** 列表底部内边距（dp），对应 Flutter 侧 `DockInsetScope`。 */
    val bottomInset: Float,
    val showBack: Boolean,
    val fontFamily: String?,
    val fontPath: String?,
) {
    data class Strings(
        val title: String,
        val devOptions: String,
        val runSection: String,
        val workMode: String,
        val guide: String,
        val systemSection: String,
        val language: String,
    )

    companion object {
        fun default(): OtherSettingsUiState = OtherSettingsUiState(
            strings = Strings(
                title = "其他设置",
                devOptions = "开发者选项",
                runSection = "运行设置",
                workMode = "运行模式",
                guide = "使用向导",
                systemSection = "应用与系统",
                language = "语言设置",
            ),
            pageColor = Color(0xFFF7F9FC),
            cardColor = Color(0xFFFFFFFF),
            insetColor = Color(0xFFE6E9EE),
            onSurface = Color(0xFF1A1C1E),
            onSurfaceVariant = Color(0xFF43474E),
            textScale = 1f,
            topInset = 0f,
            listTopPadding = OtherSettingsTokens.PAGE_TOOLBAR_HEIGHT,
            bottomInset = 16f,
            showBack = false,
            fontFamily = null,
            fontPath = null,
        )

        fun fromPayload(payload: Map<*, *>?): OtherSettingsUiState {
            val fallback = default()
            if (payload == null) {
                return fallback
            }
            fun string(key: String, default: String): String =
                (payload[key] as? String)?.takeIf { it.isNotEmpty() } ?: default

            fun color(key: String, default: Color): Color =
                (payload[key] as? Number)?.toLong()?.let { Color((it and 0xFFFFFFFFL).toInt()) } ?: default

            fun float(key: String, default: Float): Float =
                (payload[key] as? Number)?.toFloat() ?: default

            fun bool(key: String, default: Boolean): Boolean =
                payload[key] as? Boolean ?: default

            val base = fallback.strings
            return OtherSettingsUiState(
                strings = Strings(
                    title = string(KEY_TITLE, base.title),
                    devOptions = string(KEY_DEV_OPTIONS, base.devOptions),
                    runSection = string(KEY_RUN_SECTION, base.runSection),
                    workMode = string(KEY_WORK_MODE, base.workMode),
                    guide = string(KEY_GUIDE, base.guide),
                    systemSection = string(KEY_SYSTEM_SECTION, base.systemSection),
                    language = string(KEY_LANGUAGE, base.language),
                ),
                pageColor = color(KEY_PAGE_COLOR, fallback.pageColor),
                cardColor = color(KEY_CARD_COLOR, fallback.cardColor),
                insetColor = color(KEY_INSET_COLOR, fallback.insetColor),
                onSurface = color(KEY_ON_SURFACE, fallback.onSurface),
                onSurfaceVariant = color(KEY_ON_SURFACE_VARIANT, fallback.onSurfaceVariant),
                textScale = float(KEY_TEXT_SCALE, fallback.textScale),
                topInset = float(KEY_TOP_INSET, fallback.topInset),
                listTopPadding = float(KEY_LIST_TOP_PADDING, fallback.listTopPadding),
                bottomInset = float(KEY_BOTTOM_INSET, fallback.bottomInset),
                showBack = bool(KEY_SHOW_BACK, fallback.showBack),
                fontFamily = payload[KEY_FONT_FAMILY] as? String,
                fontPath = payload[KEY_FONT_PATH] as? String,
            )
        }

        const val KEY_TITLE = "title"
        const val KEY_DEV_OPTIONS = "devOptions"
        const val KEY_RUN_SECTION = "runSection"
        const val KEY_WORK_MODE = "workMode"
        const val KEY_GUIDE = "guide"
        const val KEY_SYSTEM_SECTION = "systemSection"
        const val KEY_LANGUAGE = "language"
        const val KEY_PAGE_COLOR = "pageColor"
        const val KEY_CARD_COLOR = "cardColor"
        const val KEY_INSET_COLOR = "insetColor"
        const val KEY_ON_SURFACE = "onSurface"
        const val KEY_ON_SURFACE_VARIANT = "onSurfaceVariant"
        const val KEY_TEXT_SCALE = "textScale"
        const val KEY_TOP_INSET = "topInset"
        const val KEY_LIST_TOP_PADDING = "listTopPadding"
        const val KEY_BOTTOM_INSET = "bottomInset"
        const val KEY_SHOW_BACK = "showBack"
        const val KEY_FONT_FAMILY = "fontFamily"
        const val KEY_FONT_PATH = "fontPath"
    }
}

/** Compose 页面回传给 Flutter 的动作。 */
internal object OtherSettingsActions {
    const val MODE_SELECT = "modeSelect"
    const val MODE_ONBOARDING = "modeOnboarding"
    const val LANGUAGE = "language"
    const val DEVELOPER = "developer"
    const val BACK = "back"
}
