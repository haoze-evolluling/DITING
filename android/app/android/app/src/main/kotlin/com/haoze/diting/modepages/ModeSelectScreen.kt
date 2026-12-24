package com.haoze.diting.modepages

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeIconBadge
import com.haoze.diting.composeshared.ComposeMetaChip
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTonalButtonBar
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TablerIcon

private val SelectEaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

internal data class ModeSelectActions(
    val onBack: () -> Unit,
    val onSelect: (String) -> Unit,
    val onConfirm: () -> Unit,
)

@Composable
internal fun ModeSelectScreen(
    state: ModeSelectUiState,
    currentMode: String,
    expandedMode: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ModeSelectActions,
) {
    ProvideFontScale(fontScale = 1f) {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            ModeSelectContent(state, currentMode, expandedMode, colors, styles, actions)
            ComposeTopBar(
                title = state.strings.title,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = state.showBack,
                onBack = actions.onBack,
            )
        }
    }
}

@Composable
private fun ModeSelectContent(
    state: ModeSelectUiState,
    currentMode: String,
    expandedMode: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ModeSelectActions,
) {
    val scrollState = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = state.listTopPadding.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (mode in state.modes) {
                ModeCard(
                    mode = mode,
                    selected = mode.key == currentMode,
                    expanded = mode.key == expandedMode,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    onPressed = { actions.onSelect(mode.key) },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            ComposeTonalButtonBar(
                label = state.strings.continueLabel,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                onClick = actions.onConfirm,
                modifier = Modifier.fillMaxWidth(),
                glyph = ComposeGlyphs.CHEVRON_RIGHT,
            )
        }
        Spacer(Modifier.height(state.bottomInset.dp))
    }
}

@Composable
private fun ModeCard(
    mode: ModeOption,
    selected: Boolean,
    expanded: Boolean,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onPressed: () -> Unit,
) {
    val accent = if (selected) colors.primary else colors.onSurfaceVariant
    val badgeColor = if (selected) {
        colors.primary.copy(alpha = 0.14f)
    } else {
        colors.surfaceContainerHigh
    }
    ComposeCard(
        colors = colors,
        modifier = Modifier.fillMaxWidth(),
        padding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 14.dp),
        onClick = onPressed,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = tween(300, easing = SelectEaseOut))
                .clipToBounds(),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ComposeIconBadge(
                    glyph = ComposeGlyphs.byName(mode.glyphName),
                    color = badgeColor,
                    foregroundColor = accent,
                    styles = styles,
                    size = 44f,
                    glyphSize = 24f,
                )
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ComposeText(
                            text = mode.title,
                            modifier = Modifier.weight(1f, fill = false),
                            style = styles.cardTitle(textScale, colors.onSurface),
                            maxLines = 1,
                        )
                        ComposeMetaChip(
                            label = mode.badge,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                    }
                    ComposeText(
                        text = mode.summary,
                        style = styles.supporting(textScale, colors.onSurfaceVariant),
                    )
                }
                if (selected) {
                    TablerIcon(
                        glyph = ComposeGlyphs.CHECK,
                        size = 24f,
                        color = colors.primary,
                        styles = styles,
                    )
                }
            }
            if (expanded) {
                ModeFeatureList(
                    mode = mode,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
            }
        }
    }
}

@Composable
private fun ModeFeatureList(
    mode: ModeOption,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.onSurface.copy(alpha = 0.08f)),
        )
        for (feature in mode.features) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.padding(top = 1.dp)) {
                    TablerIcon(
                        glyph = ComposeGlyphs.byName(feature.glyphName),
                        size = 18f,
                        color = colors.primary,
                        styles = styles,
                    )
                }
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    ComposeText(
                        text = feature.title,
                        style = styles.body(textScale, colors.onSurface, strong = true),
                    )
                    ComposeText(
                        text = feature.detail,
                        style = styles.caption(textScale, colors.onSurfaceVariant),
                    )
                }
            }
        }
    }
}
