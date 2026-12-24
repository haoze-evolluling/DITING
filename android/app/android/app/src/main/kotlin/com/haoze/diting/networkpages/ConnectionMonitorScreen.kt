package com.haoze.diting.networkpages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSegmentedControl
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import java.util.Locale

internal enum class ConnectionMonitorTab { LIVE, INSIGHTS }

internal data class ConnectionMonitorActions(
    val onBack: () -> Unit,
    val onRefresh: () -> Unit,
)

@Composable
internal fun ConnectionMonitorScreen(
    state: ConnectionMonitorUiState,
    view: FlowViewState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ConnectionMonitorActions,
    initialTab: ConnectionMonitorTab = ConnectionMonitorTab.LIVE,
) {
    var tab by remember { mutableStateOf(initialTab) }
    ProvideFontScale(fontScale = 1f) {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(top = state.listTopPadding.dp),
            ) {
                ComposeSegmentedControl(
                    segments = listOf(
                        ConnectionMonitorTab.LIVE to state.strings.liveTab,
                        ConnectionMonitorTab.INSIGHTS to state.strings.insightsTab,
                    ),
                    value = tab,
                    onChanged = { tab = it },
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 4.dp),
                )
                val scrollState = rememberScrollState()
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(top = 8.dp),
                ) {
                    when (tab) {
                        ConnectionMonitorTab.LIVE -> FlowConnectionsView(
                            state = state,
                            rows = view.rows,
                            colors = colors,
                            styles = styles,
                        )
                        ConnectionMonitorTab.INSIGHTS -> AppInsightsView(
                            state = state,
                            rows = view.rows,
                            colors = colors,
                            styles = styles,
                        )
                    }
                    Spacer(Modifier.height(state.bottomInset.dp))
                }
            }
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
                        glyph = ComposeGlyphs.REFRESH,
                        iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        tooltip = state.strings.refresh,
                        onClick = actions.onRefresh,
                    )
                },
            )
        }
    }
}

