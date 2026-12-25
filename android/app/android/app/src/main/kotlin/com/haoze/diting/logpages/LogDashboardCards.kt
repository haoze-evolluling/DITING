package com.haoze.diting.logpages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeDashboardBlock
import com.haoze.diting.composeshared.ComposeDashboardCard
import com.haoze.diting.composeshared.ComposeDashboardChip
import com.haoze.diting.composeshared.ComposeDashboardChipTone
import com.haoze.diting.composeshared.ComposeDashboardDonut
import com.haoze.diting.composeshared.ComposeDashboardHeader
import com.haoze.diting.composeshared.ComposeDashboardIconButton
import com.haoze.diting.composeshared.ComposeDashboardLegendRow
import com.haoze.diting.composeshared.ComposeDashboardLogListCard
import com.haoze.diting.composeshared.ComposeDashboardMetricQuadCard
import com.haoze.diting.composeshared.ComposeDashboardProportionBar
import com.haoze.diting.composeshared.ComposeDashboardRateRow
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeLegendItem
import com.haoze.diting.composeshared.ComposeLogRow
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeMetricCell
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposeProportionSegment
import com.haoze.diting.composeshared.ComposeRateRowItem
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTonalButton
import com.haoze.diting.composeshared.LocalComposeRaisedColor
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.resolveRole

private val LOG_CARD_PADDING = PaddingValues(horizontal = 20.dp, vertical = 18.dp)

internal typealias LogCardAction = (String, Map<String, Any?>) -> Unit

internal fun ComposeColors.role(token: String?, fallback: Color = onSurface): Color =
    resolveRole(token, fallback)

