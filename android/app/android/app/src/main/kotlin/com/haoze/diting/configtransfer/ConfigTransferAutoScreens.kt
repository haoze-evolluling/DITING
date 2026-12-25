package com.haoze.diting.configtransfer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeNullStatus
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.TablerIcon

internal data class ConfigTransferAutoActions(
    val onBack: () -> Unit,
    val onToggleEnabled: (Boolean) -> Unit,
    val onEditInterval: () -> Unit,
    val onEditRetention: () -> Unit,
    val onBackupNow: () -> Unit,
    val onRestoreLatest: () -> Unit,
)

internal data class ConfigTransferHistoryActions(
    val onBack: () -> Unit,
    val onRestore: (ConfigTransferHistoryItem) -> Unit,
)

@Composable
internal fun ConfigTransferAutoScreen(
    state: ConfigTransferUiState,
    busy: String?,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ConfigTransferAutoActions,
) {
    val strings = state.strings
    val textScale = state.textScale
    val scroll = rememberScrollState()
    val snapshot = state.state
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(top = state.listTopPadding.dp),
        ) {
            ComposeSectionHeader(
                title = strings.autoSettingsSection,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                ComposeCardList(count = 6, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    when (index) {
                        0 -> ComposeSwitchRow(
                            title = strings.autoSwitch,
                            value = snapshot.autoEnabled,
                            onChanged = actions.onToggleEnabled,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            leadingGlyph = ComposeGlyphs.CLOUD_UPLOAD,
                            contentPaddingEnd = 8f,
                        )
                        1 -> ComposeListRow(
                            title = strings.autoInterval,
                            subtitle = snapshot.autoIntervalText,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            leadingGlyph = ComposeGlyphs.CLOCK,
                            onClick = actions.onEditInterval,
                        )
                        2 -> ComposeListRow(
                            title = strings.autoRetention,
                            subtitle = snapshot.autoRetentionText,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            leadingGlyph = ComposeGlyphs.CALENDAR_STATS,
                            onClick = actions.onEditRetention,
                        )
                        3 -> ComposeListRow(
                            title = strings.autoStatus,
                            subtitle = snapshot.autoStatusText,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            leadingGlyph = ComposeGlyphs.HISTORY,
                        )
                        4 -> ComposeListRow(
                            title = strings.autoNow,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            leadingGlyph = ComposeGlyphs.CLOUD_DOWNLOAD,
                            onClick = if (busy != null) null else actions.onBackupNow,
                        )
                        else -> ComposeListRow(
                            title = strings.autoRestoreLast,
                            subtitle = snapshot.autoRestoreSubtitle,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            leadingGlyph = ComposeGlyphs.RESTORE,
                            onClick = if (busy != null || !snapshot.hasLatestBackup) {
                                null
                            } else {
                                actions.onRestoreLatest
                            },
                        )
                    }
                }
            }
            if (busy != null) {
                BusyRow(label = busy, colors = colors, textScale = textScale, styles = styles)
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = strings.titleAuto,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = true,
            onBack = actions.onBack,
        )
    }
}

@Composable
internal fun ConfigTransferHistoryScreen(
    state: ConfigTransferUiState,
    restoringName: String?,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ConfigTransferHistoryActions,
) {
    val strings = state.strings
    val textScale = state.textScale
    val scroll = rememberScrollState()
    val snapshot = state.state
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(top = state.listTopPadding.dp),
        ) {
            when (snapshot.historyStatus) {
                "loading" -> PageLoadingRow(
                    label = strings.historyLoading,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                "error" -> ComposeNullStatus(
                    label = strings.historyLoadFailed,
                    description = snapshot.historyError.takeIf { it.isNotEmpty() },
                    illustration = ComposeEmptyIllustration.ERROR,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                else -> if (snapshot.history.isEmpty()) {
                    ComposeNullStatus(
                        label = strings.historyEmpty,
                        description = strings.historyEmptyHint,
                        illustration = ComposeEmptyIllustration.DATA,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                } else {
                    ComposeSectionHeader(
                        title = strings.historySection,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                    ComposeSectionCard {
                        ComposeCardList(count = snapshot.history.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            val item = snapshot.history[index]
                            val restoring = restoringName == item.name
                            ComposeListRow(
                                title = item.title,
                                subtitle = item.subtitle,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                                leadingGlyph = ComposeGlyphs.ARCHIVE,
                                onClick = if (restoringName != null) {
                                    null
                                } else {
                                    { actions.onRestore(item) }
                                },
                                trailing = {
                                    if (restoring) {
                                        ComposeCircleLoading(color = colors.primary, size = 18f)
                                    } else {
                                        TablerIcon(
                                            glyph = ComposeGlyphs.CHEVRON_RIGHT,
                                            size = 18f,
                                            color = colors.onSurfaceVariant,
                                            styles = styles,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = strings.titleHistory,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = true,
            onBack = actions.onBack,
        )
    }
}

/** `PageLoading`：居中圆环 48 + body 文案，外层上下 48。 */
@Composable
private fun PageLoadingRow(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ComposeCircleLoading(color = colors.primary, size = 48f)
            ComposeText(
                text = label,
                style = styles.body(textScale, colors.onSurfaceVariant),
            )
        }
    }
}
