package com.haoze.diting.composeshared

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** 把载荷里的颜色语义名解析为主题色（支持 `name@alpha`）。 */
internal fun ComposeColors.resolveRole(token: String?, fallback: Color = onSurface): Color {
    if (token.isNullOrEmpty()) return fallback
    val parts = token.split('@', limit = 2)
    val base = when (parts[0]) {
        "primary" -> primary
        "onPrimary" -> onPrimary
        "primaryContainer" -> primaryContainer
        "onPrimaryContainer" -> onPrimaryContainer
        "secondary" -> secondary
        "onSecondary" -> onSecondary
        "secondaryContainer" -> secondaryContainer
        "onSecondaryContainer" -> onSecondaryContainer
        "tertiary" -> tertiary
        "tertiaryContainer" -> tertiaryContainer
        "error" -> error
        "onError" -> onError
        "errorContainer" -> errorContainer
        "onErrorContainer" -> onErrorContainer
        "success" -> success
        "successContainer" -> successContainer
        "onSuccessContainer" -> onSuccessContainer
        "warning" -> warning
        "warningContainer" -> warningContainer
        "onWarningContainer" -> onWarningContainer
        "onSurface" -> onSurface
        "onSurfaceVariant" -> onSurfaceVariant
        "outline" -> outline
        "surface" -> surface
        "surfaceContainerHigh" -> surfaceContainerHigh
        "surfaceContainerHighest" -> surfaceContainerHighest
        "card" -> card
        "block" -> block
        "page" -> page
        "inset" -> inset
        "floating" -> floating
        else -> fallback
    }
    val alpha = parts.getOrNull(1)?.toFloatOrNull() ?: return base
    return base.copy(alpha = alpha)
}

internal data class ComposeMetricCell(
    val label: String,
    val value: String,
    val color: Color,
)

internal data class ComposeLogRow(
    val title: String,
    val subtitle: String,
    val tag: String? = null,
    val tagColor: Color? = null,
)

internal data class ComposeLegendItem(val label: String, val value: String, val color: Color)

internal data class ComposeRateRowItem(
    val label: String,
    val value: String,
    val progress: Float?,
)

internal data class ComposeProportionSegment(val value: Int, val color: Color)

