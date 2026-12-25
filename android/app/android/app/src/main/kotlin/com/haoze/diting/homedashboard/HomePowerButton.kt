package com.haoze.diting.homedashboard

import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.star
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.TablerIcon
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * `MaterialShapes.cookie9Sided`：9 边星座形（内半径 0.8、圆角 0.5），
 * 与 Dart 的 `RoundedPolygon.star(...).normalized()` 一致地按包围盒归一化。
 */
private val POWER_COOKIE: RoundedPolygon by lazy {
    val verticesPerRadius = 9
    val outerRadius = 1f
    val innerRadius = 0.8f
    val rounding = 0.5f
    val rawVertices = FloatArray(verticesPerRadius * 4)
    var index = 0
    for (i in 0 until verticesPerRadius) {
        val outerAngle = PI / verticesPerRadius * 2 * i
        rawVertices[index++] = (outerRadius * cos(outerAngle)).toFloat()
        rawVertices[index++] = (outerRadius * sin(outerAngle)).toFloat()
        val innerAngle = PI / verticesPerRadius * (2 * i + 1)
        rawVertices[index++] = (innerRadius * cos(innerAngle)).toFloat()
        rawVertices[index++] = (innerRadius * sin(innerAngle)).toFloat()
    }
    val raw = RoundedPolygon(
        vertices = rawVertices,
        rounding = CornerRounding(rounding),
        centerX = 0f,
        centerY = 0f,
    )
    val bounds = raw.calculateBounds()
    val boundsWidth = bounds[2] - bounds[0]
    val boundsHeight = bounds[3] - bounds[1]
    val side = maxOf(boundsWidth, boundsHeight)
    val offsetX = (side - boundsWidth) / 2f - bounds[0]
    val offsetY = (side - boundsHeight) / 2f - bounds[1]
    val normalizedVertices = FloatArray(rawVertices.size)
    for (i in rawVertices.indices step 2) {
        normalizedVertices[i] = (rawVertices[i] + offsetX) / side
        normalizedVertices[i + 1] = (rawVertices[i + 1] + offsetY) / side
    }
    RoundedPolygon(
        vertices = normalizedVertices,
        rounding = CornerRounding(rounding / side),
        centerX = 0.5f,
        centerY = 0.5f,
    )
}

private val POWER_CIRCLE: RoundedPolygon by lazy {
    RoundedPolygon.circle(numVertices = 10, radius = 0.5f, centerX = 0.5f, centerY = 0.5f)
}

private val POWER_MORPH: Morph by lazy { Morph(POWER_CIRCLE, POWER_COOKIE) }

/** `_MorphBorder`：归一化形状旋转 `progress * 2π/9` 后铺进目标矩形。 */
private class PowerMorphShape(private val progress: Float) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val width = size.width
        val height = size.height
        val centerX = width / 2f
        val centerY = height / 2f
        val angle = (progress * 2.0 * PI / 9.0 - PI / 2.0).toFloat()
        val cosAngle = cos(angle)
        val sinAngle = sin(angle)
        fun mapX(x: Float, y: Float): Float {
            val scaledX = (x - 0.5f) * width
            val scaledY = (y - 0.5f) * height
            return centerX + scaledX * cosAngle - scaledY * sinAngle
        }
        fun mapY(x: Float, y: Float): Float {
            val scaledX = (x - 0.5f) * width
            val scaledY = (y - 0.5f) * height
            return centerY + scaledX * sinAngle + scaledY * cosAngle
        }
        val path = AndroidPath()
        var started = false
        for (cubic in POWER_MORPH.asCubics(progress)) {
            if (!started) {
                path.moveTo(mapX(cubic.anchor0X, cubic.anchor0Y), mapY(cubic.anchor0X, cubic.anchor0Y))
                started = true
            }
            path.cubicTo(
                mapX(cubic.control0X, cubic.control0Y),
                mapY(cubic.control0X, cubic.control0Y),
                mapX(cubic.control1X, cubic.control1Y),
                mapY(cubic.control1X, cubic.control1Y),
                mapX(cubic.anchor1X, cubic.anchor1Y),
                mapY(cubic.anchor1X, cubic.anchor1Y),
            )
        }
        path.close()
        return Outline.Generic(path.asComposePath())
    }
}

