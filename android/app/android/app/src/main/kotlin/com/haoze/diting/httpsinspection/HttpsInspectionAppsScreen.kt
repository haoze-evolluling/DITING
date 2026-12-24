package com.haoze.diting.httpsinspection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.AppFilter
import com.haoze.diting.composeshared.AppSort
import com.haoze.diting.composeshared.ComposeAppListCardRow
import com.haoze.diting.composeshared.ComposeAppListMenuButton
import com.haoze.diting.composeshared.ComposeBarIconAction
import com.haoze.diting.composeshared.ComposeCheckbox
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeDebouncedSearchField
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeEmptyState
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeGroupedIconButtons
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.InstalledAppInfo
import com.haoze.diting.composeshared.visibleInstalledApps

internal data class HttpsAppsActions(
    val onBack: () -> Unit,
    val onFilterChange: (AppFilter) -> Unit,
    val onSortChange: (AppSort) -> Unit,
    val onSelectionChange: (Set<String>) -> Unit,
)

@Composable
internal fun HttpsInspectionAppsScreen(
    state: HttpsInspectionUiState,
    selected: Set<String>,
    apps: List<InstalledAppInfo>?,
    filter: AppFilter,
    sort: AppSort,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: HttpsAppsActions,
) {
    val strings = state.strings
    val textScale = state.textScale
    var query by remember { mutableStateOf("") }
    val loadedApps = apps ?: emptyList()
    val visible = visibleInstalledApps(
        apps = loadedApps,
        query = query,
        filter = filter,
        sort = sort,
        selected = selected,
    )
    val visiblePackages = remember(visible) { visible.map { it.packageName }.toSet() }
    Box(Modifier.fillMaxSize().background(colors.page)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = state.listTopPadding.dp),
        ) {
            item(key = "search") {
                ComposeDebouncedSearchField(
                    hint = strings.search,
                    clearTooltip = strings.clearSearch,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onChanged = { query = it },
                )
            }
            if (apps == null) {
                item(key = "loading") {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ComposeCircleLoading(color = colors.primary)
                    }
                }
            } else if (visible.isEmpty()) {
                item(key = "empty") {
                    ComposeEmptyState(
                        label = if (loadedApps.isEmpty()) strings.noAppsAvailable else strings.noMatch,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        illustration = if (loadedApps.isEmpty()) {
                            ComposeEmptyIllustration.APPS
                        } else {
                            ComposeEmptyIllustration.SEARCH
                        },
                    )
                }
            } else {
                item(key = "header") {
                    ComposeSectionHeader(
                        title = strings.appsCount(selected.size, visible.size),
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                }
                itemsIndexed(visible, key = { _, app -> app.packageName }) { index, app ->
                    Box(Modifier.padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
                        fun toggle() {
                            val next = selected.toMutableSet()
                            if (!next.remove(app.packageName)) next.add(app.packageName)
                            actions.onSelectionChange(next)
                        }
                        ComposeAppListCardRow(
                            app = app,
                            colors = colors,
                            styles = styles,
                            textScale = textScale,
                            isFirst = index == 0,
                            isLast = index == visible.lastIndex,
                            separatorVisible = index != visible.lastIndex,
                            trailing = {
                                ComposeCheckbox(
                                    checked = app.packageName in selected,
                                    colors = colors,
                                    onChanged = { toggle() },
                                )
                            },
                            onClick = { toggle() },
                        )
                    }
                }
            }
            item(key = "bottom") {
                Spacer(Modifier.height(24.dp))
                Spacer(Modifier.height(state.bottomInset.dp))
            }
        }
        ComposeTopBar(
            title = strings.appsTitle,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = state.showBack,
            onBack = actions.onBack,
            actions = {
                ComposeGroupedIconButtons(
                    actions = listOf(
                        ComposeBarIconAction(
                            glyph = ComposeGlyphs.SELECT_ALL,
                            tooltip = strings.selectVisible,
                            enabled = visible.isNotEmpty(),
                            onClick = { actions.onSelectionChange(selected + visiblePackages) },
                        ),
                        ComposeBarIconAction(
                            glyph = ComposeGlyphs.DESELECT,
                            tooltip = strings.deselectVisible,
                            enabled = visible.isNotEmpty(),
                            onClick = { actions.onSelectionChange(selected - visiblePackages) },
                        ),
                    ),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeAppListMenuButton(
                    labels = strings.appListLabels,
                    filter = filter,
                    sort = sort,
                    colors = colors,
                    styles = styles,
                    textScale = textScale,
                    onFilterChanged = actions.onFilterChange,
                    onSortChanged = actions.onSortChange,
                    onSelectAll = { actions.onSelectionChange(selected + visiblePackages) },
                    onClear = { actions.onSelectionChange(emptySet()) },
                    onInvert = {
                        actions.onSelectionChange(
                            (selected - visiblePackages) + (visiblePackages - selected),
                        )
                    },
                )
            },
        )
    }
}
