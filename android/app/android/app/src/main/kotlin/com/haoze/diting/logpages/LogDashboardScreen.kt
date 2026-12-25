package com.haoze.diting.logpages

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeDashboardAddCardButton
import com.haoze.diting.composeshared.ComposeDashboardEditBadge
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeNavigationDock
import com.haoze.diting.composeshared.ComposeNullStatus
import com.haoze.diting.composeshared.ComposeSheet
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextButton
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ComposeTonalButton
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.composeshared.composeDockInset

internal data class LogDashboardActions(
    val onToggleEdit: () -> Unit,
    val onEdit: () -> Unit,
    val onMode: () -> Unit,
    val onRefresh: () -> Unit,
    val onSelectDock: (String) -> Unit,
    val onBack: () -> Unit,
    val onAction: LogCardAction,
)

private const val EDIT_ITEM_GAP = 12f
private const val EDIT_BADGE_SIZE = 28f

@Composable
internal fun LogDashboardScreen(
    state: LogDashboardUiState,
    editing: Boolean,
    bottomInset: Float,
    styles: ComposeTextStyles,
    actions: LogDashboardActions,
) {
    ProvideFontScale(fontScale = 1f) {
        val colors = state.colors
        var showAddSheet by remember { mutableStateOf(false) }
        BackHandler(enabled = showAddSheet) { showAddSheet = false }
        var dragKind by remember { mutableStateOf<String?>(null) }
        var dragOffset by remember { mutableStateOf(0f) }
        val itemHeights = remember { mutableStateMapOf<String, Int>() }
        val scrollState = rememberScrollState()

        fun move(kind: String, delta: Int) {
            val index = state.cards.indexOfFirst { it.kind == kind }
            if (index < 0) return
            val to = index + delta
            if (to !in state.cards.indices) return
            actions.onAction(
                "moveLogDashboardWidget",
                mapOf("oldIndex" to index, "newIndex" to to),
            )
        }

        Box(Modifier.fillMaxSize().background(colors.page)) {
            Box(Modifier.fillMaxSize().verticalScroll(scrollState)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = (state.chrome.listTopPadding + 8f).dp),
                ) {
                    val side = 16f
                    if (editing) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = side.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            val hintDensity = LocalDensity.current.density
                            val hintShape = remember(hintDensity) {
                                val radius = ComposeTokens.CORNER_STANDARD * hintDensity
                                RoundedSuperellipseShape(radius, radius, radius, radius)
                            }
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(hintShape)
                                    .background(colors.primaryContainer)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                ComposeText(
                                    text = state.editHint,
                                    style = styles.caption(
                                        state.textScale,
                                        colors.onPrimaryContainer,
                                    ),
                                )
                            }
                            if (state.cards.isEmpty()) {
                                Box(Modifier.fillMaxWidth().padding(vertical = 32.dp)) {
                                    ComposeNullStatus(
                                        label = state.strings["allRemovedLabel"] ?: "",
                                        description = state.strings["allRemovedDescription"] ?: "",
                                        colors = colors,
                                        textScale = state.textScale,
                                        styles = styles,
                                        illustration = ComposeEmptyIllustration.DATA,
                                    )
                                }
                            } else {
                                Column(Modifier.fillMaxWidth()) {
                                for (card in state.cards) {
                                    val dragging = dragKind == card.kind
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = EDIT_ITEM_GAP.dp)
                                            .graphicsLayer {
                                                translationY = if (dragging) dragOffset else 0f
                                                alpha = if (dragging) 0.96f else 1f
                                                scaleX = if (dragging) 1.02f else 1f
                                                scaleY = if (dragging) 1.02f else 1f
                                            }
                                            .onGloballyPositioned { coords ->
                                                itemHeights[card.kind] = coords.size.height
                                            },
                                    ) {
                                        LogDashboardCardView(
                                            card = card,
                                            colors = colors,
                                            styles = styles,
                                            textScale = state.textScale,
                                            detailTooltip = state.detailTooltip,
                                            interactive = false,
                                            editBar = {
                                                Row(
                                                    Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    ComposeDashboardEditBadge(
                                                        glyph = ComposeGlyphs.GRIP_VERTICAL,
                                                        styles = styles,
                                                        background = colors.surfaceContainerHighest,
                                                        foreground = colors.onSurfaceVariant,
                                                        modifier = Modifier
                                                            .size(EDIT_BADGE_SIZE.dp)
                                                            .pointerInput(card.kind, state.cards.map { it.kind }) {
                                                                detectDragGestures(
                                                                    onDragStart = {
                                                                        dragKind = card.kind
                                                                        dragOffset = 0f
                                                                    },
                                                                    onDragEnd = {
                                                                        dragKind = null
                                                                        dragOffset = 0f
                                                                    },
                                                                    onDragCancel = {
                                                                        dragKind = null
                                                                        dragOffset = 0f
                                                                    },
                                                                    onDrag = { change, dragAmount ->
                                                                        change.consume()
                                                                        dragOffset += dragAmount.y
                                                                        val index = state.cards
                                                                            .indexOfFirst { it.kind == card.kind }
                                                                        if (index < 0) return@detectDragGestures
                                                                        if (dragOffset > 0f) {
                                                                            val next = state.cards.getOrNull(index + 1)
                                                                                ?: return@detectDragGestures
                                                                            val nextHeight = itemHeights[next.kind] ?: 0
                                                                            if (dragOffset > nextHeight / 2f) {
                                                                                move(card.kind, 1)
                                                                                dragOffset = 0f
                                                                            }
                                                                        } else if (dragOffset < 0f) {
                                                                            val previous = state.cards.getOrNull(index - 1)
                                                                                ?: return@detectDragGestures
                                                                            val previousHeight =
                                                                                itemHeights[previous.kind] ?: 0
                                                                            if (-dragOffset > previousHeight / 2f) {
                                                                                move(card.kind, -1)
                                                                                dragOffset = 0f
                                                                            }
                                                                        }
                                                                    },
                                                                )
                                                            },
                                                    )
                                                    Spacer(Modifier.width(10.dp))
                                                    ComposeText(
                                                        text = card.label,
                                                        modifier = Modifier.weight(1f),
                                                        style = styles.supporting(
                                                            state.textScale,
                                                            colors.onSurfaceVariant,
                                                        ).copy(fontFeatureSettings = "tnum"),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    ComposeDashboardEditBadge(
                                                        glyph = ComposeGlyphs.X,
                                                        styles = styles,
                                                        background = colors.errorContainer,
                                                        foreground = colors.onErrorContainer,
                                                        modifier = Modifier.size(EDIT_BADGE_SIZE.dp),
                                                        onClick = {
                                                            actions.onAction(
                                                                "removeLogDashboardWidget",
                                                                mapOf("kind" to card.kind),
                                                            )
                                                        },
                                                    )
                                                }
                                            },
                                            onAction = actions.onAction,
                                        )
                                    }
                                }
                                }
                            }
                            ComposeDashboardAddCardButton(
                                label = state.strings["addCard"] ?: "",
                                colors = colors,
                                styles = styles,
                                textScale = state.textScale,
                                onClick = { showAddSheet = true },
                            )
                        }
                    } else if (state.cards.isEmpty()) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = side.dp, top = 40.dp, end = side.dp),
                        ) {
                            ComposeNullStatus(
                                label = state.strings["emptyLabel"] ?: "",
                                description = state.strings["emptyDescription"] ?: "",
                                colors = colors,
                                textScale = state.textScale,
                                styles = styles,
                                illustration = ComposeEmptyIllustration.DATA,
                                action = {
                                    ComposeTonalButton(
                                        label = state.strings["enterEditMode"] ?: "",
                                        colors = colors,
                                        textScale = state.textScale,
                                        styles = styles,
                                        onClick = actions.onEdit,
                                        height = 40f,
                                        background = colors.secondaryContainer,
                                    )
                                },
                            )
                        }
                    } else {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = side.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            for (card in state.cards) {
                                LogDashboardCardView(
                                    card = card,
                                    colors = colors,
                                    styles = styles,
                                    textScale = state.textScale,
                                    detailTooltip = state.detailTooltip,
                                    interactive = true,
                                    onAction = actions.onAction,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val inset = if (state.standalone) {
                        state.chrome.bottomInset
                    } else {
                        composeDockInset(bottomInset)
                    }
                    Spacer(Modifier.height(inset.dp))
                }
            }

            ComposeTopBar(
                title = if (editing) state.editTitle else state.title,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                topInset = state.chrome.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = state.standalone,
                onBack = actions.onBack,
                actions = {
                    TonalIconButton(
                        glyph = if (editing) ComposeGlyphs.CHECK else ComposeGlyphs.LAYOUT_GRID_ADD,
                        iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        tooltip = if (editing) state.doneTooltip else state.editTooltip,
                        onClick = actions.onToggleEdit,
                    )
                    if (!editing) {
                        TonalIconButton(
                            glyph = ComposeGlyphs.ADJUSTMENTS,
                            iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                            colors = colors,
                            textScale = state.textScale,
                            styles = styles,
                            tooltip = state.modeTooltip,
                            onClick = actions.onMode,
                        )
                        TonalIconButton(
                            glyph = ComposeGlyphs.REFRESH,
                            iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                            colors = colors,
                            textScale = state.textScale,
                            styles = styles,
                            tooltip = state.refreshTooltip,
                            onClick = actions.onRefresh,
                        )
                    }
                },
            )

            if (!state.standalone) {
                ComposeNavigationDock(
                    destinations = state.dock,
                    selectedIndex = state.selectedIndex,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    bottomInset = bottomInset,
                    onSelected = { index ->
                        state.dock.getOrNull(index)?.let { actions.onSelectDock(it.key) }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            if (showAddSheet) {
                LogAddCardSheet(
                    state = state,
                    colors = colors,
                    styles = styles,
                    onDismiss = { showAddSheet = false },
                    onAdd = { kind ->
                        showAddSheet = false
                        actions.onAction("addLogDashboardWidget", mapOf("kind" to kind))
                    },
                    onRestore = {
                        actions.onAction("restoreLogDashboardWidgets", emptyMap())
                    },
                )
            }
        }
    }
}

@Composable
private fun LogAddCardSheet(
    state: LogDashboardUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
    onRestore: () -> Unit,
) {
    ComposeSheet(
        onDismiss = onDismiss,
        colors = colors,
        textScale = state.textScale,
        styles = styles,
        title = state.strings["addCard"] ?: "",
        topInset = state.chrome.topInset,
        actions = {
            ComposeTextButton(
                label = state.strings["restoreDefaults"] ?: "",
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                onClick = onRestore,
            )
        },
        content = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (state.available.isEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 32.dp)) {
                        ComposeNullStatus(
                            label = state.strings["allCardsAdded"] ?: "",
                            description = state.strings["allCardsAddedDescription"] ?: "",
                            colors = colors,
                            textScale = state.textScale,
                            styles = styles,
                            illustration = ComposeEmptyIllustration.DATA,
                        )
                    }
                } else {
                    ComposeSectionHeaderRow(
                        title = state.strings["availableCards"] ?: "",
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                    )
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        state.available.forEachIndexed { index, option ->
                            ComposeListRow(
                                title = option.label,
                                colors = colors,
                                textScale = state.textScale,
                                styles = styles,
                                topRadius = if (index == 0) ComposeTokens.CORNER_STANDARD else 0f,
                                bottomRadius = if (index == state.available.lastIndex) {
                                    ComposeTokens.CORNER_STANDARD
                                } else {
                                    0f
                                },
                                separatorVisible = index != state.available.lastIndex,
                                leadingGlyph = ComposeGlyphs.PLUS,
                                onClick = { onAdd(option.kind) },
                                trailing = {
                                    TablerIcon(
                                        glyph = ComposeGlyphs.CIRCLE_PLUS,
                                        size = 20f,
                                        color = colors.onSurfaceVariant,
                                        styles = styles,
                                    )
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(state.chrome.bottomInset.dp + 16.dp))
            }
        },
    )
}

@Composable
private fun ComposeSectionHeaderRow(
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    com.haoze.diting.composeshared.ComposeSectionHeader(
        title = title,
        colors = colors,
        textScale = textScale,
        styles = styles,
    )
}
