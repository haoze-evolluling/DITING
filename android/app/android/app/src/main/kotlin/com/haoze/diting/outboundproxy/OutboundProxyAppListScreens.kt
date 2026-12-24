package com.haoze.diting.outboundproxy

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeAppIcon
import com.haoze.diting.composeshared.ComposeCheckbox
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeDebouncedSearchField
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeEmptyState
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRowContainer
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton

@Composable
internal fun OutboundProxyAppsScreen(
    state: OutboundProxyUiState,
    selectedPackage: String,
    apps: List<InstalledAppInfo>?,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    onBack: () -> Unit,
    onPick: (String) -> Unit,
) {
    val strings = state.strings
    val textScale = state.textScale
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AppFilter.USER) }
    var sort by remember { mutableStateOf(AppSort.LABEL_ASC) }
    val loadedApps = apps ?: emptyList()
    val selected = remember(selectedPackage) {
        if (selectedPackage.isEmpty()) emptySet() else setOf(selectedPackage)
    }
    val visible = visibleInstalledApps(
        apps = loadedApps,
        query = query,
        filter = filter,
        sort = sort,
        selected = selected,
    )

    Box(Modifier.fillMaxSize().background(colors.page)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = state.listTopPadding.dp,
            ),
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
                        Modifier.fillMaxWidth().height(ComposeTokens.EMPTY_STATE_MIN_HEIGHT.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        com.haoze.diting.composeshared.ComposeCircleLoading(color = colors.primary)
                    }
                }
            } else if (visible.isEmpty()) {
                item(key = "empty") {
                    ComposeEmptyState(
                        label = if (loadedApps.isEmpty()) strings.appsEmpty else strings.noMatch,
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
                        title = strings.appsCount.replace("{count}", visible.size.toString()),
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                }
                itemsIndexed(visible, key = { _, app -> app.packageName }) { index, app ->
                    Box(Modifier.padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
                        AppListCardRow(
                            app = app,
                            colors = colors,
                            styles = styles,
                            textScale = textScale,
                            isFirst = index == 0,
                            isLast = index == visible.lastIndex,
                            separatorVisible = index != visible.lastIndex,
                            trailing = if (app.packageName == selectedPackage) {
                                {
                                    TablerIcon(
                                        glyph = ComposeGlyphs.CHECK,
                                        size = 24f,
                                        color = colors.primary,
                                        styles = styles,
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = { onPick(app.packageName) },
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
            showBack = true,
            onBack = onBack,
            actions = {
                AppListMenuButton(
                    strings = strings,
                    colors = colors,
                    styles = styles,
                    textScale = textScale,
                    filter = filter,
                    sort = sort,
                    onFilterChanged = { filter = it },
                    onSortChanged = { sort = it },
                )
            },
        )
    }
}

@Composable
internal fun OutboundProxyTargetsScreen(
    state: OutboundProxyUiState,
    apps: List<InstalledAppInfo>?,
    selected: Set<String>,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    onBack: () -> Unit,
    onSelectionChange: (Set<String>) -> Unit,
) {
    val strings = state.strings
    val textScale = state.textScale
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AppFilter.USER) }
    var sort by remember { mutableStateOf(AppSort.LABEL_ASC) }
    val loadedApps = apps ?: emptyList()
    val visible = visibleInstalledApps(
        apps = loadedApps,
        query = query,
        filter = filter,
        sort = sort,
        selected = selected,
    )
    fun update(change: (MutableSet<String>) -> Unit) {
        val next = selected.toMutableSet()
        change(next)
        onSelectionChange(next)
    }

    Box(Modifier.fillMaxSize().background(colors.page)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = state.listTopPadding.dp,
            ),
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
                        Modifier.fillMaxWidth().height(ComposeTokens.EMPTY_STATE_MIN_HEIGHT.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        com.haoze.diting.composeshared.ComposeCircleLoading(color = colors.primary)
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
                        title = strings.targetsCount.replace("{count}", selected.size.toString()),
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                }
                itemsIndexed(visible, key = { _, app -> app.packageName }) { index, app ->
                    Box(Modifier.padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
                        AppListCardRow(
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
                                    onChanged = {
                                        update { set ->
                                            if (!set.remove(app.packageName)) set.add(app.packageName)
                                        }
                                    },
                                )
                            },
                            onClick = {
                                update { set ->
                                    if (!set.remove(app.packageName)) set.add(app.packageName)
                                }
                            },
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
            title = strings.targetsTitle,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = true,
            onBack = onBack,
            actions = {
                AppListMenuButton(
                    strings = strings,
                    colors = colors,
                    styles = styles,
                    textScale = textScale,
                    filter = filter,
                    sort = sort,
                    onFilterChanged = { filter = it },
                    onSortChanged = { sort = it },
                    onSelectAll = { update { it.addAll(visible.map { app -> app.packageName }) } },
                    onClear = { update { it.clear() } },
                    onInvert = {
                        update { set ->
                            for (app in visible) {
                                if (!set.remove(app.packageName)) set.add(app.packageName)
                            }
                        }
                    },
                )
            },
        )
    }
}

@Composable
private fun AppListMenuButton(
    strings: OutboundProxyUiState.Strings,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    filter: AppFilter,
    sort: AppSort,
    onFilterChanged: (AppFilter) -> Unit,
    onSortChanged: (AppSort) -> Unit,
    onSelectAll: (() -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    onInvert: (() -> Unit)? = null,
) {
    val items = buildList {
        if (onSelectAll != null) {
            add(ComposeMenuItem(label = strings.selectAll, glyph = ComposeGlyphs.CHECKS, onPressed = onSelectAll))
        }
        if (onClear != null) {
            add(ComposeMenuItem(label = strings.clear, glyph = ComposeGlyphs.TRASH, onPressed = onClear))
        }
        if (onInvert != null) {
            add(
                ComposeMenuItem(
                    label = strings.invert,
                    glyph = ComposeGlyphs.ROTATE_CLOCKWISE,
                    onPressed = onInvert,
                ),
            )
        }
        add(
            ComposeMenuItem(
                label = strings.filter,
                glyph = ComposeGlyphs.FILTER,
                subItems = AppFilter.entries.map { option ->
                    ComposeMenuItem(
                        label = option.label(strings),
                        checked = option == filter,
                        onPressed = { onFilterChanged(option) },
                    )
                },
            ),
        )
        add(
            ComposeMenuItem(
                label = strings.sort,
                glyph = ComposeGlyphs.SORT_ASCENDING,
                subItems = AppSort.entries.map { option ->
                    ComposeMenuItem(
                        label = option.label(strings),
                        checked = option == sort,
                        onPressed = { onSortChanged(option) },
                    )
                },
            ),
        )
    }
    ComposePopupMenuBox(
        items = items,
        colors = colors,
        textScale = textScale,
        styles = styles,
    ) { open ->
        TonalIconButton(
            glyph = ComposeGlyphs.DOTS,
            iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
            colors = colors,
            textScale = textScale,
            styles = styles,
            tooltip = null,
            onClick = open,
        )
    }
}

@Composable
private fun AppListCardRow(
    app: InstalledAppInfo,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    isFirst: Boolean,
    isLast: Boolean,
    separatorVisible: Boolean,
    trailing: (@Composable () -> Unit)?,
    onClick: () -> Unit,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val rowHeight = ComposeTokens.twoLineRowHeight(textScale)
    val icon = rememberAppIcon(app.packageName, context)
    ComposeListRowContainer(
        colors = colors,
        topRadius = if (isFirst) ComposeTokens.CORNER_STANDARD else 0f,
        bottomRadius = if (isLast) ComposeTokens.CORNER_STANDARD else 0f,
        separatorVisible = separatorVisible,
        density = density.density,
        onClick = onClick,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = rowHeight.dp)
                .padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ComposeAppIcon(
                icon = icon,
                colors = colors,
                styles = styles,
            )
            Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            Column(Modifier.weight(1f)) {
                ComposeText(
                    text = app.label,
                    style = styles.rowTitle(textScale, colors.onSurface),
                    maxLines = 1,
                    lineHeight = ComposeTokens.ROW_TITLE_LEADING * textScale,
                )
                ComposeText(
                    text = app.packageName,
                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                    maxLines = 1,
                    lineHeight = ComposeTokens.SUPPORTING_LEADING * textScale,
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
                trailing()
            }
        }
    }
}
