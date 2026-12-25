package com.haoze.diting.homedashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeInlineNotice
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeNavigationDock
import com.haoze.diting.composeshared.ComposeNullStatus
import com.haoze.diting.composeshared.ComposeSheet
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.composeshared.composeDockInset

internal data class HomeDashboardActions(
    val onTogglePower: () -> Unit,
    val onToggleEdit: () -> Unit,
    val onSwitchMode: () -> Unit,
    val onSelectDock: (String) -> Unit,
    val onCardAction: (String, Map<String, Any?>) -> Unit,
    val onReorder: (List<String>) -> Unit,
)

/** 卡片显示顺序与可添加列表（本地编辑后先本地生效，再同步给 Flutter）。 */
internal data class HomeBoardState(
    val cards: List<HomeCardData>,
    val available: List<HomeAvailableCard>,
)

@Composable
internal fun HomeDashboardScreen(
    state: HomeDashboardUiState,
    board: HomeBoardState,
    bottomInset: Float,
    styles: ComposeTextStyles,
    actions: HomeDashboardActions,
) {
    ProvideFontScale(fontScale = 1f) {
        val colors = state.colors
        var showAddSheet by remember { mutableStateOf(false) }
        var showProviderSheet by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxSize().background(colors.page)) {
            HomeContent(
                state = state,
                board = board,
                colors = colors,
                styles = styles,
                actions = actions,
                bottomInset = bottomInset,
                onAddCard = { showAddSheet = true },
                onCardAction = { action, args ->
                    if (action == ACTION_OPEN_PROVIDER_SHEET) {
                        showProviderSheet = true
                    } else {
                        actions.onCardAction(action, args)
                    }
                },
            )
            ComposeTopBar(
                title = state.title,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                topInset = state.chrome.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = false,
                actions = {
                    TonalIconButton(
                        glyph = if (state.editing) {
                            ComposeGlyphs.CHECK
                        } else {
                            ComposeGlyphs.LAYOUT_GRID_ADD
                        },
                        iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        tooltip = state.editTooltip,
                        onClick = actions.onToggleEdit,
                    )
                    if (!state.editing) {
                        TonalIconButton(
                            glyph = ComposeGlyphs.ARROWS_EXCHANGE,
                            iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                            colors = colors,
                            textScale = state.textScale,
                            styles = styles,
                            tooltip = state.switchTooltip,
                            onClick = actions.onSwitchMode,
                        )
                    }
                },
            )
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
            if (showProviderSheet) {
                HomeProviderSheet(
                    state = state,
                    colors = colors,
                    styles = styles,
                    onDismiss = { showProviderSheet = false },
                    onSelect = { id ->
                        showProviderSheet = false
                        actions.onCardAction(ACTION_SELECT_PROVIDER, mapOf("id" to id))
                    },
                    onToggle = { id ->
                        actions.onCardAction(ACTION_TOGGLE_RACE_PROVIDER, mapOf("id" to id))
                    },
                    onMinProviders = {
                        actions.onCardAction(ACTION_MIN_PROVIDERS, emptyMap())
                    },
                    onOpenRoute = { route ->
                        actions.onCardAction(ACTION_OPEN_ROUTE, mapOf("route" to route))
                    },
                )
            }
            if (showAddSheet) {
                HomeAddCardSheet(
                    state = state,
                    board = board,
                    colors = colors,
                    styles = styles,
                    actions = actions,
                    onDismiss = { showAddSheet = false },
                )
            }
        }
    }
}

