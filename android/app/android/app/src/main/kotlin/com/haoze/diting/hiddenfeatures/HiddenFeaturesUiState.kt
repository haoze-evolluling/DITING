package com.haoze.diting.hiddenfeatures

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string
import org.json.JSONArray

internal data class HiddenFeatureItem(
    val key: String,
    val title: String,
    val glyphName: String,
)

internal data class HiddenFeatureSection(
    val title: String,
    val items: List<HiddenFeatureItem>,
)

internal data class HiddenFeaturesUiState(
    val chrome: ComposePageChrome,
    val strings: Strings,
    val sections: List<HiddenFeatureSection>,
    val simpleSeedKeys: Set<String>,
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
        val title: String = "隐藏功能",
        val reset: String = "恢复全部显示",
    )

    companion object {
        fun default(): HiddenFeaturesUiState = HiddenFeaturesUiState(
            chrome = ComposePageChrome.fromPayload(null),
            strings = Strings(),
            sections = emptyList(),
            simpleSeedKeys = DEFAULT_SIMPLE_SEED_KEYS,
        )

        fun fromPayload(payload: Map<*, *>?): HiddenFeaturesUiState {
            val fallback = default()
            if (payload == null) return fallback
            val base = fallback.strings
            val rawSeed = payload[KEY_SIMPLE_SEED_KEYS] as? String
            return HiddenFeaturesUiState(
                chrome = ComposePageChrome.fromPayload(payload),
                strings = Strings(
                    title = payload.string(KEY_TITLE, base.title),
                    reset = payload.string(KEY_RESET, base.reset),
                ),
                sections = parseHiddenFeatureSections(payload[KEY_SECTIONS] as? String),
                simpleSeedKeys = if (rawSeed == null) {
                    fallback.simpleSeedKeys
                } else {
                    parseSimpleSeedKeys(rawSeed)
                },
            )
        }

        const val KEY_TITLE = "title"
        const val KEY_RESET = "reset"
        const val KEY_SECTIONS = "sections"
        const val KEY_SIMPLE_SEED_KEYS = "simpleSeedKeys"

        /** 简洁模式默认隐藏的分类（应用与网络、高级网络、数据与维护）中的全部功能键。 */
        val DEFAULT_SIMPLE_SEED_KEYS = setOf(
            "flow_view",
            "traffic_stats",
            "network_tools",
            "connection_rate_limit",
            "https_inspection",
            "outbound_proxy",
            "data_management",
            "log_retention",
            "logs",
            "troubleshooting",
            "data_cleanup",
            "foreground_behavior",
        )
    }
}

internal fun parseHiddenFeatureSections(raw: String?): List<HiddenFeatureSection> {
    if (raw.isNullOrEmpty()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val section = array.optJSONObject(index) ?: continue
                val title = section.optString("title")
                val itemsArray = section.optJSONArray("items") ?: JSONArray()
                val items = buildList {
                    for (itemIndex in 0 until itemsArray.length()) {
                        val item = itemsArray.optJSONObject(itemIndex) ?: continue
                        val key = item.optString("key")
                        if (key.isEmpty()) continue
                        add(
                            HiddenFeatureItem(
                                key = key,
                                title = item.optString("title"),
                                glyphName = item.optString("glyph"),
                            ),
                        )
                    }
                }
                if (items.isNotEmpty()) {
                    add(HiddenFeatureSection(title = title, items = items))
                }
            }
        }
    }.getOrDefault(emptyList())
}

internal fun parseSimpleSeedKeys(raw: String?): Set<String> {
    if (raw.isNullOrEmpty()) return emptySet()
    return runCatching {
        val array = JSONArray(raw)
        buildSet {
            for (index in 0 until array.length()) {
                val key = array.optString(index)
                if (key.isNotEmpty()) add(key)
            }
        }
    }.getOrDefault(emptySet())
}
