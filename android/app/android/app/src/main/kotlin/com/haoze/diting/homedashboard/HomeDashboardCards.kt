package com.haoze.diting.homedashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeDashboardBlock
import com.haoze.diting.composeshared.ComposeDashboardCard
import com.haoze.diting.composeshared.ComposeDashboardChip
import com.haoze.diting.composeshared.ComposeDashboardChipTone
import com.haoze.diting.composeshared.ComposeDashboardHeader
import com.haoze.diting.composeshared.ComposeDashboardIconButton
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeLineChart
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import android.graphics.Paint as AndroidPaint
import androidx.core.graphics.PathParser
import kotlin.math.max

private val CARD_PADDING = PaddingValues(horizontal = 20.dp, vertical = 18.dp)

@Composable
private fun roundedShape(radiusDp: Float): RoundedSuperellipseShape {
    val density = LocalDensity.current.density
    val radius = radiusDp * density
    return remember(radius) { RoundedSuperellipseShape(radius, radius, radius, radius) }
}

/** 卡片内分组色块（`DashboardBlock`）。 */
@Composable
private fun DashboardBlock(
    colors: ComposeColors,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    content: @Composable () -> Unit,
) {
    ComposeDashboardBlock(colors = colors, modifier = modifier, padding = padding, content = content)
}

@Composable
internal fun HomeCardView(
    card: HomeCardData,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    strings: HomeStrings,
    editing: Boolean,
    editBar: (@Composable () -> Unit)? = null,
    onAction: (String, Map<String, Any?>) -> Unit,
) {
    val onClick = { onAction(ACTION_OPEN_DETAIL, mapOf("kind" to card.kind)) }
    when (card) {
        is HomeProviderCard -> HomeProviderCardView(card, colors, styles, textScale, editing, editBar, onAction)
        is HomeResolutionCard -> HomeResolutionCardView(card, colors, styles, textScale, editing, editBar, onAction)
        is HomeStatusCard -> HomeStatusCardView(card, colors, styles, textScale, strings, editing, editBar, onClick)
        is HomeSpeedCard -> HomeSpeedCardView(card, colors, styles, textScale, editing, editBar, onClick)
        is HomeLatencyCard -> HomeLatencyCardView(card, colors, styles, textScale, strings, editing, editBar, onAction, onClick)
        is HomeMemoryCard -> HomeMemoryCardView(card, colors, styles, textScale, editing, editBar, onClick)
        is HomeIntranetCard -> HomeIntranetCardView(card, colors, styles, textScale, editing, editBar, onAction, onClick)
    }
}

internal const val ACTION_OPEN_DETAIL = "openHomeDetail"
internal const val ACTION_OPEN_PROVIDER_SHEET = "openProviderSheet"
internal const val ACTION_SELECT_RESOLUTION = "selectResolution"
internal const val ACTION_RELOAD_LATENCY = "reloadSiteLatency"
internal const val ACTION_COPY = "copyText"

@Composable
private fun DetailIcon(onClick: (() -> Unit)?, colors: ComposeColors, styles: ComposeTextStyles) {
    ComposeDashboardIconButton(
        glyph = ComposeGlyphs.CHEVRON_RIGHT,
        colors = colors,
        styles = styles,
        onClick = onClick,
    )
}

