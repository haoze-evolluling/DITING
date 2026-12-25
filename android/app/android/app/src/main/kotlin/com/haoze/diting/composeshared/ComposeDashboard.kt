package com.haoze.diting.composeshared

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import android.graphics.Paint as AndroidPaint

/** `DashboardShadows.e1`：卡片的一级阴影（浅色三层、深色两层）。 */
internal data class ComposeShadow(
    val alpha: Float,
    val dy: Float,
    val blur: Float,
    val spread: Float = 0f,
)

private val DASHBOARD_SHADOWS_LIGHT = listOf(
    ComposeShadow(0x0D / 255f, 0.5f, 1f),
    ComposeShadow(0x0A / 255f, 2f, 6f),
    ComposeShadow(0x17 / 255f, 12f, 32f, -6f),
)

private val DASHBOARD_SHADOWS_DARK = listOf(
    ComposeShadow(0x80 / 255f, 1f, 2f),
    ComposeShadow(0x8C / 255f, 10f, 28f, -6f),
)

/** `DashboardShadows.blur`：CSS 模糊半径换算到 Skia 模糊半径。 */
private fun shadowBlurRadius(cssBlur: Float): Float =
    if (cssBlur <= 1f) 0f else (cssBlur / 2f - 0.5f) / 0.57735f

/** 在卡片背景之下绘制 `DashboardShadows.e1` 的投影。 */
internal fun Modifier.composeDashboardShadow(
    shape: Shape,
    colors: ComposeColors,
    fill: Color,
): Modifier = this.drawBehind {
    val layers = if (colors.brightnessDark) DASHBOARD_SHADOWS_DARK else DASHBOARD_SHADOWS_LIGHT
    val density = this.density
    for (layer in layers) {
        val spread = layer.spread * density
        val width = size.width + spread * 2
        val height = size.height + spread * 2
        if (width <= 0f || height <= 0f) continue
        val outline = shape.createOutline(
            androidx.compose.ui.geometry.Size(width, height),
            layoutDirection,
            this,
        )
        val path = (outline as? Outline.Generic)?.path ?: continue
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
            paint.color = fill.toArgb()
            paint.setShadowLayer(
                shadowBlurRadius(layer.blur) * density,
                0f,
                layer.dy * density,
                Color.Black.copy(alpha = layer.alpha).toArgb(),
            )
            native.save()
            native.translate(-spread, -spread)
            native.drawPath(path.asAndroidPath(), paint)
            native.restore()
        }
    }
}

/** `DisabledMask`：编辑模式下把卡片内容去色并略微抬高亮度。 */
@Composable
internal fun ComposeDisabledMask(content: @Composable () -> Unit) {
    Box(
        Modifier.drawWithContent {
            val paint = androidx.compose.ui.graphics.Paint().apply {
                colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                    androidx.compose.ui.graphics.ColorMatrix(DISABLED_MASK_MATRIX),
                )
            }
            drawContext.canvas.saveLayer(
                androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                paint,
            )
            drawContent()
            drawContext.canvas.restore()
        },
    ) {
        content()
    }
}

private val DISABLED_MASK_MATRIX = floatArrayOf(
    0.2126f, 0.7152f, 0.0722f, 0f, 30f,
    0.2126f, 0.7152f, 0.0722f, 0f, 30f,
    0.2126f, 0.7152f, 0.0722f, 0f, 30f,
    0f, 0f, 0f, 1f, 0f,
)

/** `DashboardCard`：卡片色 + 24dp 超椭圆圆角 + 一级阴影。 */
@Composable
internal fun ComposeDashboardCard(
    colors: ComposeColors,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
    onClick: (() -> Unit)? = null,
    editBar: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val pressable = onClick != null && editBar == null
    Box(
        modifier
            .composeDashboardShadow(shape, colors, colors.card)
            .clip(shape)
            .background(colors.card)
            .then(
                if (!pressable) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = colors.onSurface, bounded = true),
                        onClick = { onClick?.invoke() },
                    )
                },
            )
            .padding(padding),
    ) {
        CompositionLocalProvider(LocalComposeRaisedColor provides colors.block) {
            if (editBar == null) {
                content()
            } else {
                Column(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(EDIT_BAR_HEIGHT.dp)) { editBar() }
                    Spacer(Modifier.height(EDIT_BAR_GAP.dp))
                    ComposeDisabledMask { content() }
                }
            }
        }
    }
}

internal const val EDIT_BAR_HEIGHT = 28f
internal const val EDIT_BAR_GAP = 10f

/** `DashboardCardHeader`：18dp 图标 + 卡片标题 + 前置/后置槽位。 */
@Composable
internal fun ComposeDashboardHeader(
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    glyph: Int? = null,
    leading: @Composable () -> Unit = {},
    trailing: (@Composable () -> Unit)? = null,
    chevron: Boolean = false,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (glyph != null) {
            TablerIcon(glyph = glyph, size = 18f, color = colors.onSurfaceVariant, styles = styles)
        }
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ComposeText(
                text = title,
                style = styles.cardTitle(textScale, colors.onSurface),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            leading()
        }
        if (trailing != null) {
            Row(
                Modifier.height(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                trailing()
            }
        }
        if (chevron) {
            TablerIcon(glyph = ComposeGlyphs.CHEVRON_RIGHT, size = 16f, color = colors.onSurfaceVariant, styles = styles)
        }
    }
}

