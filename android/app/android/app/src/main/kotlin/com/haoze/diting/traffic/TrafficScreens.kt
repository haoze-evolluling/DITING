package com.haoze.diting.traffic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeAppIcon
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeChipRow
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeFilterPill
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeKeyValueRow
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeNullStatus
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposeSearchField
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSectionNote
import com.haoze.diting.composeshared.ComposeSegmentedControl
import com.haoze.diting.composeshared.ComposeSheet
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.composeshared.rememberAppIcon
import com.haoze.diting.rootpages.RootErrorCard
import com.haoze.diting.rootpages.RootLoading
import com.haoze.diting.rootpages.RootPageScaffold
import com.haoze.diting.rootpages.RootScrollColumn
import com.haoze.diting.rootpages.RootSectionButtonGroup
import com.haoze.diting.rootpages.RootSectionIconButton
import com.haoze.diting.rootpages.arrObj
import com.haoze.diting.rootpages.bool
import com.haoze.diting.rootpages.float
import com.haoze.diting.rootpages.int
import com.haoze.diting.rootpages.obj
import com.haoze.diting.rootpages.optStr
import com.haoze.diting.rootpages.str
import com.haoze.diting.rootpages.strings

internal data class TrafficActions(
    val onBack: () -> Unit,
    val onAction: (String, Map<String, Any?>) -> Unit,
    val onOpenSubpage: (String) -> Unit,
    val onSelectDock: (String) -> Unit,
)

@Composable
internal fun TrafficScreen(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: TrafficActions,
    modifier: Modifier = Modifier,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    val strings = payload.strings()
    val screen = payload.str("screen", "main")
    var searchActive by remember(screen) { mutableStateOf(false) }
    var query by remember(screen, payload.str("search")) { mutableStateOf(payload.str("search")) }
    var detailIndex by remember(screen) { mutableStateOf<Int?>(null) }
    val rows = payload.arrObj("rows")
    val selectedRow = detailIndex?.let { rows.getOrNull(it) }
    val title = payload.str("title", strings["trafficTitle"] ?: "")

    androidx.activity.compose.BackHandler(enabled = searchActive && detailIndex == null) {
        searchActive = false
        query = ""
        actions.onAction("setQuery", mapOf("value" to ""))
    }

    RootPageScaffold(
        chrome = chrome,
        title = title,
        styles = styles,
        modifier = modifier,
        onBack = {
            if (searchActive) {
                searchActive = false
                query = ""
                actions.onAction("setQuery", mapOf("value" to ""))
            } else {
                actions.onBack()
            }
        },
        onTitleClick = if (screen == "main") {
            { actions.onOpenSubpage("total") }
        } else null,
        titleTextStyle = if (screen == "main") styles.cardTitle(textScale, colors.onSurface) else null,
        topBar = if (screen == "all" && searchActive) {
            {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = (chrome.topInset + 14f).dp)
                        .padding(horizontal = 16.dp),
                ) {
                    ComposeSearchField(
                        value = query,
                        hint = strings["trafficSearchPlaceholder"] ?: "",
                        clearTooltip = "",
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        onValueChange = { value ->
                            query = value
                            actions.onAction("setQuery", mapOf("value" to value.trim()))
                        },
                        height = 44f,
                    )
                }
            }
        } else {
            null
        },
        actions = {
            if (screen == "all") {
                TonalIconButton(
                    glyph = ComposeGlyphs.SEARCH,
                    iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    tooltip = null,
                    onClick = { searchActive = true },
                )
            }
            if (screen != "main") {
                val hideSystem = payload.bool("hideSystemApps")
                ComposePopupMenuBox(
                    items = listOf(
                        ComposeMenuItem(
                            label = strings["trafficHideSystemApps"] ?: "",
                            checked = hideSystem,
                            onPressed = {
                                actions.onAction("setHideSystem", mapOf("value" to !hideSystem))
                            },
                        ),
                    ),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                ) { open ->
                    TonalIconButton(
                        glyph = ComposeGlyphs.DOTS,
                        iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        tooltip = null,
                        onClick = open,
                    )
                }
            }
        },
    ) {
        val hasData = payload.bool("hasData")
        if (!hasData) {
            val error = payload.optStr("error")
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(top = chrome.listTopPadding.dp),
            ) {
                if (error != null) {
                    RootErrorCard(
                        message = error,
                        colors = colors,
                        styles = styles,
                        textScale = textScale,
                        onRetry = { actions.onAction("refresh", emptyMap()) },
                        retryLabel = strings["trafficLoadFailed"],
                    )
                } else {
                    RootLoading(colors)
                }
            }
        } else {
            when (screen) {
                "total" -> TrafficTotalContent(
                    chrome, payload, styles, actions,
                    onRow = { detailIndex = it },
                )
                "all" -> TrafficAllContent(
                    chrome, payload, styles, actions,
                    onRow = { detailIndex = it },
                )
                else -> TrafficMainContent(
                    chrome, payload, styles, actions,
                    onRow = { detailIndex = it },
                )
            }
        }

        if (selectedRow != null) {
            ComposeSheet(
                onDismiss = { detailIndex = null },
                colors = colors,
                textScale = textScale,
                styles = styles,
                title = selectedRow.str("name"),
                topInset = chrome.topInset,
            ) {
                RowDetailSheet(
                    row = selectedRow,
                    chrome = chrome,
                    styles = styles,
                    strings = strings,
                )
            }
        }
    }
}

