package com.haoze.diting.developersettings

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeInlineNotice
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSectionNote
import com.haoze.diting.composeshared.ComposeSwitch
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.fillTemplate

internal data class DeveloperActions(
    val onBack: () -> Unit,
    val onToggleDeveloperMode: (Boolean) -> Unit,
    val onAction: (DeveloperActionItem) -> Unit,
)

@Composable
internal fun DeveloperScreen(
    state: DeveloperUiState,
    developerMode: Boolean,
    runningAction: String?,
    storageBytes: Long,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: DeveloperActions,
) {
    ProvideFontScale(fontScale = 1f) {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            DeveloperContent(state, developerMode, runningAction, storageBytes, colors, styles, actions)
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
private fun DeveloperContent(
    state: DeveloperUiState,
    developerMode: Boolean,
    runningAction: String?,
    storageBytes: Long,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: DeveloperActions,
) {
    val scrollState = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = state.listTopPadding.dp),
    ) {
        DeveloperModeCard(
            state = state,
            enabled = developerMode,
            colors = colors,
            styles = styles,
            onToggle = actions.onToggleDeveloperMode,
        )
        StorageCard(
            state = state,
            storageBytes = storageBytes,
            colors = colors,
            styles = styles,
        )
        ComposeSectionHeader(
            title = state.strings.experimental,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        ComposeSectionCard {
            ComposeCardList(count = state.actions.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                val action = state.actions[index]
                val running = runningAction == action.key
                val enabled = developerMode && runningAction == null
                val glyphColor = when {
                    !enabled -> colors.onSurfaceVariant.copy(alpha = 0.4f)
                    action.destructive -> colors.error
                    else -> colors.onSurfaceVariant
                }
                val titleColor = if (action.destructive && enabled) colors.error else colors.onSurface
                ComposeListRow(
                    title = action.title,
                    subtitle = if (running) state.strings.running else action.subtitle,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    titleColor = titleColor,
                    leadingGlyph = if (running) null else ComposeGlyphs.byName(action.glyphName),
                    leadingContent = if (running) {
                        {
                            ComposeCircleLoading(
                                color = colors.primary,
                                size = 20f,
                            )
                        }
                    } else {
                        null
                    },
                    leadingIconSize = 20f,
                    leadingColor = glyphColor,
                    trailing = if (running) {
                        null
                    } else {
                        {
                            TablerIcon(
                                glyph = ComposeGlyphs.CHEVRON_RIGHT,
                                size = 20f,
                                color = colors.onSurfaceVariant,
                                styles = styles,
                            )
                        }
                    },
                    onClick = if (enabled) {
                        { actions.onAction(action) }
                    } else {
                        null
                    },
                    onPressedChange = onPressedChange,
                    subtitleMaxLines = 2,
                )
            }
        }
        ComposeSectionNote(
            text = state.strings.footerWarning,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
            glyph = ComposeGlyphs.ALERT_TRIANGLE,
            accent = colors.warning,
        )
        Spacer(Modifier.height(state.bottomInset.dp))
    }
}

@Composable
private fun DeveloperModeCard(
    state: DeveloperUiState,
    enabled: Boolean,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    onToggle: (Boolean) -> Unit,
) {
    ComposeCard(
        colors = colors,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 16.dp),
        padding = PaddingValues(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 12.dp),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TablerIcon(
                    glyph = ComposeGlyphs.TOOL,
                    size = 22f,
                    color = if (enabled) colors.primary else colors.onSurfaceVariant,
                    styles = styles,
                )
                Column(Modifier.weight(1f)) {
                    ComposeText(
                        text = state.strings.warningTitle,
                        style = styles.rowTitle(state.textScale, colors.onSurface),
                    )
                    ComposeText(
                        text = if (enabled) state.strings.unlocked else state.strings.locked,
                        style = styles.supporting(state.textScale, colors.onSurfaceVariant),
                    )
                }
                ComposeSwitch(
                    value = enabled,
                    colors = colors,
                    onChanged = onToggle,
                )
            }
            ComposeInlineNotice(
                message = state.strings.warning,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
            )
        }
    }
}

@Composable
private fun StorageCard(
    state: DeveloperUiState,
    storageBytes: Long,
    colors: ComposeColors,
    styles: ComposeTextStyles,
) {
    ComposeCard(
        colors = colors,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 16.dp),
        padding = PaddingValues(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 12.dp),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TablerIcon(
                    glyph = ComposeGlyphs.DATABASE,
                    size = 22f,
                    color = colors.primary,
                    styles = styles,
                )
                ComposeText(
                    text = state.strings.storageTitle,
                    style = styles.rowTitle(state.textScale, colors.onSurface),
                )
            }
            if (storageBytes > 0) {
                val kb = ((storageBytes + 512) / 1024)
                ComposeText(
                    text = state.strings.storageFilesTemplate.fillTemplate(
                        mapOf(
                            "count" to DATABASE_COUNT.toString(),
                            "kb" to kb.toString(),
                        ),
                    ),
                    style = styles.supporting(state.textScale, colors.onSurfaceVariant),
                )
            }
        }
    }
}
