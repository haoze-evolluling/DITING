package com.haoze.diting.languagesettings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TablerIcon

internal data class LanguageActions(
    val onBack: () -> Unit,
    val onSelect: (String) -> Unit,
)

internal val LANGUAGE_OPTIONS = listOf("system", "chinese", "english")

internal fun LanguageStrings.optionLabel(mode: String): String = when (mode) {
    "chinese" -> optionChinese
    "english" -> optionEnglish
    else -> optionSystem
}

@Composable
internal fun LanguageScreen(
    state: LanguageUiState,
    strings: LanguageStrings,
    selectedMode: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: LanguageActions,
) {
    ProvideFontScale(fontScale = 1f) {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            LanguageContent(state, strings, selectedMode, colors, styles, actions)
            ComposeTopBar(
                title = strings.title,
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
private fun LanguageContent(
    state: LanguageUiState,
    strings: LanguageStrings,
    selectedMode: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: LanguageActions,
) {
    val scrollState = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = state.listTopPadding.dp),
    ) {
        ComposeSectionHeader(
            title = strings.section,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        ComposeSectionCard {
            ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                var openMenu by remember { mutableStateOf<(() -> Unit)?>(null) }
                ComposeListRow(
                    title = strings.rowTitle,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    leadingGlyph = ComposeGlyphs.LANGUAGE,
                    leadingIconSize = 20f,
                    trailing = {
                        val items = LANGUAGE_OPTIONS.map { option ->
                            ComposeMenuItem(
                                label = strings.optionLabel(option),
                                checked = option == selectedMode,
                                onPressed = { actions.onSelect(option) },
                            )
                        }
                        ComposePopupMenuBox(
                            items = items,
                            colors = colors,
                            textScale = state.textScale,
                            styles = styles,
                        ) { open ->
                            openMenu = open
                            OptionsValueButton(
                                label = strings.optionLabel(selectedMode),
                                colors = colors,
                                textScale = state.textScale,
                                styles = styles,
                                onClick = open,
                            )
                        }
                    },
                    onClick = { openMenu?.invoke() },
                    onPressedChange = onPressedChange,
                    contentPaddingEnd = 8f,
                )
            }
        }
        Spacer(Modifier.height(state.bottomInset.dp))
    }
}

@Composable
private fun OptionsValueButton(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .height(40.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.onSurface, bounded = true),
                onClick = onClick,
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ComposeText(
            text = label,
            modifier = Modifier.widthIn(max = 160.dp),
            style = styles.rowTitle(textScale, colors.onSurfaceVariant),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(4.dp))
        TablerIcon(
            glyph = ComposeGlyphs.SELECTOR,
            size = 20f,
            color = colors.onSurfaceVariant,
            styles = styles,
        )
    }
}
