package com.haoze.diting.troubleshooting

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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeKeyValueRow
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeNullStatus
import com.haoze.diting.composeshared.ComposeOverflowMenuButton
import com.haoze.diting.composeshared.ComposeSectionBlock
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSectionNote
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.TablerIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun TroubleshootingLogsView(
    state: TroubleshootingUiState,
    styles: ComposeTextStyles,
    logs: List<TroubleshootLogEntry>?,
    onOpen: (TroubleshootLogEntry) -> Unit,
) {
    val colors = state.colors
    val textScale = state.textScale
    val strings = state.strings
    if (logs == null) {
        Box(Modifier.fillMaxSize().padding(top = 48.dp)) {
            ComposeNullStatus(
                label = strings.logsReading,
                colors = colors,
                textScale = textScale,
                styles = styles,
                illustration = ComposeEmptyIllustration.LOGS,
            )
        }
        return
    }
    if (logs.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(top = 48.dp)) {
            ComposeNullStatus(
                label = strings.logsEmpty,
                description = strings.logsEmptyBody,
                colors = colors,
                textScale = textScale,
                styles = styles,
                illustration = ComposeEmptyIllustration.LOGS,
            )
        }
        return
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        ComposeSectionHeader(
            title = strings.logsAll,
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        ComposeSectionCard {
            ComposeCardList(count = logs.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                val entry = logs[index]
                ComposeListRow(
                    title = entry.timeLabel,
                    subtitle = "${kindLabel(state, entry.kind)} · ${entry.sizeLabel}",
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    leadingGlyph = if (entry.isRuntime) ComposeGlyphs.LOGS else ComposeGlyphs.BUG,
                    leadingIconSize = 20f,
                    leadingColor = if (entry.isRuntime) colors.onSurfaceVariant else colors.warning,
                    trailing = {
                        TablerIcon(
                            glyph = ComposeGlyphs.CHEVRON_RIGHT,
                            size = 18f,
                            color = colors.onSurfaceVariant,
                            styles = styles,
                        )
                    },
                    onClick = { onOpen(entry) },
                    onPressedChange = onPressedChange,
                )
            }
        }
        ComposeSectionNote(
            text = strings.logsCountText(logs.size),
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.height(state.bottomInset.dp))
    }
}

private fun kindLabel(state: TroubleshootingUiState, kind: String): String =
    if (kind == "runtime") state.strings.logsKindRuntime else state.strings.logsKindCrash

