package com.haoze.diting.othersettings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRowContainer
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.composeshared.rememberComposeTextStyles

@Immutable
private data class SettingsRow(
    val glyph: Int,
    val title: String,
    val action: String,
)

/**
 * 「其他设置」页的 Compose 实现，几何尺寸、配色与排版均对齐 Flutter 侧
 * `SettingsPage` + `CommonScaffold` + `PageBody` + `generateSection` + `NavEntryRow`。
 */
@Composable
internal fun OtherSettingsScreen(
    state: OtherSettingsUiState,
    onAction: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val styles = rememberComposeTextStyles(state.fontFamily, state.fontPath)
    val colors = remember(
        state.pageColor,
        state.cardColor,
        state.insetColor,
        state.onSurface,
        state.onSurfaceVariant,
    ) {
        ComposeColors(
            page = state.pageColor,
            card = state.cardColor,
            inset = state.insetColor,
            floating = state.cardColor,
            block = state.insetColor,
            onSurface = state.onSurface,
            onSurfaceVariant = state.onSurfaceVariant,
        )
    }

    // 与 Flutter 侧一致：字号缩放由 textScale 显式控制，屏蔽系统 fontScale。
    ProvideFontScale(fontScale = 1f) {
        Box(modifier.fillMaxSize().background(state.pageColor)) {
            SettingsContent(state, colors, styles, onAction)
            ComposeTopBar(
                title = state.strings.title,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = state.showBack,
                onBack = { onAction(OtherSettingsActions.BACK) },
                actions = {
                    TonalIconButton(
                        glyph = TablerGlyphs.TOOL,
                        iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        tooltip = state.strings.devOptions,
                        onClick = { onAction(OtherSettingsActions.DEVELOPER) },
                    )
                },
            )
        }
    }
}

@Composable
private fun SettingsContent(
    state: OtherSettingsUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    onAction: (String) -> Unit,
) {
    val scrollState = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = state.listTopPadding.dp),
    ) {
        SettingsSection(
            title = state.strings.runSection,
            rows = listOf(
                SettingsRow(TablerGlyphs.STACK_2, state.strings.workMode, OtherSettingsActions.MODE_SELECT),
                SettingsRow(TablerGlyphs.INFO_CIRCLE, state.strings.guide, OtherSettingsActions.MODE_ONBOARDING),
            ),
            state = state,
            colors = colors,
            styles = styles,
            onAction = onAction,
        )
        SettingsSection(
            title = state.strings.systemSection,
            rows = listOf(
                SettingsRow(TablerGlyphs.LANGUAGE, state.strings.language, OtherSettingsActions.LANGUAGE),
            ),
            state = state,
            colors = colors,
            styles = styles,
            onAction = onAction,
        )
        Spacer(Modifier.height(state.bottomInset.dp))
    }
}

@Composable
private fun SettingsSection(
    title: String,
    rows: List<SettingsRow>,
    state: OtherSettingsUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    onAction: (String) -> Unit,
) {
    var pressedIndex by remember(rows) { mutableStateOf(-1) }
    Column(Modifier.fillMaxWidth()) {
        ComposeSectionHeader(
            title = title,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp),
        ) {
            rows.forEachIndexed { index, row ->
                val isFirst = index == 0
                val isLast = index == rows.lastIndex
                val topRadius = if (isFirst) ComposeTokens.CORNER_STANDARD else 0f
                val bottomRadius = if (isLast) ComposeTokens.CORNER_STANDARD else 0f
                // 分隔线在自身或下一行被按下时隐藏（_RenderListRowSeparator 的行为）。
                val separatorVisible = !isLast && pressedIndex != index && pressedIndex != index + 1
                SettingsEntryRow(
                    row = row,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    state = state,
                    colors = colors,
                    styles = styles,
                    onAction = onAction,
                    onPressedChange = { pressed ->
                        pressedIndex = when {
                            pressed -> index
                            pressedIndex == index -> -1
                            else -> pressedIndex
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SettingsEntryRow(
    row: SettingsRow,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    state: OtherSettingsUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    onAction: (String) -> Unit,
    onPressedChange: (Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val rowHeight = ComposeTokens.rowHeight(state.textScale)
    ComposeListRowContainer(
        colors = colors,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        density = density.density,
        onPressedChange = onPressedChange,
        onClick = { onAction(row.action) },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = rowHeight.dp)
                .padding(
                    horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp,
                    vertical = ComposeTokens.LIST_ROW_VERTICAL_PADDING.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(ComposeTokens.LIST_LEADING_SLOT_WIDTH.dp),
                contentAlignment = Alignment.Center,
            ) {
                TablerIcon(
                    glyph = row.glyph,
                    size = ComposeTokens.LIST_ROW_ICON_SIZE,
                    color = colors.onSurfaceVariant,
                    styles = styles,
                )
            }
            Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            BasicText(
                text = row.title,
                modifier = Modifier.weight(1f),
                style = styles.rowTitle(state.textScale, colors.onSurface),
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            TablerIcon(
                glyph = ComposeGlyphs.CHEVRON_RIGHT,
                size = ComposeTokens.LIST_CHEVRON_SIZE,
                color = colors.onSurfaceVariant,
                styles = styles,
            )
        }
    }
}
