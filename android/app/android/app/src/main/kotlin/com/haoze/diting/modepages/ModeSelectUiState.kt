package com.haoze.diting.modepages

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string
import org.json.JSONArray

internal data class ModeFeatureItem(
    val glyphName: String,
    val title: String,
    val detail: String,
)

internal data class ModeOption(
    val key: String,
    val title: String,
    val badge: String,
    val summary: String,
    val glyphName: String,
    val features: List<ModeFeatureItem>,
)

internal data class ModeSelectUiState(
    val chrome: ComposePageChrome,
    val strings: Strings,
    val modes: List<ModeOption>,
    val onboardingPayload: String?,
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
        val title: String = "选择工作模式",
        val continueLabel: String = "继续",
    )

    companion object {
        fun default(): ModeSelectUiState = ModeSelectUiState(
            chrome = ComposePageChrome.fromPayload(null),
            strings = Strings(),
            modes = emptyList(),
            onboardingPayload = null,
        )

        fun fromPayload(payload: Map<*, *>?): ModeSelectUiState {
            val fallback = default()
            if (payload == null) return fallback
            val base = fallback.strings
            return ModeSelectUiState(
                chrome = ComposePageChrome.fromPayload(payload),
                strings = Strings(
                    title = payload.string(KEY_TITLE, base.title),
                    continueLabel = payload.string(KEY_CONTINUE, base.continueLabel),
                ),
                modes = parseModeOptions(payload[KEY_MODES] as? String),
                onboardingPayload = payload[KEY_ONBOARDING_PAYLOAD] as? String,
            )
        }

        const val KEY_TITLE = "title"
        const val KEY_CONTINUE = "continueLabel"
        const val KEY_MODES = "modes"
        const val KEY_ONBOARDING_PAYLOAD = "onboardingPayload"
    }
}

internal fun parseModeOptions(raw: String?): List<ModeOption> {
    if (raw.isNullOrEmpty()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val key = item.optString("key")
                if (key.isEmpty()) continue
                val featuresArray = item.optJSONArray("features") ?: JSONArray()
                val features = buildList {
                    for (featureIndex in 0 until featuresArray.length()) {
                        val feature = featuresArray.optJSONObject(featureIndex) ?: continue
                        add(
                            ModeFeatureItem(
                                glyphName = feature.optString("glyph"),
                                title = feature.optString("title"),
                                detail = feature.optString("detail"),
                            ),
                        )
                    }
                }
                add(
                    ModeOption(
                        key = key,
                        title = item.optString("title"),
                        badge = item.optString("badge"),
                        summary = item.optString("summary"),
                        glyphName = item.optString("glyph"),
                        features = features,
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())
}