/** `DashboardMetricCell`：标签 + 数值，spacing 6。 */
@Composable
internal fun ComposeDashboardMetricCell(
    cell: ComposeMetricCell,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ComposeText(
            text = cell.label,
            style = styles.supporting(textScale, colors.onSurfaceVariant).copy(
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        ComposeText(
            text = cell.value,
            style = styles.metricSmall(textScale, cell.color),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** `DashboardMetricQuadCard`：图标标题 + 每行两个指标。 */
@Composable
internal fun ComposeDashboardMetricQuadCard(
    glyph: Int,
    title: String,
    cells: List<ComposeMetricCell>,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    editBar: (@Composable () -> Unit)? = null,
    onDetail: (() -> Unit)? = null,
) {
    val scale = textScale
    ComposeDashboardCard(
        colors = colors,
        modifier = modifier,
        padding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        editBar = editBar,
    ) {
        Column(Modifier.fillMaxWidth()) {
            ComposeDashboardHeader(
                title = title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = glyph,
                trailing = if (onDetail == null) {
                    null
                } else {
                    {
                        ComposeDashboardIconButton(
                            glyph = ComposeGlyphs.CHEVRON_RIGHT,
                            colors = colors,
                            styles = styles,
                            onClick = onDetail,
                        )
                    }
                },
            )
            Spacer(Modifier.height((12 * scale).dp))
            cells.chunked(2).forEachIndexed { rowIndex, pair ->
                if (rowIndex > 0) Spacer(Modifier.height((14 * scale).dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    for (cell in pair) {
                        ComposeDashboardMetricCell(
                            cell = cell,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** `DashboardRateRow`：标题 + 数值 + 可选 9dp 进度条。 */
@Composable
internal fun ComposeDashboardRateRow(
    item: ComposeRateRowItem,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            ComposeText(
                text = item.label,
                modifier = Modifier.weight(1f),
                style = styles.rowTitle(textScale, colors.onSurface),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ComposeText(
                text = item.value,
                modifier = Modifier.weight(1f),
                style = styles.supporting(textScale, colors.onSurface).copy(
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
            )
        }
        val progress = item.progress
        if (progress != null) {
            val clipShape = remember { RoundedCornerShape(ComposeTokens.CORNER_STANDARD.dp) }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height((9 * textScale).dp)
                    .clip(clipShape)
                    .background(colors.block),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height((9 * textScale).dp)
                        .background(colors.primary),
                )
            }
        }
    }
}

/** `DashboardLegendRow`：7dp 色点 + 标签 + 右侧数值。 */
@Composable
internal fun ComposeDashboardLegendRow(
    item: ComposeLegendItem,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(7.dp).clip(shape).background(item.color))
        ComposeText(
            text = item.label,
            modifier = Modifier.weight(1f),
            style = styles.rowTitle(textScale, colors.onSurface).copy(
                fontWeight = androidx.compose.ui.text.font.FontWeight.W500,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        ComposeText(
            text = item.value,
            style = styles.numeric(textScale, item.color),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** `DashboardResultDonut`：环形占比图 + 中心总数。 */
@Composable
internal fun ComposeDashboardDonut(
    segments: List<ComposeProportionSegment>,
    total: Int,
    diameter: Float,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    centerText: String,
    modifier: Modifier = Modifier,
) {
    val side = diameter * textScale
    Box(modifier.size(side.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(side.dp)) {
            val stroke = 18f * textScale * density
            val box = this.size.minDimension
            val radius = box / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val track = colors.outline.copy(alpha = 0.35f)
            val paintStyle = Stroke(width = stroke, cap = StrokeCap.Butt)
            if (total <= 0 || segments.isEmpty()) {
                drawCircle(color = track, radius = radius, center = center, style = paintStyle)
                return@Canvas
            }
            var start = -90f
            for (segment in segments) {
                val sweep = 360f * segment.value / total
                drawArc(
                    color = segment.color,
                    startAngle = start,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = paintStyle,
                )
                start += sweep
            }
            drawCircle(color = colors.card, radius = radius * 0.72f, center = center)
        }
        ComposeText(
            text = centerText,
            style = styles.metricSmall(textScale, colors.onSurface),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** `DashboardLogRow`：标题/副标题 + 右侧 12% 底色标签。 */
@Composable
internal fun ComposeDashboardLogRow(
    row: ComposeLogRow,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val content: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                ComposeText(
                    text = row.title,
                    style = styles.rowTitle(textScale, colors.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                ComposeText(
                    text = row.subtitle,
                    style = styles.supporting(textScale, colors.onSurfaceVariant).copy(
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val tag = row.tag
            if (tag != null) {
                val tagColor = row.tagColor ?: colors.onSurfaceVariant
                Box(
                    Modifier
                        .clip(shape)
                        .background(tagColor.copy(alpha = 0.12f))
                        .padding(horizontal = 7.dp, vertical = 5.dp),
                ) {
                    ComposeText(
                        text = tag,
                        style = styles.badge(textScale, tagColor),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    if (onClick == null) {
        Box(modifier) { content() }
    } else {
        Box(
            modifier
                .clip(shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = colors.onSurface, bounded = true),
                    onClick = onClick,
                ),
        ) { content() }
    }
}

/** `DashboardLogListCard`：图标标题 + 分隔线行列表或空文案。 */
@Composable
internal fun ComposeDashboardLogListCard(
    glyph: Int,
    title: String,
    rows: List<ComposeLogRow>,
    emptyText: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    editBar: (@Composable () -> Unit)? = null,
    onDetail: (() -> Unit)? = null,
    detailTooltip: String? = null,
) {
    ComposeDashboardCard(
        colors = colors,
        modifier = modifier,
        padding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        editBar = editBar,
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ComposeDashboardHeader(
                title = title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                glyph = glyph,
                trailing = if (onDetail == null) {
                    null
                } else {
                    {
                        ComposeDashboardIconButton(
                            glyph = ComposeGlyphs.CHEVRON_RIGHT,
                            colors = colors,
                            styles = styles,
                            onClick = onDetail,
                        )
                    }
                },
            )
            if (rows.isEmpty()) {
                Box(Modifier.padding(vertical = 12.dp)) {
                    ComposeText(
                        text = emptyText,
                        style = styles.supporting(textScale, colors.onSurfaceVariant).copy(
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            } else {
                rows.forEachIndexed { index, row ->
                    if (index > 0) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.block))
                    }
                    ComposeDashboardLogRow(
                        row = row,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

/** `_ProportionBar`：8dp 高、间隔 8、最小占比 4% 的分段比例条。 */
@Composable
internal fun ComposeDashboardProportionBar(
    segments: List<ComposeProportionSegment>,
    colors: ComposeColors,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val shown = segments.filter { it.value > 0 }
    val total = shown.sumOf { it.value }
    Box(modifier.fillMaxWidth().height(8.dp)) {
        if (total == 0) {
            Box(Modifier.fillMaxWidth().height(8.dp).clip(shape).background(colors.surfaceContainerHighest))
        } else {
            Row(
                Modifier.fillMaxWidth().height(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (segment in shown) {
                    val flex = (1000 * (segment.value.toFloat() / total).coerceIn(0.04f, 1f)).toInt()
                    Box(
                        Modifier
                            .weight(flex.coerceAtLeast(1).toFloat())
                            .height(8.dp)
                            .clip(shape)
                            .background(segment.color),
                    )
                }
            }
        }
    }
}

/** 页面加载态（`PageLoading`）：48dp 圆环 + body 文案。 */
@Composable
internal fun ComposePageLoading(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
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

/** 编辑模式下卡片左上角/右上角的 28dp 操作徽标（拖拽、移除等）。 */
@Composable
internal fun ComposeDashboardEditBadge(
    glyph: Int,
    styles: ComposeTextStyles,
    background: Color,
    foreground: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        modifier
            .clip(shape)
            .background(background)
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                    )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        TablerIcon(glyph = glyph, size = 16f, color = foreground, styles = styles)
    }
}

/** 编辑列表底部的「添加卡片」虚线边框按钮（`OutlinedButton.icon`）。 */
@Composable
internal fun ComposeDashboardAddCardButton(
    label: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glyph: Int = ComposeGlyphs.PLUS,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .border(
                width = 1.dp,
                color = colors.outline,
                shape = shape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = colors.onSurface),
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        TablerIcon(glyph = glyph, size = 18f, color = colors.primary, styles = styles)
        Spacer(Modifier.size(8.dp))
        ComposeText(
            text = label,
            style = styles.button(textScale, colors.primary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