internal enum class ComposeDashboardChipTone { Idle, Ok, Warn }

/** `DashboardChip`：分组色胶囊 + 可选圆点 + badge 排版。 */
@Composable
internal fun ComposeDashboardChip(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    tone: ComposeDashboardChipTone = ComposeDashboardChipTone.Idle,
    dot: Boolean = false,
    large: Boolean = false,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val foreground = when (tone) {
        ComposeDashboardChipTone.Idle -> colors.onSurfaceVariant
        ComposeDashboardChipTone.Ok -> colors.success
        ComposeDashboardChipTone.Warn -> colors.warning
    }
    Row(
        modifier
            .clip(shape)
            .background(colors.block)
            .padding(
                horizontal = if (large) 10.dp else 8.dp,
                vertical = if (large) 5.dp else 3.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (dot) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(shape)
                    .background(foreground),
            )
        }
        ComposeText(
            text = label,
            style = (if (large) {
                styles.sectionLabel(textScale, foreground)
            } else {
                styles.badge(textScale, foreground)
            }),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** `DashboardBlock`：卡片内的分组色块（默认 12/10 内边距）。 */
@Composable
internal fun ComposeDashboardBlock(
    colors: ComposeColors,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        modifier
            .clip(shape)
            .background(colors.block)
            .padding(padding),
    ) {
        content()
    }
}

/** `DashboardIconButton`：32dp 图标按钮，前景色 onSurfaceVariant。 */
@Composable
internal fun ComposeDashboardIconButton(
    glyph: Int,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    size: Float = 32f,
    glyphSize: Float = 18f,
) {
    Box(
        modifier
            .size(size.dp)
            .clickable(
                enabled = onClick != null,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = (size / 2f).dp, color = colors.onSurface),
                onClick = { onClick?.invoke() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        TablerIcon(glyph = glyph, size = glyphSize, color = colors.onSurfaceVariant, styles = styles)
    }
}

/**
 * `LineChart` 的 Compose 复刻：高斯模糊后的 Catmull-Rom 曲线，按 `minScale` 归一化，
 * 底部基线以上填充 14% 透明度并描边 2dp。
 */
@Composable
internal fun ComposeLineChart(
    values: List<Double>,
    capacity: Int,
    minScale: Double,
    color: Color,
    baselineRatio: Double,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.drawBehind {
            val heights = seriesHeights(values, capacity)
            if (heights.isEmpty()) return@drawBehind
            val step = size.width / (capacity - 1).coerceAtLeast(1)
            val baseline = size.height * baselineRatio.toFloat()
            val slopes = slopesOf(heights)
            val firstX = size.width - (heights.size - 1) * step
            var x = firstX
            var y = -heights[0].toFloat()
            val curve = Path()
            curve.moveTo(x, y)
            for (i in 1 until heights.size) {
                val nextX = x + step
                val nextY = -heights[i].toFloat()
                curve.cubicTo(
                    x + step / 3f,
                    y - slopes[i - 1].toFloat() / 3f,
                    nextX - step / 3f,
                    nextY + slopes[i].toFloat() / 3f,
                    nextX,
                    nextY,
                )
                x = nextX
                y = nextY
            }
            val bounds = curve.getBounds()
            val top = max(minScale, -bounds.top.toDouble()).toFloat()
            val yScale = (baseline - STROKE_WIDTH) / top
            val line = Path()
            line.addPath(curve)
            val matrix = androidx.compose.ui.graphics.Matrix()
            matrix.translate(0f, baseline)
            matrix.scale(1f, yScale)
            line.transform(matrix)
            val area = Path().apply {
                addPath(line)
                lineTo(x, size.height)
                lineTo(firstX, size.height)
                close()
            }
            clipRect(0f, 0f, size.width, size.height) {
                drawPath(area, color = color.copy(alpha = color.alpha * FILL_OPACITY))
                drawPath(
                    path = line,
                    color = color,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = STROKE_WIDTH,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round,
                    ),
                )
            }
        },
    )
}

private const val STROKE_WIDTH = 2f
private const val FILL_OPACITY = 0.14f
private const val SERIES_SIGMA = 1.5
private const val SERIES_RADIUS = 4

private val SERIES_KERNEL = DoubleArray(SERIES_RADIUS + 1) { d ->
    exp(-(d * d) / (2 * SERIES_SIGMA * SERIES_SIGMA))
}

private fun seriesHeights(window: List<Double>, capacity: Int): List<Double> {
    val length = capacity + SERIES_RADIUS + 1
    val count = min(window.size, length)
    val values = DoubleArray(length) { 0.0 }
    for (i in 0 until count) {
        values[length - count + i] = window[window.size - count + i]
    }
    return DoubleArray(length) { index ->
        var sum = 0.0
        var weight = 0.0
        val from = max(index - SERIES_RADIUS, 0)
        val to = min(index + SERIES_RADIUS, length - 1)
        for (j in from..to) {
            val w = SERIES_KERNEL[abs(j - index)]
            sum += w * values[j]
            weight += w
        }
        sum / weight
    }.toList()
}

private fun slopesOf(values: List<Double>): List<Double> {
    val last = values.size - 1
    return List(values.size) { i ->
        if (i == 0 || i == last) {
            0.0
        } else {
            ((values[i + 1] - values[i - 1]) / 2).coerceIn(-3 * values[i], 3 * values[i])
        }
    }
}