@Composable
internal fun LogDetailSheetContent(
    state: TroubleshootingUiState,
    styles: ComposeTextStyles,
    entry: TroubleshootLogEntry,
    busy: Boolean,
    onOpenContent: () -> Unit,
    onShare: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = state.colors
    val textScale = state.textScale
    val strings = state.strings
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 0.dp),
    ) {
        ComposeSectionBlock(
            title = strings.logsDetailInfo,
            colors = colors,
            textScale = textScale,
            styles = styles,
        ) {
            ComposeCard(
                colors = colors,
                padding = PaddingValues(vertical = 4.dp),
            ) {
                Column {
                    ComposeKeyValueRow(
                        label = strings.logsFileName,
                        value = entry.name,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                    ComposeKeyValueRow(
                        label = strings.logsFileType,
                        value = kindLabel(state, entry.kind),
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                    ComposeKeyValueRow(
                        label = strings.logsFileSize,
                        value = entry.sizeLabel,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        tabular = true,
                    )
                    ComposeKeyValueRow(
                        label = strings.logsModifiedAt,
                        value = entry.timeLabel,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        tabular = true,
                    )
                }
            }
        }
        ComposeSectionBlock(
            title = strings.logsLogContent,
            colors = colors,
            textScale = textScale,
            styles = styles,
        ) {
            ComposeCard(
                colors = colors,
                padding = PaddingValues(14.dp),
                onClick = if (busy) null else onOpenContent,
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TablerIcon(
                        glyph = ComposeGlyphs.ALIGN_LEFT,
                        size = 22f,
                        color = colors.onSurface,
                        styles = styles,
                    )
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ComposeText(
                            text = strings.logsViewContent,
                            style = styles.rowTitle(textScale, colors.onSurface),
                        )
                        ComposeText(
                            text = strings.logsViewContentBody,
                            style = styles.caption(textScale, colors.onSurfaceVariant),
                        )
                    }
                    TablerIcon(
                        glyph = ComposeGlyphs.CHEVRON_RIGHT,
                        size = 18f,
                        color = colors.onSurfaceVariant,
                        styles = styles,
                    )
                }
            }
        }
        ComposeSectionHeader(
            title = strings.logsActions,
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        ComposeSectionCard {
            ComposeCardList(count = 3, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                when (index) {
                    0 -> ComposeListRow(
                        title = strings.logsShare,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = ComposeGlyphs.SEND,
                        leadingIconSize = 20f,
                        onClick = if (busy) null else onShare,
                        onPressedChange = onPressedChange,
                    )
                    1 -> ComposeListRow(
                        title = strings.logsDownload,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = ComposeGlyphs.CLOUD_DOWNLOAD,
                        leadingIconSize = 20f,
                        onClick = if (busy) null else onDownload,
                        onPressedChange = onPressedChange,
                    )
                    else -> ComposeListRow(
                        title = strings.commonDelete,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = ComposeGlyphs.TRASH,
                        leadingIconSize = 20f,
                        leadingColor = colors.error,
                        titleColor = colors.error,
                        onClick = if (busy) null else onDelete,
                        onPressedChange = onPressedChange,
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.height(state.bottomInset.dp))
    }
}

private data class LogReadState(
    val content: String? = null,
    val truncated: Boolean = false,
    val loading: Boolean = true,
)

@Composable
internal fun TroubleshootingLogContentScreen(
    state: TroubleshootingUiState,
    styles: ComposeTextStyles,
    kind: String,
    name: String,
    onBack: () -> Unit,
    onShared: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val colors = state.colors
    val textScale = state.textScale
    val strings = state.strings
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val read by produceState(initialValue = LogReadState(), kind, name) {
        val result = withContext(Dispatchers.IO) { TroubleshootingNative.readLog(context, kind, name) }
        value = LogReadState(content = result.first, truncated = result.second, loading = false)
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = state.listTopPadding.dp),
        ) {
            ComposeSectionBlock(
                title = strings.logsLogContent,
                colors = colors,
                textScale = textScale,
                styles = styles,
            ) {
                ComposeCard(
                    colors = colors,
                    padding = PaddingValues(14.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ComposeText(
                            text = "${kindLabel(state, kind)} · $name",
                            style = styles.supporting(textScale, colors.onSurfaceVariant),
                        )
                        if (read.loading) {
                            Box(
                                Modifier.fillMaxWidth().padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                ComposeCircleLoading(color = colors.primary)
                            }
                        } else {
                            val text = read.content
                            if (text.isNullOrEmpty()) {
                                ComposeText(
                                    text = strings.logsEmptyContent,
                                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SelectionContainer {
                                        ComposeText(
                                            text = text,
                                            style = styles.code(textScale, colors.onSurface),
                                        )
                                    }
                                    if (read.truncated) {
                                        ComposeText(
                                            text = strings.logsTruncated,
                                            style = styles.micro(textScale, colors.onSurfaceVariant),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = name,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = true,
            onBack = onBack,
            actions = {
                ComposeOverflowMenuButton(
                    items = listOf(
                        ComposeMenuItem(
                            label = strings.logsShare,
                            glyph = ComposeGlyphs.SEND,
                            onPressed = if (busy) {
                                null
                            } else {
                                {
                                    busy = true
                                    scope.launch {
                                        val shared = withContext(Dispatchers.IO) {
                                            TroubleshootingNative.shareLog(context, kind, name)
                                        }
                                        busy = false
                                        onShared(shared)
                                    }
                                }
                            },
                        ),
                    ),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
            },
        )
    }
}
