package com.haoze.diting.networkpages

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string

internal data class PrivacySuiteUiState(
    val chrome: ComposePageChrome,
    val strings: Strings,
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
        val title: String = "隐私保护",
        val section: String = "DNS 隐私",
        val blockHttpsSvcb: String = "阻断 HTTPS / SVCB 记录",
        val rebinding: String = "DNS 重绑定保护",
    )

    companion object {
        fun default(): PrivacySuiteUiState = PrivacySuiteUiState(
            chrome = ComposePageChrome.fromPayload(null),
            strings = Strings(),
        )

        fun fromPayload(payload: Map<*, *>?): PrivacySuiteUiState {
            val fallback = default()
            if (payload == null) return fallback
            val base = fallback.strings
            return PrivacySuiteUiState(
                chrome = ComposePageChrome.fromPayload(payload),
                strings = Strings(
                    title = payload.string(KEY_TITLE, base.title),
                    section = payload.string(KEY_SECTION, base.section),
                    blockHttpsSvcb = payload.string(KEY_BLOCK_HTTPS_SVCB, base.blockHttpsSvcb),
                    rebinding = payload.string(KEY_REBINDING, base.rebinding),
                ),
            )
        }

        const val KEY_TITLE = "title"
        const val KEY_SECTION = "section"
        const val KEY_BLOCK_HTTPS_SVCB = "blockHttpsSvcb"
        const val KEY_REBINDING = "rebinding"
    }
}