@Composable
internal fun LogHeroBlock(
    title: String,
    description: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 4.dp),
) {
    Column(
        modifier.padding(padding),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ComposeText(
            text = title,
            style = styles.sectionTitle(textScale, colors.onSurface),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        ComposeText(
            text = description,
            style = styles.body(textScale, colors.onSurfaceVariant),
        )
    }
}

@Composable
internal fun LogDashboardCardView(
    card: LogCardData,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    detailTooltip: String,
    interactive: Boolean,
    editBar: (@Composable () -> Unit)? = null,
    onAction: LogCardAction,
) {
    when (card) {
        is LogHeroCardData -> {
            if (editBar == null) {
                LogHeroBlock(
                    title = card.title,
                    description = card.description,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                ComposeDashboardCard(
                    colors = colors,
                    padding = LOG_CARD_PADDING,
                    editBar = editBar,
                ) {
                    LogHeroBlock(
                        title = card.title,
                        description = card.description,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        padding = PaddingValues(0.dp),
                    )
                }
            }
        }
        is LogStatsCardData -> LogStatsCardView(card, colors, styles, textScale, interactive, editBar, onAction)
        is LogTrafficMonitorCardData -> LogTrafficMonitorCardView(card, colors, styles, textScale, detailTooltip, interactive, editBar, onAction)
        is LogMetricQuadCardData -> ComposeDashboardMetricQuadCard(
            glyph = card.glyph,
            title = card.title,
            cells = card.cells.map {
                ComposeMetricCell(it.label, it.value, colors.role(it.color))
            },
            colors = colors,
            textScale = textScale,
            styles = styles,
            editBar = editBar,
        )
        is LogPrivacyCardData -> ComposeDashboardCard(
            colors = colors,
            padding = LOG_CARD_PADDING,
            editBar = editBar,
        ) {
            Column(Modifier.fillMaxWidth()) {
                ComposeDashboardHeader(
                    title = card.title,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    glyph = ComposeGlyphs.LOCK,
                    trailing = {
                        ComposeDashboardChip(
                            label = card.chip,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                    },
                )
                Spacer(Modifier.height((12 * textScale).dp))
                ComposeText(
                    text = card.body,
                    style = styles.body(textScale, colors.onSurfaceVariant),
                )
            }
        }
        is LogPerfCardData -> LogPerfCardView(card, colors, styles, textScale, editBar)
        is LogAiCardData -> LogAiCardView(card, colors, styles, textScale, interactive, editBar, onAction)
        is LogTrafficStructureCardData -> LogTrafficStructureCardView(card, colors, styles, textScale, editBar)
        is LogListCardData -> ComposeDashboardLogListCard(
            glyph = card.glyph,
            title = card.title,
            rows = card.rows.map { row ->
                ComposeLogRow(
                    title = row.title,
                    subtitle = row.subtitle,
                    tag = row.tag,
                    tagColor = row.tagColor?.let { colors.role(it) },
                )
            },
            emptyText = card.emptyText,
            colors = colors,
            textScale = textScale,
            styles = styles,
            editBar = editBar,
            onDetail = if (interactive && card.detailRoute.isNotEmpty()) {
                { openLogDetailRoute(card.detailRoute, onAction) }
            } else {
                null
            },
            detailTooltip = detailTooltip,
        )
    }
}

private fun openLogDetailRoute(route: String, onAction: LogCardAction) {
    when (route) {
        "traffic" -> onAction("openLogsRoute", mapOf("route" to "/standalone/traffic"))
        "requests" -> onAction("openLogsRoute", mapOf("route" to "/requests"))
        "logsCache" -> onAction("openLogSubpage", mapOf("screen" to "cache"))
        "logsRace" -> onAction("openLogSubpage", mapOf("screen" to "race"))
        "logsBootstrap" -> onAction("openLogSubpage", mapOf("screen" to "bootstrap"))
        "logsSubscriptionStats" -> onAction("openLogSubpage", mapOf("screen" to "subscriptionStats"))
        else -> Unit
    }
}

@Composable
private fun LogTrafficMonitorCardView(
    card: LogTrafficMonitorCardData,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    detailTooltip: String,
    interactive: Boolean,
    editBar: (@Composable () -> Unit)?,
    onAction: LogCardAction,
) {
    ComposeDashboardCard(
        colors = colors,
        padding = LOG_CARD_PADDING,
        editBar = editBar,
    ) {
        Column(Modifier.fillMaxWidth()) {
            ComposeDashboardHeader(
                title = card.title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = ComposeGlyphs.CHART_PIE,
                trailing = if (interactive && card.detailRoute.isNotEmpty()) {
                    {
                        ComposeDashboardIconButton(
                            glyph = ComposeGlyphs.CHEVRON_RIGHT,
                            colors = colors,
                            styles = styles,
                            onClick = { openLogDetailRoute(card.detailRoute, onAction) },
                        )
                    }
                } else {
                    null
                },
            )
            Spacer(Modifier.height((12 * textScale).dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ComposeText(
                        text = card.todayLabel,
                        style = styles.supporting(textScale, colors.onSurfaceVariant).copy(
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ComposeText(
                        text = card.todayValue,
                        style = styles.metricSmall(textScale, colors.primary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ComposeText(
                        text = card.liveLabel,
                        style = styles.supporting(textScale, colors.onSurfaceVariant).copy(
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                    )
                    ComposeText(
                        text = card.liveValue,
                        style = styles.metricCompact(textScale, colors.onSurface),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}

@Composable
private fun LogAiCardView(
    card: LogAiCardData,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    interactive: Boolean,
    editBar: (@Composable () -> Unit)?,
    onAction: LogCardAction,
) {
    val openAgent = {
        onAction(
            "openAgentAnalysis",
            mapOf(
                "targetKind" to "traffic",
                "adopt" to card.hasReport,
                "sessionId" to 0,
            ),
        )
    }
    ComposeDashboardCard(
        colors = colors,
        padding = LOG_CARD_PADDING,
        onClick = if (interactive) openAgent else null,
        editBar = editBar,
    ) {
        Column(Modifier.fillMaxWidth()) {
            ComposeDashboardHeader(
                title = card.title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = ComposeGlyphs.SPARKLES,
                trailing = {
                    ComposeDashboardChip(
                        label = card.chip,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        tone = if (card.tone == "ok") {
                            ComposeDashboardChipTone.Ok
                        } else {
                            ComposeDashboardChipTone.Idle
                        },
                    )
                },
            )
            Spacer(Modifier.height((10 * textScale).dp))
            val headline = card.headline
            if (headline == null) {
                ComposeText(
                    text = card.body ?: "",
                    style = styles.bodyReading(textScale, colors.onSurfaceVariant),
                )
            } else {
                ComposeText(
                    text = headline,
                    style = styles.bodyReading(textScale, colors.onSurface),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height((6 * textScale).dp))
                ComposeText(
                    text = card.meta,
                    style = styles.supporting(textScale, colors.onSurfaceVariant).copy(
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height((12 * textScale).dp))
            ComposeTonalButton(
                label = card.buttonLabel,
                colors = colors,
                textScale = textScale,
                styles = styles,
                onClick = if (interactive) openAgent else null,
                glyph = if (card.hasReport) ComposeGlyphs.CHEVRON_RIGHT else ComposeGlyphs.SPARKLES,
                height = ComposeTokens.TONAL_BUTTON_COMPACT,
                background = LocalComposeRaisedColor.current ?: colors.card,
            )
        }
    }
}

@Composable
private fun LogPerfCardView(
    card: LogPerfCardData,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    editBar: (@Composable () -> Unit)?,
) {
    ComposeDashboardCard(
        colors = colors,
        padding = LOG_CARD_PADDING,
        editBar = editBar,
    ) {
        Column(Modifier.fillMaxWidth()) {
            ComposeDashboardHeader(
                title = card.title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = ComposeGlyphs.GAUGE,
                trailing = {
                    ComposeDashboardChip(
                        label = card.chip,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                },
            )
            for (row in card.rows) {
                Spacer(Modifier.height((14 * textScale).dp))
                ComposeDashboardRateRow(
                    item = ComposeRateRowItem(row.label, row.value, row.progress),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
            }
            Spacer(Modifier.height((2 * textScale).dp))
        }
    }
}

@Composable
private fun LogTrafficStructureCardView(
    card: LogTrafficStructureCardData,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    editBar: (@Composable () -> Unit)?,
) {
    val compact = card.legends.size <= 3
    ComposeDashboardCard(
        colors = colors,
        padding = LOG_CARD_PADDING,
        editBar = editBar,
    ) {
        Column(Modifier.fillMaxWidth()) {
            ComposeDashboardHeader(
                title = card.title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = ComposeGlyphs.CHART_PIE,
                trailing = {
                    ComposeDashboardChip(
                        label = card.chip,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                },
            )
            Spacer(Modifier.height((14 * textScale).dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ComposeDashboardDonut(
                    segments = card.segments.map {
                        ComposeProportionSegment(it.value, colors.role(it.color))
                    },
                    total = card.total,
                    diameter = if (compact) 108f else 128f,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    centerText = card.centerText,
                )
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(
                        ((if (compact) 12f else 8f) * textScale).dp,
                    ),
                ) {
                    for (legend in card.legends) {
                        ComposeDashboardLegendRow(
                            item = ComposeLegendItem(
                                label = legend.label,
                                value = legend.value,
                                color = colors.role(legend.color),
                            ),
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                    }
                }
            }
            for (rate in card.rates) {
                Spacer(Modifier.height((14 * textScale).dp))
                ComposeDashboardRateRow(
                    item = ComposeRateRowItem(rate.label, rate.value, rate.progress),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
            }
            Spacer(Modifier.height((2 * textScale).dp))
        }
    }
}

@Composable
private fun LogStatsCardView(
    card: LogStatsCardData,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    interactive: Boolean,
    editBar: (@Composable () -> Unit)?,
    onAction: LogCardAction,
) {
    ComposeDashboardCard(
        colors = colors,
        padding = LOG_CARD_PADDING,
        editBar = editBar,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height((8 * textScale).dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TablerIcon(
                    glyph = ComposeGlyphs.CHART_PIE,
                    size = 40f,
                    color = colors.primary,
                    styles = styles,
                )
            }
            Spacer(Modifier.height((12 * textScale).dp))
            ComposeText(
                text = card.title,
                modifier = Modifier.fillMaxWidth(),
                style = styles.sectionTitle(textScale, colors.onSurface),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height((28 * textScale).dp))
            LogStatsSection(
                section = card.requests,
                target = "requests",
                colors = colors,
                styles = styles,
                textScale = textScale,
                interactive = interactive,
                onAction = onAction,
            )
            Spacer(Modifier.height((16 * textScale).dp))
            RecentActivityRow(
                label = card.recentActivity,
                colors = colors,
                styles = styles,
                textScale = textScale,
                onClick = if (interactive && card.recentRoute.isNotEmpty()) {
                    { onAction("openLogsRoute", mapOf("route" to card.recentRoute)) }
                } else {
                    null
                },
            )
            Spacer(Modifier.height((16 * textScale).dp))
            LogStatsSection(
                section = card.data,
                target = "data",
                colors = colors,
                styles = styles,
                textScale = textScale,
                interactive = interactive,
                onAction = onAction,
            )
            Spacer(Modifier.height((4 * textScale).dp))
        }
    }
}

@Composable
private fun LogStatsSection(
    section: LogStatsSectionData,
    target: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    interactive: Boolean,
    onAction: LogCardAction,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ComposeText(
                text = section.title,
                modifier = Modifier.weight(1f),
                style = styles.sectionTitle(textScale, colors.onSurface),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (interactive) {
                WindowPicker(section, target, colors, styles, textScale, onAction)
            } else {
                WindowPickerStatic(section, colors, styles, textScale)
            }
        }
        Spacer(Modifier.height((22 * textScale).dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            section.cells.forEachIndexed { index, cell ->
                val cellColor = colors.role(cell.color)
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ComposeText(
                        text = cell.value,
                        style = styles.metricMedium(textScale, cellColor),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    ComposeText(
                        text = cell.label,
                        style = styles.body(
                            textScale,
                            if (index == section.cells.lastIndex) {
                                colors.onSurfaceVariant
                            } else {
                                cellColor
                            },
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Spacer(Modifier.height((20 * textScale).dp))
        ComposeDashboardProportionBar(
            segments = section.segments.map {
                ComposeProportionSegment(it.value, colors.role(it.color))
            },
            colors = colors,
        )
    }
}

@Composable
private fun WindowPickerLabel(
    section: LogStatsSectionData,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ComposeText(
            text = section.windowLabel,
            style = styles.body(textScale, colors.onSurfaceVariant),
            maxLines = 1,
        )
        TablerIcon(
            glyph = ComposeGlyphs.CHEVRON_DOWN,
            size = 16f,
            color = colors.onSurfaceVariant,
            styles = styles,
        )
    }
}

@Composable
private fun WindowPickerStatic(
    section: LogStatsSectionData,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
) {
    WindowPickerLabel(section, colors, styles, textScale)
}

@Composable
private fun WindowPicker(
    section: LogStatsSectionData,
    target: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    onAction: LogCardAction,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    ComposePopupMenuBox(
        items = section.windows.map { (id, label) ->
            ComposeMenuItem(
                label = label,
                checked = id == section.selected,
                onPressed = {
                    onAction(
                        "setLogStatsRange",
                        mapOf("target" to target, "value" to id),
                    )
                },
            )
        },
        colors = colors,
        textScale = textScale,
        styles = styles,
    ) { open ->
        WindowPickerLabel(
            section = section,
            colors = colors,
            styles = styles,
            textScale = textScale,
            modifier = Modifier
                .clip(shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, color = colors.onSurface),
                    onClick = open,
                ),
        )
    }
}

@Composable
private fun RecentActivityRow(
    label: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    onClick: (() -> Unit)?,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, color = colors.onSurface),
                        onClick = onClick,
                    )
                },
            )
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TablerIcon(
            glyph = ComposeGlyphs.ALIGN_LEFT,
            size = 24f,
            color = colors.primary,
            styles = styles,
        )
        ComposeText(
            text = label,
            modifier = Modifier.weight(1f),
            style = styles.body(textScale, colors.onSurface),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TablerIcon(
            glyph = ComposeGlyphs.CHEVRON_RIGHT,
            size = 18f,
            color = colors.onSurfaceVariant,
            styles = styles,
        )
    }
}