@Composable
private fun HomeContent(
    state: HomeDashboardUiState,
    board: HomeBoardState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: HomeDashboardActions,
    bottomInset: Float,
    onAddCard: () -> Unit,
    onCardAction: (String, Map<String, Any?>) -> Unit,
) {
    val scrollState = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthDp = maxWidth.value
        val side = maxOf(16f, (widthDp - 560f) / 2f)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = state.chrome.listTopPadding.dp),
        ) {
            if (!state.editing) {
                HomeHeadlineView(
                    headline = state.headline,
                    colors = colors,
                    styles = styles,
                    textScale = state.textScale,
                    onTogglePower = actions.onTogglePower,
                )
            }
            if (state.editing) {
                HomeEditBoard(
                    state = state,
                    board = board,
                    colors = colors,
                    styles = styles,
                    actions = actions,
                    side = side,
                    onAddCard = onAddCard,
                    onCardAction = onCardAction,
                )
            } else if (board.cards.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = side.dp, top = 40.dp, end = side.dp),
                ) {
                    ComposeNullStatus(
                        label = state.strings.allRemovedLabel,
                        description = state.strings.allRemovedDescription,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        illustration = ComposeEmptyIllustration.DATA,
                    )
                }
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = side.dp),
                    verticalArrangement = Arrangement.spacedBy(CARD_GAP.dp),
                ) {
                    for (card in board.cards) {
                        HomeCardView(
                            card = card,
                            colors = colors,
                            styles = styles,
                            textScale = state.textScale,
                            strings = state.strings,
                            editing = false,
                            onAction = onCardAction,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Spacer(Modifier.height(composeDockInset(bottomInset).dp))
        }
    }
}

private const val CARD_GAP = 16f
private const val EDIT_ITEM_GAP = 12f
private const val EDIT_BADGE_SIZE = 28f

@Composable
private fun HomeEditBoard(
    state: HomeDashboardUiState,
    board: HomeBoardState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: HomeDashboardActions,
    side: Float,
    onAddCard: () -> Unit,
    onCardAction: (String, Map<String, Any?>) -> Unit,
) {
    val density = LocalDensity.current
    val itemHeights = remember { mutableStateMapOf<String, Int>() }
    var dragKind by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    val cardShape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }

    fun move(kind: String, delta: Int) {
        val kinds = board.cards.map { it.kind }.toMutableList()
        val from = kinds.indexOf(kind)
        if (from < 0) return
        val to = from + delta
        if (to !in kinds.indices) return
        val moved = kinds.removeAt(from)
        kinds.add(to, moved)
        actions.onReorder(kinds)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = side.dp),
        verticalArrangement = Arrangement.spacedBy(CARD_GAP.dp),
    ) {
        ComposeInlineNotice(
            message = state.strings.editHint,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
            glyph = ComposeGlyphs.INFO_CIRCLE,
            backgroundColor = colors.primaryContainer,
            foregroundColor = colors.onPrimaryContainer,
        )
        if (board.cards.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(vertical = 32.dp)) {
                ComposeNullStatus(
                    label = state.strings.allRemovedLabel,
                    description = state.strings.allRemovedDescription,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    illustration = ComposeEmptyIllustration.DATA,
                )
            }
        } else {
            for (card in board.cards) {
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
                    HomeCardView(
                        card = card,
                        colors = colors,
                        styles = styles,
                        textScale = state.textScale,
                        strings = state.strings,
                        editing = true,
                        editBar = {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HomeEditBadge(
                                    glyph = ComposeGlyphs.GRIP_VERTICAL,
                                    styles = styles,
                                    background = colors.surfaceContainerHighest,
                                    foreground = colors.onSurfaceVariant,
                                    shape = cardShape,
                                    modifier = Modifier
                                        .size(EDIT_BADGE_SIZE.dp)
                                        .pointerInput(card.kind, board.cards.map { it.kind }) {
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
                                                    val index = board.cards
                                                        .indexOfFirst { it.kind == card.kind }
                                                    if (index < 0) return@detectDragGestures
                                                    if (dragOffset > 0f) {
                                                        val next = board.cards.getOrNull(index + 1)
                                                            ?: return@detectDragGestures
                                                        val nextHeight = itemHeights[next.kind] ?: 0
                                                        if (dragOffset > nextHeight / 2f) {
                                                            move(card.kind, 1)
                                                            dragOffset = 0f
                                                        }
                                                    } else if (dragOffset < 0f) {
                                                        val previous = board.cards.getOrNull(index - 1)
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
                                Spacer(Modifier.weight(1f))
                                HomeEditBadge(
                                    glyph = ComposeGlyphs.X,
                                    styles = styles,
                                    background = colors.errorContainer,
                                    foreground = colors.onErrorContainer,
                                    shape = cardShape,
                                    onClick = {
                                        actions.onReorder(
                                            board.cards
                                                .map { it.kind }
                                                .filterNot { it == card.kind },
                                        )
                                    },
                                    modifier = Modifier.size(EDIT_BADGE_SIZE.dp),
                                )
                            }
                        },
                        onAction = onCardAction,
                    )
                }
            }
        }
        HomeAddCardButton(
            label = state.strings.addCard,
            colors = colors,
            styles = styles,
            textScale = state.textScale,
            onClick = onAddCard,
        )
    }
}

