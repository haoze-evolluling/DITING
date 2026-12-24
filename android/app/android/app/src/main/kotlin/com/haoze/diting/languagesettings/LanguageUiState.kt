package com.haoze.diting.languagesettings

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.composeJsonPayload

internal data class LanguageStrings(
    val title: String,
    val section: String,
    val rowTitle: String,
    val optionSystem: String,
    val optionChinese: String,
    val optionEnglish: String,
)

internal data class LanguageUiState(
    val chrome: ComposePageChrome,
    val zh: LanguageStrings,
    val en: LanguageStrings,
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

    fun stringsFor(language: String): LanguageStrings = if (language == "en") en else zh

    companion object {
        val DEFAULT_ZH = LanguageStrings(
            title = "语言设置",
            section = "界面语言",
            rowTitle = "语言设置",
            optionSystem = "跟随系统",
            optionChinese = "中文",
            optionEnglish = "English",
        )

        val DEFAULT_EN = LanguageStrings(
            title = "Language",
            section = "Interface language",
            rowTitle = "Language",
            optionSystem = "Follow system",
            optionChinese = "中文",
            optionEnglish = "English",
        )

        fun default(): LanguageUiState = LanguageUiState(
            chrome = ComposePageChrome.fromPayload(null),
            zh = DEFAULT_ZH,
            en = DEFAULT_EN,
        )

        fun fromPayload(payload: Map<*, *>?): LanguageUiState {
            val fallback = default()
            if (payload == null) return fallback
            return LanguageUiState(
                chrome = ComposePageChrome.fromPayload(payload),
                zh = parseStrings(payload[KEY_STRINGS_ZH] as? String) ?: fallback.zh,
                en = parseStrings(payload[KEY_STRINGS_EN] as? String) ?: fallback.en,
            )
        }

        const val KEY_STRINGS_ZH = "stringsZh"
        const val KEY_STRINGS_EN = "stringsEn"
    }
}

internal fun parseStrings(raw: String?): LanguageStrings? {
    val map = composeJsonPayload(raw) ?: return null
    fun value(key: String, fallback: String): String =
        (map[key] as? String)?.takeIf { it.isNotEmpty() } ?: fallback
    return LanguageStrings(
        title = value("title", LanguageUiState.DEFAULT_ZH.title),
        section = value("section", LanguageUiState.DEFAULT_ZH.section),
        rowTitle = value("rowTitle", LanguageUiState.DEFAULT_ZH.rowTitle),
        optionSystem = value("optionSystem", LanguageUiState.DEFAULT_ZH.optionSystem),
        optionChinese = value("optionChinese", LanguageUiState.DEFAULT_ZH.optionChinese),
        optionEnglish = value("optionEnglish", LanguageUiState.DEFAULT_ZH.optionEnglish),
    )
}
