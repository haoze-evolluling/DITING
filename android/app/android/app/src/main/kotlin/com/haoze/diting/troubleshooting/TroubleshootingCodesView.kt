package com.haoze.diting.troubleshooting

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeChipRow
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeFilterPill
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeNullStatus
import com.haoze.diting.composeshared.ComposeSearchField
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSectionNote
import com.haoze.diting.composeshared.ComposeStatItem
import com.haoze.diting.composeshared.ComposeStatStrip
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.TablerIcon

@Composable
internal fun TroubleshootingCodesView(
    state: TroubleshootingUiState,
    styles: ComposeTextStyles,
    recentCount: Int,
    onOpenCode: (String) -> Unit,
) {
    val colors = state.colors
    val textScale = state.textScale
    val strings = state.strings
    var query by remember { mutableStateOf("") }
    var domain by remember { mutableStateOf<String?>(null) }
    val entries = ErrorCatalog.search(query, domain)
    val domains = ErrorCatalog.values.map { it.domain }.distinct()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
            ComposeSearchField(
                value = query,
                hint = strings.codesSearchHint,
                clearTooltip = "",
                colors = colors,
                textScale = textScale,
                styles = styles,
                onValueChange = { query = it },
            )
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.padding(horizontal = 16.dp)) {
            ComposeChipRow(colors = colors) {
                ComposeFilterPill(
                    label = strings.codesAll,
                    selected = domain == null,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onClick = if (domain == null) null else ({ domain = null }),
                )
                domains.forEach { item ->
                    ComposeFilterPill(
                        label = "$item · ${strings.domainLabel(item)}",
                        selected = domain == item,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        onClick = if (domain == item) null else ({ domain = item }),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.padding(horizontal = 16.dp)) {
            ComposeCard(colors = colors) {
                ComposeStatStrip(
                    stats = listOf(
                        ComposeStatItem(strings.codesRegistered, ErrorCatalog.values.size.toString()),
                        ComposeStatItem(strings.errorRecentTitle, recentCount.toString()),
                    ),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
            }
        }
        if (entries.isEmpty()) {
            Box(Modifier.padding(top = 48.dp)) {
                ComposeNullStatus(
                    label = strings.codesNoMatch,
                    description = strings.codesNoMatchBody,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    illustration = ComposeEmptyIllustration.SEARCH,
                )
            }
        } else {
            ComposeSectionHeader(
                title = strings.codesCatalog,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                ComposeCardList(count = entries.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    val entry = entries[index]
                    val severe = entry.severity == ErrorSeverity.ERROR || entry.severity == ErrorSeverity.FATAL
                    ComposeListRow(
                        title = "${entry.code} · ${entry.title(state.zh)}",
                        subtitle = entry.description(state.zh),
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = ComposeGlyphs.ALERT_CIRCLE,
                        leadingIconSize = 20f,
                        leadingColor = if (severe) colors.error else colors.warning,
                        trailing = {
                            TablerIcon(
                                glyph = ComposeGlyphs.CHEVRON_RIGHT,
                                size = 18f,
                                color = colors.onSurfaceVariant,
                                styles = styles,
                            )
                        },
                        onClick = { onOpenCode(entry.code) },
                        onPressedChange = onPressedChange,
                    )
                }
            }
            ComposeSectionNote(
                text = strings.codesCountText(entries.size),
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
        }
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.height(state.bottomInset.dp))
    }
}

@Composable
internal fun ErrorCodeDetailScreen(
    state: TroubleshootingUiState,
    styles: ComposeTextStyles,
    code: String,
    onBack: () -> Unit,
    onCopyCode: (String) -> Unit,
    onExportReport: (String) -> Unit,
) {
    val colors = state.colors
    val textScale = state.textScale
    val strings = state.strings
    val definition = ErrorCatalog.find(code)
    if (definition == null) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                ComposeNullStatus(
                    label = strings.codeUnknown,
                    description = strings.codeUnknownBody,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    illustration = ComposeEmptyIllustration.ERROR,
                )
            }
            com.haoze.diting.composeshared.ComposeTopBar(
                title = strings.detailsTitle,
                colors = colors,
                textScale = textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(androidx.compose.ui.Alignment.TopCenter),
                showBack = true,
                onBack = onBack,
            )
        }
        return
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = state.listTopPadding.dp),
        ) {
            Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 20.dp)) {
                ComposeCard(
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                    padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 48.dp, vertical = 20.dp),
                ) {
                    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                        com.haoze.diting.composeshared.ComposeText(
                            text = definition.title(state.zh),
                            style = styles.pageTitle(textScale, colors.onSurface),
                        )
                        com.haoze.diting.composeshared.ComposeText(
                            text = definition.description(state.zh),
                            style = styles.body(textScale, colors.onSurface),
                        )
                    }
                }
            }
            com.haoze.diting.composeshared.ComposeSectionBlock(
                title = strings.detailsTitle,
                colors = colors,
                textScale = textScale,
                styles = styles,
            ) {
                ComposeCard(
                    colors = colors,
                    padding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp),
                ) {
                    Column {
                        com.haoze.diting.composeshared.ComposeKeyValueRow(
                            label = strings.errorCode,
                            value = definition.code,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                        com.haoze.diting.composeshared.ComposeKeyValueRow(
                            label = strings.errorModule,
                            value = "${definition.domain} · ${strings.domainLabel(definition.domain)}",
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                        com.haoze.diting.composeshared.ComposeKeyValueRow(
                            label = strings.errorReason,
                            value = definition.reason,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                        com.haoze.diting.composeshared.ComposeKeyValueRow(
                            label = strings.errorSeverity,
                            value = strings.severityLabel(definition.severity),
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                        com.haoze.diting.composeshared.ComposeKeyValueRow(
                            label = strings.errorRetryable,
                            value = if (definition.retryable) strings.retryableYes else strings.retryableNo,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                    }
                }
            }
            com.haoze.diting.composeshared.ComposeSectionBlock(
                title = strings.errorAction,
                colors = colors,
                textScale = textScale,
                styles = styles,
            ) {
                ComposeCard(colors = colors) {
                    com.haoze.diting.composeshared.ComposeText(
                        text = definition.action(state.zh),
                        modifier = Modifier.padding(16.dp),
                        style = styles.body(textScale, colors.onSurface),
                    )
                }
            }
            ComposeSectionHeader(
                title = strings.errorActions,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    if (index == 0) {
                        ComposeListRow(
                            title = strings.copyCode,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = ComposeGlyphs.COPY,
                            leadingIconSize = 20f,
                            onClick = { onCopyCode(definition.code) },
                            onPressedChange = onPressedChange,
                        )
                    } else {
                        ComposeListRow(
                            title = strings.menuExportReport,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = ComposeGlyphs.SEND,
                            leadingIconSize = 20f,
                            onClick = { onExportReport(definition.code) },
                            onPressedChange = onPressedChange,
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        com.haoze.diting.composeshared.ComposeTopBar(
            title = definition.code,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(androidx.compose.ui.Alignment.TopCenter),
            showBack = true,
            onBack = onBack,
        )
    }
}