/** 「添加卡片」弹层：列出尚未添加的卡片与「恢复默认」。 */
@Composable
private fun HomeAddCardSheet(
    state: HomeDashboardUiState,
    board: HomeBoardState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: HomeDashboardActions,
    onDismiss: () -> Unit,
) {
    ComposeSheet(
        onDismiss = onDismiss,
        colors = colors,
        textScale = state.textScale,
        styles = styles,
        title = state.strings.availableCards,
        topInset = state.chrome.topInset,
        content = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (board.available.isEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 32.dp)) {
                        ComposeNullStatus(
                            label = state.strings.allCardsAdded,
                            description = state.strings.allCardsAddedDescription,
                            colors = colors,
                            textScale = state.textScale,
                            styles = styles,
                            illustration = ComposeEmptyIllustration.DATA,
                        )
                    }
                } else {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        for ((index, option) in board.available.withIndex()) {
                            ComposeListRow(
                                title = option.label,
                                colors = colors,
                                textScale = state.textScale,
                                styles = styles,
                                topRadius = if (index == 0) ComposeTokens.CORNER_STANDARD else 0f,
                                bottomRadius = if (index == board.available.lastIndex) {
                                    ComposeTokens.CORNER_STANDARD
                                } else {
                                    0f
                                },
                                separatorVisible = index != board.available.lastIndex,
                                leadingGlyph = ComposeGlyphs.PLUS,
                                onClick = {
                                    onDismiss()
                                    actions.onReorder(
                                        board.cards.map { it.kind } + option.kind,
                                    )
                                },
                            )
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().padding(16.dp)) {
                    HomeAddCardButton(
                        label = state.strings.restoreDefaults,
                        colors = colors,
                        styles = styles,
                        textScale = state.textScale,
                        glyph = ComposeGlyphs.ROTATE_CLOCKWISE,
                        onClick = {
                            onDismiss()
                            actions.onCardAction(ACTION_RESTORE_DEFAULTS, emptyMap())
                        },
                    )
                }
            }
        },
    )
}

internal const val ACTION_RESTORE_DEFAULTS = "restoreDefaultWidgets"
internal const val ACTION_SELECT_PROVIDER = "selectProvider"
internal const val ACTION_TOGGLE_RACE_PROVIDER = "toggleRaceProvider"
internal const val ACTION_MIN_PROVIDERS = "providerMinCount"
internal const val ACTION_OPEN_ROUTE = "openRoute"

@Composable
private fun HomeEditBadge(
    glyph: Int,
    styles: ComposeTextStyles,
    background: Color,
    foreground: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Box(
        modifier
            .clip(shape)
            .background(background)
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                    )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        TablerIcon(glyph = glyph, size = 16f, color = foreground, styles = styles)
    }
}

@Composable
private fun HomeAddCardButton(
    label: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    onClick: () -> Unit,
    glyph: Int = ComposeGlyphs.PLUS,
) {
    val density = LocalDensity.current
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .border(1.dp, colors.outline, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = colors.onSurface),
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        TablerIcon(glyph = glyph, size = 18f, color = colors.primary, styles = styles)
        Spacer(Modifier.size(8.dp))
        ComposeText(
            text = label,
            style = styles.button(textScale, colors.primary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
