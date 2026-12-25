package com.haoze.diting.troubleshooting

import androidx.compose.foundation.background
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeChipRow
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeFilterPill
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeInlineNotice
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeNullStatus
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSectionNote
import com.haoze.diting.composeshared.ComposeStatItem
import com.haoze.diting.composeshared.ComposeStatStrip
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.TablerIcon

@Composable
internal fun TroubleshootingIssuesView(
    state: TroubleshootingUiState,
    styles: ComposeTextStyles,
    events: List<RuntimeEvent>?,
    level: IssueLevelFilter,
    module: String?,
    onLevelChanged: (IssueLevelFilter) -> Unit,
    onModuleChanged: (String?) -> Unit,
    status: RuntimeLogStatus?,
    busyStatus: Boolean,
    onRefreshStatus: () -> Unit,
    onToggleCapturing: (Boolean) -> Unit,
    onSetMode: (Boolean) -> Unit,
    health: DbHealthSnapshot?,
    onRefreshHealth: () -> Unit,
    onOpenCode: (String) -> Unit,
) {
    val colors = state.colors
    val textScale = state.textScale
    val strings = state.strings
    val capturing = status?.capturing ?: false
    val detailed = status?.detailed ?: false
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
            ComposeCard(colors = colors, padding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    if (index == 0) {
                        ComposeSwitchRow(
                            title = strings.recordLogs,
                            subtitle = switchSubtitle(state, status),
                            value = capturing,
                            onChanged = if (busyStatus) null else ({ value -> onToggleCapturing(value) }),
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = if (capturing) ComposeGlyphs.CIRCLE_CHECK else ComposeGlyphs.PLAYER_RECORD,
                            leadingIconSize = 20f,
                            contentPaddingEnd = 8f,
                            onPressedChange = onPressedChange,
                        )
                    } else {
                        ComposeSwitchRow(
                            title = strings.detailMode,
                            value = detailed,
                            onChanged = if (busyStatus) null else ({ value -> onSetMode(value) }),
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = ComposeGlyphs.ADJUSTMENTS,
                            leadingIconSize = 20f,
                            contentPaddingEnd = 8f,
                            onPressedChange = onPressedChange,
                        )
                    }
                }
            }
        }

        if (events == null) {
            Box(Modifier.padding(top = 48.dp)) {
                ComposeNullStatus(
                    label = strings.logsReading,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    illustration = ComposeEmptyIllustration.LOGS,
                )
            }
        } else if (events.isEmpty()) {
            Box(Modifier.padding(top = 48.dp)) {
                ComposeNullStatus(
                    label = strings.eventsEmpty,
                    description = strings.eventsEmptyBody,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    illustration = ComposeEmptyIllustration.LOGS,
                )
            }
        } else {
            val summary = RuntimeEventSummary(events)
            val modules = events.map { it.module }.toSet().sorted()
            val filtered = filterIssueEvents(events, level, module)
            Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
                ComposeCard(colors = colors) {
                    ComposeStatStrip(
                        stats = listOf(
                            ComposeStatItem(strings.eventsStatTotal, summary.count.toString()),
                            ComposeStatItem(
                                strings.eventsWarnPlus,
                                summary.warnOrAbove.toString(),
                                colors.warning,
                            ),
                            ComposeStatItem(
                                strings.eventsStatError,
                                summary.errors.toString(),
                                colors.error,
                            ),
                        ),
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                }
            }
            if (summary.hasAnomaly) {
                Box(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) {
                    ComposeInlineNotice(
                        message = strings.eventsAnomalyText(summary.anomalyCount),
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        backgroundColor = colors.errorContainer,
                        foregroundColor = colors.onErrorContainer,
                    )
                }
            }
            FilterPanel(
                state = state,
                styles = styles,
                level = level,
                onLevelChanged = onLevelChanged,
                modules = modules,
                module = module,
                onModuleChanged = onModuleChanged,
            )
            if (filtered.isEmpty()) {
                ComposeSectionHeader(
                    title = strings.eventsRecentTitle,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                NoMatchCard(
                    message = strings.eventsNoMatch,
                    detail = strings.eventsCountText(0),
                    state = state,
                    styles = styles,
                )
            } else {
                ComposeSectionHeader(
                    title = strings.eventsRecentTitle,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = filtered.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        val event = filtered[filtered.size - 1 - index]
                        EventRow(
                            state = state,
                            styles = styles,
                            event = event,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            onOpenCode = onOpenCode,
                        )
                    }
                }
                ComposeSectionNote(
                    text = strings.eventsCountText(filtered.size),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
            }
        }

        ComposeSectionHeader(
            title = strings.localDb,
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        ComposeSectionCard {
            ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                val healthy = health?.healthy ?: true
                ComposeListRow(
                    title = strings.writeStatus,
                    subtitle = healthSubtitle(state, health),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    leadingGlyph = if (healthy) ComposeGlyphs.CIRCLE_CHECK else ComposeGlyphs.ALERT_TRIANGLE,
                    leadingIconSize = 20f,
                    leadingColor = if (healthy) colors.onSurfaceVariant else colors.error,
                    onClick = onRefreshHealth,
                    onPressedChange = onPressedChange,
                )
            }
        }
        ComposeSectionNote(
            text = strings.captureWarning,
            colors = colors,
            textScale = textScale,
            styles = styles,
            glyph = ComposeGlyphs.ALERT_TRIANGLE,
            accent = colors.warning,
        )
        Spacer(Modifier.height(24.dp))
        Spacer(Modifier.height(state.bottomInset.dp))
    }
}