private fun easeOutBack(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val shifted = t - 1f
    return 1f + c3 * shifted * shifted * shifted + c1 * shifted * shifted
}

private fun easeInCubic(t: Float): Float = t * t * t

private fun lerp(start: Float, end: Float, amount: Float): Float = start + (end - start) * amount

private fun lerpColor(start: Color, end: Color, amount: Float): Color = Color(
    red = lerp(start.red, end.red, amount),
    green = lerp(start.green, end.green, amount),
    blue = lerp(start.blue, end.blue, amount),
    alpha = lerp(start.alpha, end.alpha, amount),
)

/** 形状投影，等价于 Flutter 的 `BoxShadow(blurRadius, offset)`。 */
private fun Modifier.shapeShadow(
    shape: Shape,
    fill: Color,
    shadow: Color,
    blurRadius: Float,
    offsetY: Float,
): Modifier = drawBehind {
    val densityValue = density
    val sigma = (blurRadius * 0.57735f + 0.5f) * densityValue
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = (outline as? Outline.Generic)?.path ?: return@drawBehind
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    paint.color = fill.toArgb()
    paint.setShadowLayer(sigma, 0f, offsetY * densityValue, shadow.toArgb())
    drawIntoCanvas { canvas -> canvas.nativeCanvas.drawPath(path.asAndroidPath(), paint) }
}

/** `HomePowerButton`：圆 ↔ 九边饼干形状的电源按钮。 */
@Composable
private fun HomePowerButton(
    running: Boolean,
    busy: Boolean,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    onClick: () -> Unit,
) {
    val amount = remember { Animatable(if (running) 1f else 0f) }
    var forward by remember { mutableStateOf(running) }
    LaunchedEffect(running) {
        forward = running
        amount.animateTo(if (running) 1f else 0f, tween(durationMillis = 250))
    }
    val value = amount.value
    val morph = if (forward) easeOutBack(value) else easeInCubic(value)
    val shape = remember(morph) { PowerMorphShape(morph) }
    val primary = colors.primary
    val foreground = if (running) colors.onPrimary else colors.primary
    val fill = lerpColor(colors.surfaceContainerHigh, primary, value)
    val shadowColor = lerpColor(
        Color.Black.copy(alpha = 0.10f),
        primary.copy(alpha = 0.32f),
        value,
    )
    val shadowBlur = lerp(12f, 28f, value)
    Box(Modifier.fillMaxWidth().height(176.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(240.dp).height(176.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(lerp(148f, 172f, value).dp)
                    .background(primary.copy(alpha = lerp(0f, 0.10f, value)), shape),
            )
            Box(
                Modifier
                    .size(lerp(124f, 148f, value).dp)
                    .background(primary.copy(alpha = lerp(0.06f, 0.16f, value)), shape),
            )
            Box(
                Modifier
                    .size(lerp(92f, 100f, value).dp)
                    .shapeShadow(shape, fill, shadowColor, shadowBlur, 8f)
                    .background(fill, shape)
                    .clickable(
                        enabled = !busy,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, color = foreground),
                        onClick = onClick,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (busy) {
                    ComposeCircleLoading(color = foreground, size = 42f)
                } else {
                    TablerIcon(
                        glyph = if (running) {
                            ComposeGlyphs.BOLT_FILLED
                        } else {
                            ComposeGlyphs.PLAYER_PLAY_FILLED
                        },
                        size = 42f,
                        color = foreground,
                        styles = styles,
                    )
                }
            }
        }
    }
}

/** `buildHomeHeadline`：电源按钮 + 状态文案。 */
@Composable
internal fun HomeHeadlineView(
    headline: HomeHeadline,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    onTogglePower: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height((8 * textScale).dp))
        Box(Modifier.alpha(headline.powerOpacity)) {
            HomePowerButton(
                running = headline.running,
                busy = headline.busy,
                colors = colors,
                styles = styles,
                onClick = onTogglePower,
            )
        }
        if (headline.poem.isNotEmpty()) {
            Box(
                Modifier
                    .alpha(headline.poemOpacity)
                    .fillMaxWidth()
                    .padding(start = 32.dp, top = 20.dp, end = 32.dp, bottom = 4.dp),
            ) {
                ComposeText(
                    text = headline.poem,
                    style = styles.body(textScale, colors.onSurfaceVariant),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
