package com.haoze.diting.composeshared

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Flutter `CommonSlider` 的原生实现：高 32、轨道 4、滑块半径 10，
 * 无 overlay / tick mark，轨道两端各留出滑块半径。
 */
@Composable
internal fun ComposeSlider(
    value: Float,
    onChanged: (Float) -> Unit,
    colors: ComposeColors,
    modifier: Modifier = Modifier,
    min: Float = 0f,
    max: Float = 1f,
    divisions: Int? = null,
) {
    val density = LocalDensity.current
    val range = (max - min).let { if (it > 0f) it else 1f }
    val fraction = ((value.coerceIn(min, max) - min) / range).coerceIn(0f, 1f)

    fun snap(f: Float): Float {
        val raw = min + f * range
        if (divisions == null || divisions <= 0) return raw
        val step = range / divisions
        val snapped = ((raw - min) / step).roundToInt() * step + min
        return snapped.coerceIn(min, max)
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(ComposeTokens.SLIDER_HEIGHT.dp)
            .pointerInput(min, max, divisions, density.density) {
                val inset = ComposeTokens.SLIDER_THUMB_RADIUS * density.density
                fun valueAt(x: Float): Float {
                    val usable = size.width - 2f * inset
                    val f = if (usable <= 0f) 0f else ((x - inset) / usable).coerceIn(0f, 1f)
                    return snap(f)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    onChanged(valueAt(down.position.x))
                    down.consume()
                    drag(down.id) { change ->
                        onChanged(valueAt(change.position.x))
                        change.consume()
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxWidth().height(ComposeTokens.SLIDER_HEIGHT.dp)) {
            val inset = ComposeTokens.SLIDER_THUMB_RADIUS.dp.toPx()
            val trackHeight = ComposeTokens.SLIDER_TRACK_HEIGHT.dp.toPx()
            val trackWidth = size.width - 2f * inset
            if (trackWidth <= 0f) return@Canvas
            val centerY = size.height / 2f
            val top = centerY - trackHeight / 2f
            val thumbX = inset + fraction * trackWidth
            val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            drawRoundRect(
                color = colors.primary.copy(alpha = 0.2f),
                topLeft = Offset(inset, top),
                size = Size(trackWidth, trackHeight),
                cornerRadius = radius,
            )
            if (thumbX > inset) {
                drawRoundRect(
                    color = colors.primary,
                    topLeft = Offset(inset, top),
                    size = Size(thumbX - inset, trackHeight),
                    cornerRadius = radius,
                )
            }
            drawCircle(
                color = colors.primary,
                radius = ComposeTokens.SLIDER_THUMB_RADIUS.dp.toPx(),
                center = Offset(thumbX, centerY),
            )
        }
    }
}