@Composable
private fun HomeProviderCardView(
    card: HomeProviderCard,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    editing: Boolean,
    editBar: (@Composable () -> Unit)?,
    onAction: (String, Map<String, Any?>) -> Unit,
) {
    ComposeDashboardCard(
        colors = colors,
        padding = CARD_PADDING,
        onClick = if (editing) null else { { onAction(ACTION_OPEN_PROVIDER_SHEET, emptyMap()) } },
        editBar = editBar,
    ) {
        Column(Modifier.fillMaxWidth()) {
            ComposeDashboardHeader(
                title = card.title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = ComposeGlyphs.CLOUD_UPLOAD,
                trailing = { TablerIcon(ComposeGlyphs.CHEVRON_RIGHT, 16f, colors.onSurfaceVariant, styles) },
            )
            Spacer(Modifier.height((8 * textScale).dp))
            ComposeText(
                text = card.subtitle,
                style = styles.body(textScale, colors.onSurface),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HomeResolutionCardView(
    card: HomeResolutionCard,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    editing: Boolean,
    editBar: (@Composable () -> Unit)?,
    onAction: (String, Map<String, Any?>) -> Unit,
) {
    ComposeDashboardCard(colors = colors, padding = CARD_PADDING, editBar = editBar) {
        Column(Modifier.fillMaxWidth()) {
            ComposeDashboardHeader(
                title = card.title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = ComposeGlyphs.ARROWS_SHUFFLE,
                trailing = if (editing) {
                    null
                } else {
                    {
                        ComposePopupMenuBox(
                            items = card.options.map { option ->
                                ComposeMenuItem(
                                    label = option.label,
                                    checked = option.id == card.selected,
                                    onPressed = {
                                        onAction(ACTION_SELECT_RESOLUTION, mapOf("id" to option.id))
                                    },
                                )
                            },
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        ) { open ->
                            Row(
                                Modifier
                                    .clip(roundedShape(ComposeTokens.CORNER_STANDARD))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = ripple(bounded = true, color = colors.onSurface),
                                        onClick = open,
                                    )
                                    .padding(horizontal = 8.dp)
                                    .height(24.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                ComposeText(
                                    text = card.modeLabel,
                                    style = styles.body(textScale, colors.onSurfaceVariant),
                                    maxLines = 1,
                                )
                                TablerIcon(ComposeGlyphs.CHEVRON_DOWN, 16f, colors.onSurfaceVariant, styles)
                            }
                        }
                    }
                },
            )
            Spacer(Modifier.height((10 * textScale).dp))
            ComposeText(
                text = card.description,
                style = styles.supporting(textScale, colors.onSurfaceVariant),
            )
            Spacer(Modifier.height((10 * textScale).dp))
            DashboardBlock(
                colors = colors,
                padding = PaddingValues(
                    horizontal = (12 * textScale).dp,
                    vertical = (9 * textScale).dp,
                ),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.padding(top = (1 * textScale).dp)) {
                        TablerIcon(ComposeGlyphs.SERVER_2, 16f, colors.onSurfaceVariant, styles)
                    }
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        for (line in card.lines) {
                            ComposeText(
                                text = line,
                                style = styles.supporting(textScale, colors.onSurfaceVariant),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeStatusCardView(
    card: HomeStatusCard,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    strings: HomeStrings,
    editing: Boolean,
    editBar: (@Composable () -> Unit)?,
    onDetail: () -> Unit,
) {
    ComposeDashboardCard(colors = colors, padding = CARD_PADDING, editBar = editBar) {
        Column(Modifier.fillMaxWidth()) {
            ComposeDashboardHeader(
                title = card.title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = ComposeGlyphs.ACTIVITY,
                leading = {
                    ComposeDashboardChip(
                        label = card.chipLabel,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        tone = chipToneOf(card.chipTone),
                        dot = true,
                    )
                },
                trailing = if (editing) null else { { DetailIcon(onDetail, colors, styles) } },
            )
            Spacer(Modifier.height((12 * textScale).dp))
            ComposeText(
                text = strings.uptime,
                style = styles.supporting(textScale, colors.onSurfaceVariant),
            )
            Spacer(Modifier.height((2 * textScale).dp))
            val uptime = card.uptime
            if (uptime != null) {
                ComposeText(
                    text = uptime,
                    style = styles.metricMedium(textScale, colors.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Box(
                    Modifier.height((ComposeTokens.METRIC_MEDIUM_LEADING * textScale).dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(
                        Modifier
                            .width((44 * textScale).dp)
                            .height((5 * textScale).dp)
                            .clip(roundedShape(ComposeTokens.CORNER_STANDARD))
                            .background(colors.onSurfaceVariant.copy(alpha = 0.22f)),
                    )
                }
            }
            Spacer(Modifier.height((14 * textScale).dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                for ((index, cell) in card.cells.withIndex()) {
                    Column(
                        Modifier.weight(if (index == 0) 3f else 2f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        ComposeText(
                            text = cell.label,
                            style = styles.supporting(textScale, colors.onSurfaceVariant),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        ComposeText(
                            text = cell.value,
                            style = styles.metricCompact(textScale, colors.onSurface),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (cell.hint != null) {
                            ComposeText(
                                text = cell.hint,
                                style = styles.supporting(textScale, colors.onSurfaceVariant),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun chipToneOf(tone: String): ComposeDashboardChipTone = when (tone) {
    "ok" -> ComposeDashboardChipTone.Ok
    "warn" -> ComposeDashboardChipTone.Warn
    else -> ComposeDashboardChipTone.Idle
}

@Composable
private fun HomeSpeedCardView(
    card: HomeSpeedCard,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    editing: Boolean,
    editBar: (@Composable () -> Unit)?,
    onDetail: () -> Unit,
) {
    ComposeDashboardCard(colors = colors, padding = CARD_PADDING, editBar = editBar) {
        Column(Modifier.fillMaxWidth()) {
            ComposeDashboardHeader(
                title = card.title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = ComposeGlyphs.GAUGE,
                trailing = if (editing) null else { { DetailIcon(onDetail, colors, styles) } },
            )
            Spacer(Modifier.height((12 * textScale).dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (tile in card.tiles) {
                    HomeSpeedTileView(
                        tile = tile,
                        unsupported = card.unsupported,
                        noChannel = card.noChannel,
                        colors = colors,
                        styles = styles,
                        textScale = textScale,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private const val SPEED_SAMPLE_CAPACITY = 60
private const val SPEED_ASPECT_RATIO = 1.06f
private const val SPEED_PADDING_TOP = 14f
private const val SPEED_TITLE_GAP = 4f
private const val SPEED_CHART_GAP = 12f
private const val SPEED_BLEED = 2f
private const val SPEED_MIN_CHART_HEIGHT = 36f

/** 图表的左右各溢出 `_bleed`，让曲线贴到分组色块边缘。 */
private fun Modifier.horizontalBleed(bleed: Float): Modifier = this.layout { measurable, constraints ->
    val extra = (bleed * density).toInt() * 2
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = constraints.maxWidth + extra,
            maxWidth = constraints.maxWidth + extra,
        ),
    )
    layout(constraints.maxWidth, placeable.height) {
        placeable.place(-(extra / 2), 0)
    }
}

@Composable
private fun HomeSpeedTileView(
    tile: HomeSpeedTile,
    unsupported: Boolean,
    noChannel: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    modifier: Modifier = Modifier,
) {
    val accent = Color(tile.color)
    val density = LocalDensity.current
    val shape = roundedShape(ComposeTokens.CORNER_STANDARD)
    BoxWithConstraints(modifier) {
        val widthDp = maxWidth.value
        val textHeight = SPEED_PADDING_TOP + SPEED_TITLE_GAP +
            (ComposeTokens.SUPPORTING_LEADING + ComposeTokens.METRIC_MEDIUM_LEADING +
                ComposeTokens.CAPTION_LEADING) * textScale
        val chartHeight = max(
            SPEED_MIN_CHART_HEIGHT,
            widthDp / SPEED_ASPECT_RATIO - textHeight - SPEED_CHART_GAP + SPEED_BLEED,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.block),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 16.dp,
                        top = SPEED_PADDING_TOP.dp,
                        end = 16.dp,
                        bottom = (chartHeight - SPEED_BLEED + SPEED_CHART_GAP).dp,
                    ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TablerIcon(tile.glyph, 16f, accent, styles)
                    ComposeText(
                        text = tile.label,
                        style = styles.sectionLabel(textScale, colors.onSurfaceVariant),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(SPEED_TITLE_GAP.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    ComposeText(
                        text = tile.value,
                        style = styles.metricMedium(textScale, colors.onSurface),
                        maxLines = 1,
                    )
                    if (tile.unit.isNotEmpty()) {
                        ComposeText(
                            text = " ${tile.unit}/s",
                            style = styles.metricUnit(textScale, colors.onSurfaceVariant),
                            maxLines = 1,
                        )
                    }
                }
                ComposeText(
                    text = tile.total,
                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(chartHeight.dp)
                    .horizontalBleed(SPEED_BLEED)
                    .offset(y = SPEED_BLEED.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (unsupported) {
                    ComposeText(
                        text = noChannel,
                        style = styles.supporting(textScale, colors.onSurfaceVariant),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    ComposeLineChart(
                        values = tile.values,
                        capacity = SPEED_SAMPLE_CAPACITY,
                        minScale = (8 * 1024).toDouble(),
                        color = accent,
                        baselineRatio = 1.0,
                        modifier = Modifier.fillMaxWidth().height(chartHeight.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeLatencyCardView(
    card: HomeLatencyCard,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    strings: HomeStrings,
    editing: Boolean,
    editBar: (@Composable () -> Unit)?,
    onAction: (String, Map<String, Any?>) -> Unit,
    onDetail: () -> Unit,
) {
    ComposeDashboardCard(colors = colors, padding = CARD_PADDING, editBar = editBar) {
        Column(Modifier.fillMaxWidth()) {
            ComposeDashboardHeader(
                title = card.title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = ComposeGlyphs.TARGET,
                leading = {
                    ComposeDashboardChip(
                        label = card.chipLabel,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        tone = chipToneOf(card.chipTone),
                        dot = true,
                    )
                },
                trailing = if (editing) {
                    null
                } else {
                    {
                        DetailIcon(onDetail, colors, styles)
                        ComposeDashboardIconButton(
                            glyph = ComposeGlyphs.REFRESH,
                            colors = colors,
                            styles = styles,
                            onClick = if (card.probing) {
                                null
                            } else {
                                { onAction(ACTION_RELOAD_LATENCY, emptyMap()) }
                            },
                        )
                    }
                },
            )
            Spacer(Modifier.height((10 * textScale).dp))
            var index = 0
            while (index < card.cells.size) {
                val rowStart = index
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = if (rowStart == 0) 0.dp else (8 * textScale).dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (cell in card.cells.subList(index, minOf(index + 2, card.cells.size))) {
                        SiteCellView(
                            cell = cell,
                            colors = colors,
                            styles = styles,
                            textScale = textScale,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (card.cells.size - index < 2) Spacer(Modifier.weight(1f))
                }
                index += 2
            }
            Spacer(Modifier.height((8 * textScale).dp))
            ComposeText(
                text = card.lastRun,
                style = styles.supporting(textScale, colors.onSurfaceVariant),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SiteCellView(
    cell: HomeSiteCell,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    modifier: Modifier = Modifier,
) {
    val statusColor = when (cell.statusTone) {
        "success" -> colors.success
        "error" -> colors.error
        else -> colors.onSurfaceVariant
    }
    val dotColor = when (cell.dotTone) {
        "success" -> colors.success
        "error" -> colors.error
        "outline" -> colors.outline
        else -> colors.outline
    }
    ComposeDashboardBlock(
        colors = colors,
        modifier = modifier,
        padding = PaddingValues(
            start = (10 * textScale).dp,
            top = (10 * textScale).dp,
            end = (10 * textScale).dp,
            bottom = (9 * textScale).dp,
        ),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SiteBadge(cell = cell, dotColor = dotColor, colors = colors, styles = styles, textScale = textScale)
                ComposeText(
                    text = cell.name,
                    style = styles.rowTitle(textScale, colors.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height((6 * textScale).dp))
            ComposeText(
                text = cell.status,
                style = styles.sectionLabel(textScale, statusColor),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ComposeText(
                text = cell.host,
                style = styles.supporting(textScale, colors.onSurfaceVariant),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SiteBadge(
    cell: HomeSiteCell,
    dotColor: Color,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
) {
    val density = LocalDensity.current
    val size = 26f * textScale
    val shape = roundedShape(ComposeTokens.CORNER_STANDARD)
    Box(Modifier.size(size.dp)) {
        Box(
            Modifier
                .size(size.dp)
                .clip(shape)
                .background(colors.card),
            contentAlignment = Alignment.Center,
        ) {
            val glyph = cell.glyph
            val brandPath = cell.brandPath
            if (brandPath != null) {
                ComposeBrandGlyph(
                    pathData = brandPath,
                    size = size * 0.6f,
                    color = colors.onSurfaceVariant,
                )
            } else if (glyph != null) {
                TablerIcon(glyph, size * 0.6f, colors.onSurfaceVariant, styles)
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 1.dp, y = 1.dp)
                .size(8.dp)
                .clip(shape)
                .background(dotColor),
        )
    }
}

/** 品牌矢量图标（`BrandGlyphIcon`）：24×24 SVG 路径，按目标尺寸缩放填充。 */
@Composable
private fun ComposeBrandGlyph(pathData: String, size: Float, color: Color) {
    val path = remember(pathData) {
        runCatching { PathParser.createPathFromPathData(pathData) }.getOrNull()
    }
    val paint = remember { AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG) }
    val argb = color.toArgb()
    Box(
        Modifier.size(size.dp).drawBehind {
            val androidPath = path ?: return@drawBehind
            paint.color = argb
            val scale = this.size.width / 24f
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                native.save()
                native.scale(scale, scale)
                native.drawPath(androidPath, paint)
                native.restore()
            }
        },
    )
}

@Composable
private fun HomeMemoryCardView(
    card: HomeMemoryCard,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    editing: Boolean,
    editBar: (@Composable () -> Unit)?,
    onDetail: () -> Unit,
) {
    ComposeDashboardCard(colors = colors, padding = CARD_PADDING, editBar = editBar) {
        Column(Modifier.fillMaxWidth()) {
            ComposeDashboardHeader(
                title = card.title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = ComposeGlyphs.CPU_2,
                trailing = if (editing) null else { { DetailIcon(onDetail, colors, styles) } },
            )
            Spacer(Modifier.height((10 * textScale).dp))
            Row(verticalAlignment = Alignment.Bottom) {
                ComposeText(
                    text = card.pss,
                    style = styles.metricSmall(textScale, colors.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (card.available) {
                    ComposeText(
                        text = "  PSS",
                        style = styles.metricUnit(textScale, colors.onSurfaceVariant),
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height((10 * textScale).dp))
            ProportionBar(
                height = 9 * textScale,
                segments = card.segments,
                colors = colors,
            )
            Spacer(Modifier.height((8 * textScale).dp))
            FlowRowCompat(horizontalGap = 14f, verticalGap = 4f) {
                for (legend in card.legends) {
                    LegendView(legend = legend, colors = colors, styles = styles, textScale = textScale)
                }
            }
        }
    }
}

@Composable
private fun FlowRowCompat(
    horizontalGap: Float,
    verticalGap: Float,
    content: @Composable () -> Unit,
) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(horizontalGap.dp),
        verticalArrangement = Arrangement.spacedBy(verticalGap.dp),
    ) { content() }
}

@Composable
private fun LegendView(
    legend: HomeMemoryLegend,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
) {
    val shape = roundedShape(ComposeTokens.CORNER_STANDARD)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(7.dp).clip(shape).background(Color(legend.color)))
        ComposeText(
            text = legend.label,
            style = styles.supporting(textScale, colors.onSurfaceVariant),
            maxLines = 1,
        )
        ComposeText(
            text = legend.value,
            style = styles.numeric(textScale, colors.onSurfaceVariant),
            maxLines = 1,
        )
    }
}

@Composable
private fun ProportionBar(
    height: Float,
    segments: List<HomeMemorySegment>,
    colors: ComposeColors,
) {
    val density = LocalDensity.current
    val shape = remember(height, density) {
        val radius = height / 2f * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val total = segments.sumOf { max(0L, it.value) }
    val percents = segments.map { segment ->
        if (total == 0L) 0.0 else (max(0L, segment.value) * 100.0 / total)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(shape),
    ) {
        if (percents.all { it == 0.0 }) {
            Box(Modifier.fillMaxWidth().height(height.dp).background(colors.inset))
        } else {
            Row(Modifier.fillMaxWidth().height(height.dp)) {
                for ((index, segment) in segments.withIndex()) {
                    if (index > 0) {
                        val hasShown = percents.take(index).any { it > 0 }
                        Spacer(Modifier.width(if (percents[index] > 0 && hasShown) 2.dp else 0.dp))
                    }
                    Box(
                        Modifier
                            .weight(percents[index].toFloat().coerceAtLeast(0.0001f))
                            .height(height.dp)
                            .background(Color(segment.color)),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeIntranetCardView(
    card: HomeIntranetCard,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    editing: Boolean,
    editBar: (@Composable () -> Unit)?,
    onAction: (String, Map<String, Any?>) -> Unit,
    onDetail: () -> Unit,
) {
    ComposeDashboardCard(colors = colors, padding = CARD_PADDING, editBar = editBar) {
        Column(Modifier.fillMaxWidth()) {
            ComposeDashboardHeader(
                title = card.title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = ComposeGlyphs.DEVICES,
                trailing = {
                    ComposeDashboardIconButton(
                        glyph = ComposeGlyphs.COPY,
                        colors = colors,
                        styles = styles,
                        onClick = if (!card.hasAddress || editing) {
                            null
                        } else {
                            { onAction(ACTION_COPY, mapOf("text" to card.address)) }
                        },
                    )
                    if (!editing) DetailIcon(onDetail, colors, styles)
                },
            )
            Spacer(Modifier.height((12 * textScale).dp))
            ComposeText(
                text = card.address,
                style = styles.metricMedium(
                    textScale,
                    if (card.hasAddress) colors.onSurface else colors.onSurfaceVariant,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height((12 * textScale).dp))
            DashboardBlock(
                colors = colors,
                padding = PaddingValues(
                    horizontal = (12 * textScale).dp,
                    vertical = (9 * textScale).dp,
                ),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TablerIcon(card.lanGlyph, 18f, colors.onSurfaceVariant, styles)
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        ComposeText(
                            text = card.lanTitle,
                            style = styles.rowTitle(textScale, colors.onSurface),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        ComposeText(
                            text = card.lanHint,
                            style = styles.supporting(textScale, colors.onSurfaceVariant),
                            maxLines = 2,
                        )
                    }
                }
            }
            if (card.interfaceLine != null) {
                Spacer(Modifier.height((8 * textScale).dp))
                ComposeText(
                    text = card.interfaceLine,
                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