@Composable
private fun FlowConnectionsView(
    state: ConnectionMonitorUiState,
    rows: List<FlowRow>,
    colors: ComposeColors,
    styles: ComposeTextStyles,
) {
    val groups = LinkedHashMap<String, MutableList<FlowRow>>()
    for (row in rows) {
        groups.getOrPut(row.appLabel) { mutableListOf() }.add(row)
    }
    if (groups.isEmpty()) return
    val apps = groups.keys.toList()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 720.dp
        if (!wide) {
            Column(Modifier.fillMaxWidth()) {
                for ((app, appRows) in groups) {
                    FlowGroupSection(state, app, appRows, colors, styles)
                }
            }
            return@BoxWithConstraints
        }
        var selectedApp by remember { mutableStateOf<String?>(null) }
        val selected = selectedApp?.takeIf { groups.containsKey(it) } ?: apps.first()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Box(Modifier.width(280.dp)) {
                Column(Modifier.fillMaxWidth()) {
                    ComposeSectionHeader(
                        title = state.strings.appsSection,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                    )
                    Box(Modifier.fillMaxWidth().padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
                        ComposeCardList(count = apps.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            val app = apps[index]
                            ComposeListRow(
                                title = app,
                                colors = colors,
                                textScale = state.textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingGlyph = ComposeGlyphs.LIST,
                                onClick = { selectedApp = app },
                                onPressedChange = onPressedChange,
                                trailing = if (app == selected) {
                                    {
                                        TablerIcon(
                                            glyph = ComposeGlyphs.CIRCLE_CHECK,
                                            size = ComposeTokens.LIST_ROW_ICON_SIZE,
                                            color = colors.onSurfaceVariant,
                                            styles = styles,
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) {
                FlowGroupSection(state, selected, groups[selected].orEmpty(), colors, styles)
            }
        }
    }
}

@Composable
private fun FlowGroupSection(
    state: ConnectionMonitorUiState,
    title: String,
    rows: List<FlowRow>,
    colors: ComposeColors,
    styles: ComposeTextStyles,
) {
    Column(Modifier.fillMaxWidth()) {
        ComposeSectionHeader(
            title = title,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        Box(Modifier.fillMaxWidth().padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
            ComposeCardList(count = rows.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                val row = rows[index]
                val blocked = row.status == "failed"
                val color = if (blocked) colors.error else colors.success
                ComposeListRow(
                    title = row.hostLabel,
                    subtitle = "${row.protocol.uppercase(Locale.ROOT)} ${row.dstIp}:${row.dstPort} · " +
                        "↑${formatFlowBytes(row.upBytes)} ↓${formatFlowBytes(row.downBytes)}",
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    leadingGlyph = if (blocked) ComposeGlyphs.BAN else ComposeGlyphs.CIRCLE_CHECK,
                    leadingColor = color,
                    onPressedChange = onPressedChange,
                    trailing = {
                        val label = statusLabel(state, row.status)
                        val offset = if (label.any { it.code >= 0x2E80 }) {
                            (-1f * state.textScale).dp
                        } else {
                            0.dp
                        }
                        ComposeText(
                            text = label,
                            modifier = Modifier.offset(y = offset),
                            style = styles.caption(state.textScale, color),
                            maxLines = 1,
                            lineHeight = ComposeTokens.CAPTION_LEADING * state.textScale,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun AppInsightsView(
    state: ConnectionMonitorUiState,
    rows: List<FlowRow>,
    colors: ComposeColors,
    styles: ComposeTextStyles,
) {
    val reports = remember(rows) { buildAppReports(rows) }
    if (reports.isEmpty()) return
    val map = remember(rows) { buildConnectionMap(rows) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 720.dp
        if (!wide) {
            Column(Modifier.fillMaxWidth()) {
                ReportsSection(state, reports, null, null, colors, styles)
                for (group in map) {
                    DomainGroupSection(state, group, colors, styles)
                }
            }
            return@BoxWithConstraints
        }
        var selected by remember { mutableStateOf<Int?>(null) }
        val selectedIndex = selected?.takeIf { it < reports.size } ?: 0
        val selectedLabel = reports[selectedIndex].appLabel
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Box(Modifier.width(320.dp)) {
                ReportsSection(
                    state = state,
                    reports = reports,
                    selected = selectedIndex,
                    onSelect = { selected = it },
                    colors = colors,
                    styles = styles,
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) {
                Column(Modifier.fillMaxWidth()) {
                    for (group in map) {
                        if (group.appLabel == selectedLabel) {
                            DomainGroupSection(state, group, colors, styles)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportsSection(
    state: ConnectionMonitorUiState,
    reports: List<AppReport>,
    selected: Int?,
    onSelect: ((Int) -> Unit)?,
    colors: ComposeColors,
    styles: ComposeTextStyles,
) {
    Column(Modifier.fillMaxWidth()) {
        ComposeSectionHeader(
            title = state.strings.reports,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        Box(Modifier.fillMaxWidth().padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
            ComposeCardList(count = reports.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                val report = reports[index]
                val color = if (report.hasBlocked) colors.error else colors.success
                val isSelected = selected == index
                ComposeListRow(
                    title = report.appLabel,
                    subtitle = state.strings.stat(
                        report.connectionCount,
                        report.blockedCount,
                        formatFlowBytes(report.totalBytes),
                    ),
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    leadingGlyph = ComposeGlyphs.LIST,
                    leadingColor = color,
                    onClick = onSelect?.let { callback -> { callback(index) } },
                    onPressedChange = onPressedChange,
                    trailing = when {
                        isSelected -> {
                            {
                                TablerIcon(
                                    glyph = ComposeGlyphs.CIRCLE_CHECK,
                                    size = ComposeTokens.LIST_ROW_ICON_SIZE,
                                    color = colors.onSurfaceVariant,
                                    styles = styles,
                                )
                            }
                        }
                        report.hasBlocked -> {
                            {
                                TablerIcon(
                                    glyph = ComposeGlyphs.BAN,
                                    size = ComposeTokens.LIST_ROW_ICON_SIZE,
                                    color = color,
                                    styles = styles,
                                )
                            }
                        }
                        else -> null
                    },
                )
            }
        }
    }
}

@Composable
private fun DomainGroupSection(
    state: ConnectionMonitorUiState,
    group: AppConnectionGroup,
    colors: ComposeColors,
    styles: ComposeTextStyles,
) {
    Column(Modifier.fillMaxWidth()) {
        ComposeSectionHeader(
            title = group.appLabel,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
        )
        Box(Modifier.fillMaxWidth().padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
            if (group.domains.isEmpty()) {
                ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    ComposeListRow(
                        title = state.strings.noDomains,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = ComposeGlyphs.LIST,
                        onPressedChange = onPressedChange,
                    )
                }
            } else {
                ComposeCardList(count = group.domains.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    val domain = group.domains[index]
                    val color = if (domain.blocked) colors.error else colors.success
                    ComposeListRow(
                        title = domain.domain,
                        subtitle = state.strings.stat(
                            domain.connectionCount,
                            domain.blockedCount,
                            formatFlowBytes(domain.totalBytes),
                        ),
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = if (domain.blocked) ComposeGlyphs.BAN else ComposeGlyphs.CIRCLE_CHECK,
                        leadingColor = color,
                        onPressedChange = onPressedChange,
                    )
                }
            }
        }
    }
}

private fun statusLabel(state: ConnectionMonitorUiState, status: String): String = when (status) {
    "failed" -> state.strings.statusFailed
    "closed" -> state.strings.statusClosed
    else -> state.strings.statusActive
}
