package com.haoze.diting.featurehub

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeNavigationDock
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.composeshared.composeDockInset

internal data class FeatureHubActions(
    val onOpenRoute: (String, Boolean) -> Unit,
    val onSelectDock: (String) -> Unit,
)

@Composable
internal fun FeatureHubScreen(
    state: FeatureHubUiState,
    bottomInset: Float,
    styles: ComposeTextStyles,
    actions: FeatureHubActions,
) {
    ProvideFontScale(fontScale = 1f) {
        val colors = state.colors
        Box(Modifier.fillMaxSize().background(colors.page)) {
            FeatureHubContent(state, colors, styles, actions, bottomInset)
            ComposeTopBar(
                title = state.title,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = false,
                actions = {
                    TonalIconButton(
                        glyph = ComposeGlyphs.SEARCH,
                        iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        tooltip = state.searchTooltip,
                        onClick = { actions.onOpenRoute("/search", false) },
                    )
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
        }
    }
}

@Composable
private fun FeatureHubContent(
    state: FeatureHubUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: FeatureHubActions,
    bottomInset: Float,
) {
    val scrollState = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = state.listTopPadding.dp),
    ) {
        for (category in state.categories) {
            FeatureHubCategorySection(category, state, colors, styles, actions)
        }
        Spacer(Modifier.height(composeDockInset(bottomInset).dp))
    }
}

@Composable
private fun FeatureHubCategorySection(
    category: FeatureHubCategory,
    state: FeatureHubUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: FeatureHubActions,
) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 4.dp),
    ) {
        ComposeSectionHeader(
            title = category.title,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            var index = 0
            while (index < category.cards.size) {
                val left = category.cards[index]
                val right = category.cards.getOrNull(index + 1)
                Row(
                    Modifier.fillMaxWidth().padding(bottom = GRID_GAP.dp),
                    horizontalArrangement = Arrangement.spacedBy(GRID_GAP.dp),
                ) {
                    FeatureCard(left, state, colors, styles, actions, Modifier.weight(1f))
                    if (right != null) {
                        FeatureCard(right, state, colors, styles, actions, Modifier.weight(1f))
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
                index += 2
            }
        }
    }
}

private const val GRID_GAP = 10f
private const val CARD_HEIGHT = 92f

@Composable
private fun FeatureCard(
    card: FeatureHubCard,
    state: FeatureHubUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: FeatureHubActions,
    modifier: Modifier = Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = tween(durationMillis = 140),
        label = "feature-card-scale",
    )
    val height = CARD_HEIGHT * state.textScale
    Box(
        modifier
            .height(height.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .pointerInput(card.route) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { actions.onOpenRoute(card.route, false) },
                    onLongPress = card.longPressRoute?.let { route ->
                        { actions.onOpenRoute(route, true) }
                    },
                )
            },
    ) {
        ComposeCard(
            colors = colors,
            modifier = Modifier.fillMaxSize(),
            padding = androidx.compose.foundation.layout.PaddingValues(12.dp),
        ) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start,
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TablerIcon(
                        glyph = card.glyph,
                        size = 20f,
                        color = colors.primary,
                        styles = styles,
                    )
                    Spacer(Modifier.weight(1f))
                    if (card.hint != null) {
                        ComposeText(
                            text = card.hint,
                            style = styles.micro(state.textScale, colors.onSurfaceVariant),
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                ComposeText(
                    text = card.title,
                    style = styles.body(state.textScale, colors.onSurface, strong = true),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                ComposeText(
                    text = card.description,
                    style = styles.micro(state.textScale, colors.onSurfaceVariant),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
