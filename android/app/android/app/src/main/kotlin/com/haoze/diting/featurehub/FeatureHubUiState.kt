package com.haoze.diting.featurehub

import com.haoze.diting.composeshared.ComposeDockDestination
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.bool
import com.haoze.diting.composeshared.string

internal data class FeatureHubCard(
    val title: String,
    val description: String,
    val glyph: Int,
    val route: String,
    val longPressRoute: String?,
    val hint: String?,
)

internal data class FeatureHubCategory(
    val title: String,
    val cards: List<FeatureHubCard>,
)

/** 「功能中心」页的界面快照，键名与 Flutter 侧 `featureHubPayload` 一一对应。 */
internal data class FeatureHubUiState(
    val chrome: ComposePageChrome,
    val title: String,
    val searchTooltip: String,
    val categories: List<FeatureHubCategory>,
    val dock: List<ComposeDockDestination>,
    val selectedIndex: Int,
) {
    val colors get() = chrome.colors
    val textScale get() = chrome.textScale
    val topInset get() = chrome.topInset
    val listTopPadding get() = chrome.listTopPadding
    val showBack get() = chrome.showBack

    companion object {
        fun fromPayload(payload: Map<*, *>?): FeatureHubUiState {
            val map = payload ?: emptyMap<String, Any?>()
            return FeatureHubUiState(
                chrome = ComposePageChrome.fromPayload(map),
                title = map.string(KEY_TITLE, ""),
                searchTooltip = map.string(KEY_SEARCH_TOOLTIP, ""),
                categories = categories(map[KEY_CATEGORIES]),
                dock = dock(map[KEY_DOCK]),
                selectedIndex = selectedIndex(map[KEY_DOCK], map[KEY_SELECTED]),
            )
        }

        private fun categories(raw: Any?): List<FeatureHubCategory> {
            val list = raw as? List<*> ?: return emptyList()
            return list.mapNotNull { entry ->
                val category = entry as? Map<*, *> ?: return@mapNotNull null
                FeatureHubCategory(
                    title = category.string(KEY_CATEGORY_TITLE, ""),
                    cards = cards(category[KEY_CARDS]),
                )
            }
        }

        private fun cards(raw: Any?): List<FeatureHubCard> {
            val list = raw as? List<*> ?: return emptyList()
            return list.mapNotNull { entry ->
                val card = entry as? Map<*, *> ?: return@mapNotNull null
                FeatureHubCard(
                    title = card.string(KEY_CARD_TITLE, ""),
                    description = card.string(KEY_CARD_DESCRIPTION, ""),
                    glyph = (card[KEY_CARD_GLYPH] as? Number)?.toInt() ?: 0,
                    route = card.string(KEY_CARD_ROUTE, ""),
                    longPressRoute = (card[KEY_CARD_LONG_PRESS_ROUTE] as? String)
                        ?.takeIf { it.isNotEmpty() },
                    hint = (card[KEY_CARD_HINT] as? String)?.takeIf { it.isNotEmpty() },
                )
            }
        }

        private fun dock(raw: Any?): List<ComposeDockDestination> {
            val list = raw as? List<*> ?: return emptyList()
            return list.mapNotNull { entry ->
                val item = entry as? Map<*, *> ?: return@mapNotNull null
                ComposeDockDestination(
                    key = item.string(KEY_DOCK_KEY, ""),
                    label = item.string(KEY_DOCK_LABEL, ""),
                    glyph = (item[KEY_DOCK_GLYPH] as? Number)?.toInt() ?: 0,
                    filledGlyph = (item[KEY_DOCK_FILLED_GLYPH] as? Number)?.toInt(),
                )
            }
        }

        private fun selectedIndex(rawDock: Any?, selectedKey: Any?): Int {
            val key = selectedKey as? String ?: return -1
            val list = rawDock as? List<*> ?: return -1
            return list.indexOfFirst { entry ->
                (entry as? Map<*, *>)?.string(KEY_DOCK_KEY, "") == key
            }
        }

        const val KEY_TITLE = "title"
        const val KEY_SEARCH_TOOLTIP = "searchTooltip"
        const val KEY_CATEGORIES = "categories"
        const val KEY_CATEGORY_TITLE = "title"
        const val KEY_CARDS = "cards"
        const val KEY_CARD_TITLE = "title"
        const val KEY_CARD_DESCRIPTION = "description"
        const val KEY_CARD_GLYPH = "glyph"
        const val KEY_CARD_ROUTE = "route"
        const val KEY_CARD_LONG_PRESS_ROUTE = "longPressRoute"
        const val KEY_CARD_HINT = "hint"
        const val KEY_DOCK = "dock"
        const val KEY_DOCK_KEY = "key"
        const val KEY_DOCK_LABEL = "label"
        const val KEY_DOCK_GLYPH = "glyph"
        const val KEY_DOCK_FILLED_GLYPH = "filledGlyph"
        const val KEY_SELECTED = "selectedKey"
    }
}

/** 页面快照里是否携带可用数据（`open` 时 Dart 侧一定带上）。 */
internal fun Map<*, *>.hasFeatureHubPayload(): Boolean =
    bool(FeatureHubUiState.KEY_CATEGORIES, false) || containsKey(FeatureHubUiState.KEY_CATEGORIES)