private fun switchSubtitle(state: TroubleshootingUiState, status: RuntimeLogStatus?): String {
    val strings = state.strings
    if (status == null) return strings.readingStatus
    if (status.capturing) return strings.recordingText(status.sizeLabel)
    return if (status.hasLogs) strings.stoppedWithLogsText(status.sizeLabel) else strings.stoppedNoLogs
}

private fun healthSubtitle(state: TroubleshootingUiState, health: DbHealthSnapshot?): String {
    val strings = state.strings
    if (health == null) return strings.readingHealth
    if (health.healthy) {
        if (!health.probeOk) return strings.healthy
        return strings.healthyDetailText(health.probeJournalMode, "busy ${health.probeBusyTimeoutMs}ms")
    }
    val cause = if (health.lastCause.isEmpty()) health.probeCause else health.lastCause
    val reason = if (cause.isEmpty()) "" else "（$cause）"
    val split = dropBreakdown(state, health.droppedByReason)
    return strings.droppedText(health.droppedRows, split, health.openFailures, reason)
}

private fun dropBreakdown(state: TroubleshootingUiState, byReason: Map<String, Int>): String {
    val strings = state.strings
    val labels = listOf(
        "overflow" to strings.overflow,
        "tableMissing" to strings.tableMissing,
        "noDatabase" to strings.noDatabase,
        "closed" to strings.closed,
    )
    val parts = labels.mapNotNull { (key, label) ->
        val count = byReason[key] ?: 0
        if (count > 0) "$label $count" else null
    }
    return if (parts.isEmpty()) "" else "（${parts.joinToString(" · ")}）"
}

