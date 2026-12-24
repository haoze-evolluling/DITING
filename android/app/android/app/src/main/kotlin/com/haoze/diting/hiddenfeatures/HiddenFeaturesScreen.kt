package com.haoze.diting.hiddenfeatures

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCheckbox
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TonalIconButton

internal data class HiddenFeaturesActions(
    val onBack: () -> Unit,
    val onReset: () -> Unit,
    val onSetVisible: (String, Boolean) -> Unit,
    val onToggle: (String) -> Unit,
)

@Composable
internal fun HiddenFeaturesScreen(
    state: HiddenFeaturesUiState,
    hidden: Set<String>,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: HiddenFeaturesActions,
) {
    ProvideFontScale(fontScale = 1f) {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            HiddenFeaturesContent(state, hidden, colors, styles, actions)
            ComposeTopBar(
                title = state.strings.title,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = state.showBack,
                onBack = actions.onBack,
                actions = {
                    TonalIconButton(
                        glyph = ComposeGlyphs.RESTORE,
                        iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        tooltip = state.strings.reset,
                        onClick = actions.onReset,
                        enabled = hidden.isNotEmpty(),
                    )
                },
            )
        }
    }
}

@Composable
private fun HiddenFeaturesContent(
    state: HiddenFeaturesUiState,
    hidden: Set<String>,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: HiddenFeaturesActions,
) {
    val scrollState = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = state.listTopPadding.dp),
    ) {
        for (section in state.sections) {
            ComposeSectionHeader(
                title = section.title,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
            )
            ComposeSectionCard {
                ComposeCardList(count = section.items.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    val item = section.items[index]
                    ComposeListRow(
                        title = item.title,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = ComposeGlyphs.byName(item.glyphName),
                        leadingIconSize = ComposeTokens.LIST_ROW_ICON_SIZE,
                        trailing = {
                            ComposeCheckbox(
                                checked = item.key !in hidden,
                                colors = colors,
                                onChanged = { visible -> actions.onSetVisible(item.key, visible) },
                                isCircle = false,
                            )
                        },
                        onClick = { actions.onToggle(item.key) },
                        onPressedChange = onPressedChange,
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.height(state.bottomInset.dp))
    }
}