@Composable
private fun TrafficMainContent(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: TrafficActions,
    onRow: (Int) -> Unit,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    val strings = payload.strings()
    val rows = payload.arrObj("rows")
    RootScrollColumn(chrome) {
        Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
            val periods = payload.arrObj("periods")
            ComposeSegmentedControl(
                segments = periods.map { it.str("id") to it.str("label") },
                value = payload.str("period", "day"),
                onChanged = { id -> actions.onAction("selectPeriod", mapOf("period" to id)) },
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
        }
        Box(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) {
            SummaryCard(
                summary = payload.obj("summary"),
                chrome = chrome,
                styles = styles,
                strings = strings,
                actions = actions,
            )
        }
        if (rows.isEmpty()) {
            Box(Modifier.padding(start = 16.dp, top = 24.dp, end = 16.dp)) {
                ComposeNullStatus(
                    label = payload.str("emptyLabel"),
                    description = payload.str("emptyDescription").ifEmpty { null },
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    illustration = ComposeEmptyIllustration.DATA,
                )
            }
        } else {
            ComposeSectionHeader(
                title = strings["trafficAppsSection"] ?: "",
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            AppRowsCard(
                rows = rows,
                chrome = chrome,
                styles = styles,
                onClickRow = onRow,
                allCount = payload.int("allCount"),
                onAllClick = { actions.onOpenSubpage("all") },
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun TrafficTotalContent(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: TrafficActions,
    onRow: (Int) -> Unit,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    val strings = payload.strings()
    val total = payload.obj("total")
    val rows = payload.arrObj("rows")
    RootScrollColumn(chrome) {
        Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
            ComposeCard(
                colors = colors,
                modifier = Modifier.fillMaxWidth(),
                padding = PaddingValues(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            ComposeText(
                                text = strings["trafficAllHistory"] ?: "",
                                style = styles.cardTitle(textScale, colors.onSurface),
                            )
                            ComposeText(
                                text = strings["trafficRangeAllHistory"] ?: "",
                                style = styles.caption(textScale, colors.onSurfaceVariant),
                            )
                        }
                        ComposeText(
                            text = total.str("appCountText"),
                            style = styles.caption(textScale, colors.onSurfaceVariant),
                        )
                    }
                    SummaryFigures(
                        value = total.str("value"),
                        unit = total.str("unit"),
                        downText = total.str("downText"),
                        upText = total.str("upText"),
                        percent = 0,
                        showRing = false,
                        chrome = chrome,
                        styles = styles,
                        strings = strings,
                    )
                    SummarySplit(
                        downText = total.str("downText"),
                        upText = total.str("upText"),
                        chrome = chrome,
                        styles = styles,
                        strings = strings,
                    )
                }
            }
        }
        if (rows.isEmpty()) {
            Box(Modifier.padding(start = 16.dp, top = 24.dp, end = 16.dp)) {
                ComposeNullStatus(
                    label = payload.str("emptyLabel"),
                    description = payload.str("emptyDescription").ifEmpty { null },
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    illustration = ComposeEmptyIllustration.DATA,
                )
            }
        } else {
            ComposeSectionHeader(
                title = strings["trafficAppsSection"] ?: "",
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            AppRowsCard(rows = rows, chrome = chrome, styles = styles, onClickRow = onRow)
            ComposeSectionNote(
                text = payload.str("footer"),
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = ComposeGlyphs.INFO_CIRCLE,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun TrafficAllContent(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: TrafficActions,
    onRow: (Int) -> Unit,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    val strings = payload.strings()
    val rows = payload.arrObj("rows")
    val sort = payload.str("sort", "total")
    val sortOptions = listOf(
        "total" to (strings["trafficSortTotal"] ?: ""),
        "download" to (strings["trafficSortDownload"] ?: ""),
        "upload" to (strings["trafficSortUpload"] ?: ""),
    )
    RootScrollColumn(chrome) {
        Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 12.dp)) {
            ComposeChipRow(colors = colors) {
                for ((id, label) in sortOptions) {
                    ComposeFilterPill(
                        label = label,
                        selected = sort == id,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        onClick = { actions.onAction("setSort", mapOf("value" to id)) },
                    )
                }
            }
        }
        if (rows.isEmpty()) {
            Box(Modifier.padding(start = 16.dp, top = 24.dp, end = 16.dp)) {
                ComposeNullStatus(
                    label = payload.str("emptyLabel"),
                    description = payload.str("emptyDescription").ifEmpty { null },
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    illustration = ComposeEmptyIllustration.DATA,
                )
            }
        } else {
            AppRowsCard(rows = rows, chrome = chrome, styles = styles, onClickRow = onRow)
            ComposeSectionNote(
                text = payload.str("footer"),
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = ComposeGlyphs.INFO_CIRCLE,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AppRowsCard(
    rows: List<Map<String, Any?>>,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    onClickRow: (Int) -> Unit,
    allCount: Int? = null,
    onAllClick: (() -> Unit)? = null,
) {
    val colors = chrome.colors
    val count = rows.size + if (allCount == null) 0 else 1
    Box(Modifier.padding(horizontal = 16.dp)) {
        ComposeCardList(count = count, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
            if (index == rows.size && allCount != null) {
                ComposeListRow(
                    title = "",
                    colors = colors,
                    textScale = chrome.textScale,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    onPressedChange = onPressedChange,
                    onClick = onAllClick,
                    titleContent = {
                        ComposeText(
                            text = "查看全部应用",
                            style = styles.rowTitle(chrome.textScale, colors.onSurface),
                            maxLines = 1,
                        )
                    },
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ComposeText(
                                text = "$allCount",
                                style = styles.numeric(chrome.textScale, colors.onSurface),
                            )
                            TablerIcon(
                                glyph = ComposeGlyphs.CHEVRON_RIGHT,
                                size = 18f,
                                color = colors.onSurfaceVariant,
                                styles = styles,
                            )
                        }
                    },
                )
            } else {
                TrafficAppRow(
                    row = rows[index],
                    chrome = chrome,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    onPressedChange = onPressedChange,
                    onClick = { onClickRow(index) },
                )
            }
        }
    }
}

@Composable
private fun TrafficAppRow(
    row: Map<String, Any?>,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    val context = LocalContext.current
    val icon = rememberAppIcon(row.str("packageName"), context)
    ComposeListRow(
        title = "",
        colors = colors,
        textScale = textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        onPressedChange = onPressedChange,
        onClick = onClick,
        leadingContent = {
            ComposeAppIcon(icon = icon, colors = colors, styles = styles)
        },
        leadingSlotWidth = ComposeTokens.APP_ICON_TILE_SIZE,
        leadingColor = colors.onSurfaceVariant,
        titleContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ComposeText(
                    text = row.str("name"),
                    modifier = Modifier.weight(1f),
                    style = styles.rowTitle(textScale, colors.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                ComposeText(
                    text = row.str("totalText"),
                    style = styles.rowTitle(textScale, colors.onSurface).copy(
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )
            }
        },
        subtitleContent = {
            Box(Modifier.padding(top = 7.dp)) {
                ShareBar(share = row.float("share"), colors = colors)
            }
        },
    )
}

@Composable
internal fun ShareBar(share: Float, colors: ComposeColors) {
    val clamped = share.coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(colors.onSurface.copy(alpha = 0.08f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(clamped)
                .height(4.dp)
                .background(colors.primary),
        )
    }
}

@Composable
private fun SummaryCard(
    summary: Map<String, Any?>,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    strings: Map<String, String>,
    actions: TrafficActions,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    ComposeCard(
        colors = colors,
        modifier = Modifier.fillMaxWidth(),
        padding = PaddingValues(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    ComposeText(
                        text = summary.str("title"),
                        style = styles.cardTitle(textScale, colors.onSurface),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ComposeText(
                        text = summary.str("subtitle"),
                        style = styles.caption(textScale, colors.onSurfaceVariant),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RootSectionButtonGroup(colors = colors, styles = styles) {
                    RootSectionIconButton(
                        glyph = ComposeGlyphs.CHEVRON_LEFT,
                        colors = colors,
                        styles = styles,
                        onClick = { actions.onAction("showOlder", emptyMap()) },
                    )
                    RootSectionIconButton(
                        glyph = ComposeGlyphs.CHEVRON_RIGHT,
                        colors = colors,
                        styles = styles,
                        onClick = if (summary.bool("hasNewer")) {
                            { actions.onAction("showNewer", emptyMap()) }
                        } else null,
                    )
                }
            }
            SummaryFigures(
                value = summary.str("value"),
                unit = summary.str("unit"),
                downText = summary.str("downText"),
                upText = summary.str("upText"),
                percent = summary.int("percent"),
                showRing = true,
                chrome = chrome,
                styles = styles,
                strings = strings,
            )
            TrafficChart(
                summary = summary,
                chrome = chrome,
                styles = styles,
                strings = strings,
                onSelect = { index ->
                    actions.onAction("selectBar", mapOf("index" to index))
                },
            )
            SummarySplit(
                downText = summary.str("downText"),
                upText = summary.str("upText"),
                chrome = chrome,
                styles = styles,
                strings = strings,
            )
        }
    }
}

@Composable
private fun SummaryFigures(
    value: String,
    unit: String,
    downText: String,
    upText: String,
    percent: Int,
    showRing: Boolean,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    strings: Map<String, String>,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                ComposeText(
                    text = value,
                    style = styles.metricLarge(textScale, colors.onSurface),
                    maxLines = 1,
                )
                if (unit.isNotEmpty()) {
                    Spacer(Modifier.width(3.dp))
                    ComposeText(
                        text = unit,
                        style = styles.metricUnit(textScale, colors.onSurfaceVariant),
                        maxLines = 1,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TablerIcon(
                        glyph = ComposeGlyphs.ARROW_DOWN,
                        size = 14f,
                        color = colors.onSurfaceVariant,
                        styles = styles,
                    )
                    ComposeText(text = downText, style = styles.numeric(textScale, colors.onSurface))
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TablerIcon(
                        glyph = ComposeGlyphs.ARROW_UP,
                        size = 14f,
                        color = colors.onSurfaceVariant,
                        styles = styles,
                    )
                    ComposeText(text = upText, style = styles.numeric(textScale, colors.onSurface))
                }
            }
        }
        if (showRing) {
            TrafficRing(percent = percent, chrome = chrome, styles = styles)
        }
    }
}

@Composable
private fun TrafficRing(
    percent: Int,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
) {
    val colors = chrome.colors
    val series2 = colors.primary.copy(alpha = 0.45f).compositeOverSrgb(colors.card)
    val share = (percent / 100f).coerceIn(0f, 1f)
    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(64.dp)) {
            val stroke = 7f * density
            val radius = (size.minDimension - stroke) / 2f
            val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
            val paintStyle = Stroke(width = stroke, cap = StrokeCap.Round)
            drawCircle(
                color = if (share >= 1f) colors.primary else series2,
                radius = radius,
                center = center,
                style = paintStyle,
            )
            if (share > 0f && share < 1f) {
                val capDeg = stroke / 2f / radius * 180f / Math.PI.toFloat()
                drawArc(
                    color = colors.primary,
                    startAngle = capDeg - 90f,
                    sweepAngle = Math.max(0.001f, 360f * share - 2f * capDeg),
                    useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(center.x - radius, center.y - radius),
                    size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f),
                    style = paintStyle,
                )
            }
        }
        ComposeText(
            text = "$percent%",
            style = styles.badge(chrome.textScale, colors.onSurface),
        )
    }
}

private fun Color.compositeOverSrgb(background: Color): Color {
    val fg = alpha
    return Color(
        red = red * fg + background.red * (1f - fg),
        green = green * fg + background.green * (1f - fg),
        blue = blue * fg + background.blue * (1f - fg),
        alpha = 1f,
    )
}

@Composable
private fun TrafficChart(
    summary: Map<String, Any?>,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    strings: Map<String, String>,
    onSelect: (Int) -> Unit,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    val points = summary.arrObj("points")
    val selected = summary["selected"]?.let { (it as? Number)?.toInt() }
    if (summary.bool("hourlyMissing")) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(132.dp),
            contentAlignment = Alignment.Center,
        ) {
            ComposeText(
                text = strings["trafficNoHourlyData"] ?: "",
                style = styles.caption(textScale, colors.onSurfaceVariant),
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    val peak = points.fold(0) { max, point -> maxOf(max, point.int("total")) }
    val period = summary.str("period", "day")
    val spacing = if (period == "week") 14f else 3f
    val series2 = colors.primary.copy(alpha = 0.45f).compositeOverSrgb(colors.card)
    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ComposeText(
                text = summary.str("peakText"),
                style = styles.caption(textScale, colors.onSurfaceVariant),
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(colors.onSurface.copy(alpha = 0.12f)),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .height(132.dp),
            horizontalArrangement = Arrangement.spacedBy(spacing.dp),
        ) {
            points.forEachIndexed { index, point ->
                val total = point.int("total")
                val down = point.int("down")
                val totalHeight = if (total == 0 || peak == 0) 0f else maxOf(3f, 132f * total / peak)
                val downHeight = if (down == 0 || total == 0) 0f else minOf(totalHeight, maxOf(2f, totalHeight * down / total))
                val upHeight = totalHeight - downHeight
                val alpha = if (selected == null || selected == index) 1f else 0.35f
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .then(
                            if (total == 0) Modifier else Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelect(if (selected == index) -1 else index) },
                            ),
                        ),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        Modifier
                            .widthIn(max = 28.dp)
                            .fillMaxWidth()
                            .height(totalHeight.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            if (upHeight > 0f) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(upHeight.dp)
                                        .background(series2.copy(alpha = alpha)),
                                )
                            }
                            if (downHeight > 0f) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(downHeight.dp)
                                        .background(colors.primary.copy(alpha = alpha)),
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.dp),
        ) {
            for (point in points) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ComposeText(
                        text = point.str("axis"),
                        style = styles.caption(textScale, colors.onSurfaceVariant),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun SummarySplit(
    downText: String,
    upText: String,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    strings: Map<String, String>,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    val series2 = colors.primary.copy(alpha = 0.45f).compositeOverSrgb(colors.card)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for ((label, bytes, color) in listOf(
            Triple(strings["speedDownload"] ?: "", downText, colors.primary),
            Triple(strings["speedUpload"] ?: "", upText, series2),
        )) {
            ComposeCard(
                colors = colors,
                modifier = Modifier.weight(1f),
                padding = PaddingValues(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(color),
                        )
                        ComposeText(
                            text = label,
                            style = styles.caption(textScale, colors.onSurfaceVariant),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    ComposeText(
                        text = bytes,
                        style = styles.metricSmall(textScale, colors.onSurface),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

