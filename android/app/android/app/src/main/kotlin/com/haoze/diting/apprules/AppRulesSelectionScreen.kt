package com.haoze.diting.apprules

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.AppFilter
import com.haoze.diting.composeshared.AppSort
import com.haoze.diting.composeshared.ComposeAppListCardRow
import com.haoze.diting.composeshared.ComposeAppListMenuButton
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCheckbox
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeDebouncedSearchField
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeFloatingBarSurface
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeNullStatus
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextButton
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTonalButton
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.InstalledAppInfo
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.visibleInstalledApps

@Composable
internal fun AppRulesSelectionScreen(
    state: AppRulesUiState,
    styles: ComposeTextStyles,
    kind: AppRulesSelectionKind,
    store: AppRulesStore,
    apps: List<InstalledAppInfo>?,
    appsError: String?,
    onRequestPermission: () -> Unit,
    showSnack: (String, Int) -> Unit,
    onBack: () -> Unit,
) {
    val colors = state.colors
    val strings = state.strings
    val textScale = state.textScale
    val title = if (kind == AppRulesSelectionKind.BLOCKED) strings.titleBlocked else strings.titleExcluded
    val selectionTitle = if (kind == AppRulesSelectionKind.BLOCKED) {
        strings.blockSelection
    } else {
        strings.excludeSelection
    }
    val showToggle = kind == AppRulesSelectionKind.BLOCKED
    val initial = remember(kind) { store.readSelection(kind) }
    var selected by remember(kind) { mutableStateOf(initial.packages) }
    var initialSelected by remember(kind) { mutableStateOf(initial.packages) }
    var enabled by remember(kind) { mutableStateOf(initial.enabled) }
    var initialEnabled by remember(kind) { mutableStateOf(initial.enabled) }
    var query by remember(kind) { mutableStateOf("") }
    var filter by remember(kind) {
        mutableStateOf(AppFilter.fromStorageValue(store.filterRaw(kind)))
    }
    var sort by remember(kind) {
        mutableStateOf(AppSort.fromStorageValue(store.sortRaw(kind)))
    }
    var unsavedDialog by remember { mutableStateOf(false) }

    val loadedApps = apps.orEmpty()
    val loading = apps == null && appsError == null
    val ready = apps != null && appsError == null
    val visible = visibleInstalledApps(
        apps = loadedApps,
        query = query,
        filter = filter,
        sort = sort,
        selected = selected,
    )
    val visiblePackages = remember(visible) { visible.map { it.packageName }.toSet() }
    val dirty = enabled != initialEnabled || selected != initialSelected

    fun save() {
        val next = selected.toSet()
        if (kind == AppRulesSelectionKind.BLOCKED) {
            store.saveBlocked(next, enabled)
        } else {
            store.saveExcluded(next)
        }
        initialSelected = next
        initialEnabled = enabled
        showSnack(strings.selectionSaved, com.haoze.diting.composeshared.ComposeBannerLevel.INFO)
    }

    fun handleBack() {
        if (unsavedDialog) {
            unsavedDialog = false
            return
        }
        if (dirty) {
            unsavedDialog = true
            return
        }
        onBack()
    }

    BackHandler { handleBack() }

    val footLabel = when {
        loadedApps.isEmpty() && selected.isEmpty() -> strings.selectionNoAppsAvailable
        selected.isEmpty() -> strings.selectionNoAppsYet
        else -> strings.selectionCount(selected.size)
    }

    Box(Modifier.fillMaxSize().background(colors.page)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = state.listTopPadding.dp),
        ) {
            if (showToggle) {
                item(key = "toggle") {
                    Column {
                        ComposeSectionHeader(
                            title = strings.selectionSwitch,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                        ComposeSectionCard {
                            ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                                ComposeSwitchRow(
                                    title = strings.blockToggle,
                                    subtitle = if (selected.isEmpty()) {
                                        strings.blockToggleEmpty
                                    } else {
                                        strings.selectionCount(selected.size)
                                    },
                                    value = enabled,
                                    onChanged = { enabled = it },
                                    leadingGlyph = ComposeGlyphs.WIFI_OFF,
                                    leadingSlotWidth = ComposeTokens.APP_ICON_TILE_SIZE,
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    onPressedChange = onPressedChange,
                                )
                            }
                        }
                    }
                }
            }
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
            if (loading) {
                item(key = "loading") {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ComposeCircleLoading(color = colors.primary)
                    }
                }
            } else if (appsError != null) {
                item(key = "error") {
                    ComposeNullStatus(
                        label = strings.appListUnavailable,
                        description = appsError,
                        illustration = ComposeEmptyIllustration.APPS,
                        minHeight = 260f,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        action = {
                            ComposeTextButton(
                                label = strings.grantPermission,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                onClick = onRequestPermission,
                            )
                        },
                    )
                }
            } else if (ready) {
                if (visible.isEmpty()) {
                    item(key = "empty") {
                        ComposeNullStatus(
                            label = if (loadedApps.isEmpty()) {
                                strings.selectionNoAppsAvailable
                            } else {
                                strings.noMatch
                            },
                            illustration = if (loadedApps.isEmpty()) {
                                ComposeEmptyIllustration.APPS
                            } else {
                                ComposeEmptyIllustration.SEARCH
                            },
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                    }
                } else {
                    item(key = "header") {
                        ComposeSectionHeader(
                            title = selectionTitle,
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
                                selected = next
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
            }
            item(key = "bottom") {
                Column(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(24.dp))
                    // 与 Flutter `FloatingFootBar` 等价：DockInsetScope + dockedSearchInset(64)。
                    Spacer(Modifier.height((state.bottomInset + 64f).dp))
                }
            }
        }
        ComposeTopBar(
            title = title,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = state.showBack,
            onBack = { handleBack() },
            actions = {
                ComposeAppListMenuButton(
                    labels = strings.appListLabels,
                    filter = filter,
                    sort = sort,
                    colors = colors,
                    styles = styles,
                    textScale = textScale,
                    onFilterChanged = { value ->
                        filter = value
                        store.setFilterRaw(kind, value.storageValue)
                    },
                    onSortChanged = { value ->
                        sort = value
                        store.setSortRaw(kind, value.storageValue)
                    },
                    onSelectAll = { selected = selected + visiblePackages },
                    onClear = { selected = emptySet() },
                    onInvert = {
                        selected = (selected - visiblePackages) + (visiblePackages - selected)
                    },
                )
            },
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(
                    start = ComposeTokens.LIST_CONTENT_PADDING_H.dp,
                    end = ComposeTokens.LIST_CONTENT_PADDING_H.dp,
                    bottom = state.bottomInset.dp,
                ),
        ) {
            ComposeFloatingBarSurface(colors = colors, modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(ComposeTokens.SEARCH_HEIGHT.dp)
                        .padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TablerIcon(
                        glyph = ComposeGlyphs.INFO_CIRCLE,
                        size = ComposeTokens.LIST_ROW_ICON_SIZE,
                        color = colors.onSurfaceVariant,
                        styles = styles,
                    )
                    ComposeText(
                        text = footLabel,
                        style = styles.supporting(textScale, colors.onSurfaceVariant),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = ComposeTokens.SUPPORTING_LEADING * textScale,
                    )
                    ComposeTonalButton(
                        label = strings.selectionSave,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        height = ComposeTokens.TONAL_BUTTON_COMPACT,
                        background = colors.block,
                        onClick = if (dirty) ({ save() }) else null,
                    )
                }
            }
        }
    }

    if (unsavedDialog) {
        AppRulesUnsavedDialog(
            title = strings.selectionSaveTitle,
            message = strings.selectionSaveBody(title),
            discardLabel = strings.discard,
            saveLabel = strings.save,
            colors = colors,
            textScale = textScale,
            styles = styles,
            onCancel = { unsavedDialog = false },
            onDiscard = {
                unsavedDialog = false
                onBack()
            },
            onSave = {
                unsavedDialog = false
                save()
                onBack()
            },
        )
    }
}