@Composable
private fun FilterPanel(
    state: TroubleshootingUiState,
    styles: ComposeTextStyles,
    level: IssueLevelFilter,
    onLevelChanged: (IssueLevelFilter) -> Unit,
    modules: List<String>,
    module: String?,
    onModuleChanged: (String?) -> Unit,
) {
    val colors = state.colors
    val textScale = state.textScale
    val strings = state.strings
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 18.dp, end = 16.dp),
    ) {
        FilterCaption(strings.eventsLevel, colors, textScale, styles)
        Spacer(Modifier.height(8.dp))
        ComposeChipRow(colors = colors) {
            listOf(
                strings.eventsAll to IssueLevelFilter.ALL,
                strings.eventsWarnPlus to IssueLevelFilter.WARN_PLUS,
                strings.eventsErrorOnly to IssueLevelFilter.ERROR_ONLY,
            ).forEach { (label, value) ->
                ComposeFilterPill(
                    label = label,
                    selected = value == level,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onClick = if (value == level) null else ({ onLevelChanged(value) }),
                )
            }
        }
        if (modules.size > 1) {
            Spacer(Modifier.height(16.dp))
            FilterCaption(strings.eventsModule, colors, textScale, styles)
            Spacer(Modifier.height(8.dp))
            ComposeChipRow(colors = colors) {
                ComposeFilterPill(
                    label = strings.eventsModuleAll,
                    selected = module == null,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onClick = if (module == null) null else ({ onModuleChanged(null) }),
                )
                modules.forEach { item ->
                    ComposeFilterPill(
                        label = item,
                        selected = module == item,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        onClick = if (module == item) null else ({ onModuleChanged(item) }),
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterCaption(
    label: String,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    ComposeText(
        text = label,
        style = styles.supporting(textScale, colors.onSurfaceVariant).copy(fontWeight = FontWeight(600)),
    )
}

@Composable
private fun NoMatchCard(
    message: String,
    detail: String?,
    state: TroubleshootingUiState,
    styles: ComposeTextStyles,
) {
    val colors = state.colors
    val textScale = state.textScale
    Box(Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp)) {
        ComposeCard(
            colors = colors,
            padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 22.dp),
        ) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                ) {
                    TablerIcon(
                        glyph = ComposeGlyphs.FILTER,
                        size = 18f,
                        color = colors.onSurfaceVariant,
                        styles = styles,
                    )
                    ComposeText(
                        text = message,
                        style = styles.supporting(textScale, colors.onSurfaceVariant),
                    )
                }
                if (detail != null) {
                    Spacer(Modifier.height(6.dp))
                    ComposeText(
                        text = detail,
                        style = styles.supporting(textScale, colors.onSurfaceVariant),
                    )
                }
            }
        }
    }
}

@Composable
private fun EventRow(
    state: TroubleshootingUiState,
    styles: ComposeTextStyles,
    event: RuntimeEvent,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onOpenCode: (String) -> Unit,
) {
    val colors = state.colors
    val textScale = state.textScale
    val strings = state.strings
    val definition = issueErrorDefinition(event)
    val glyph = when {
        event.isError -> ComposeGlyphs.ALERT_CIRCLE
        event.isWarnOrAbove -> ComposeGlyphs.ALERT_TRIANGLE
        else -> ComposeGlyphs.INFO_CIRCLE
    }
    val color = when {
        event.isError -> colors.error
        event.isWarnOrAbove -> colors.warning
        else -> colors.onSurfaceVariant
    }
    val timeText = if (event.timeText.length >= 19) event.timeText.substring(11, 19) else event.timeText
    val subtitle = if (definition == null) {
        if (event.detail.isEmpty()) event.code else "${event.code}  ${event.detail}"
    } else {
        "${definition.code} · ${definition.title(state.zh)}"
    }
    ComposeListRow(
        title = "",
        colors = colors,
        textScale = textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        leadingGlyph = glyph,
        leadingIconSize = 18f,
        leadingColor = color,
        titleContent = {
            ComposeText(
                text = "${event.levelName} · ${event.module}",
                style = styles.supporting(
                    textScale,
                    if (event.isWarnOrAbove) color else colors.onSurfaceVariant,
                ).copy(fontWeight = if (event.isWarnOrAbove) FontWeight(600) else null),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        subtitleContent = {
            ComposeText(
                text = subtitle,
                style = styles.supporting(textScale, colors.onSurfaceVariant),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
            ) {
                ComposeText(
                    text = timeText,
                    style = styles.micro(textScale, colors.onSurfaceVariant).copy(
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )
                if (definition != null) {
                    TablerIcon(
                        glyph = ComposeGlyphs.CHEVRON_RIGHT,
                        size = 16f,
                        color = colors.onSurfaceVariant,
                        styles = styles,
                    )
                }
            }
        },
        onClick = if (definition == null) null else ({ onOpenCode(definition.code) }),
        onPressedChange = onPressedChange,
    )
}
