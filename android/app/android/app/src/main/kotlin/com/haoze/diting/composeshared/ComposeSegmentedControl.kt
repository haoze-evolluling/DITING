package com.haoze.diting.composeshared

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val SEGMENT_INSET = 4f
private const val SEGMENT_HEIGHT = 44f
private const val THUMB_HEIGHT = 36f

/**
 * `SegmentedControl` 的 Compose 复刻：卡片色轨道、主色滑块（内缩 4）、
 * 选中标签为 bodyStrong/onPrimary，未选中为 body/onSurfaceVariant。
 */
@Composable
internal fun <T> ComposeSegmentedControl(
    segments: List<Pair<T, String>>,
    value: T,
    onChanged: (T) -> Unit,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    track: Color = colors.card,
) {
    if (segments.isEmpty()) return
    val density = LocalDensity.current
    val pill = remember { RoundedCornerShape(percent = 50) }
    val count = segments.size
    val selectedIndex = segments.indexOfFirst { it.first == value }.coerceAtLeast(0)
    val scope = rememberCoroutineScope()

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(SEGMENT_HEIGHT.dp),
    ) {
        val controlWidthPx = with(density) { maxWidth.toPx() }
        val insetPx = with(density) { SEGMENT_INSET.dp.toPx() }
        val segmentWidthPx = (controlWidthPx - 2 * insetPx) / count
        val restingX = insetPx + selectedIndex * segmentWidthPx
        val thumbX = remember { Animatable(restingX) }
        var dragging by remember { mutableStateOf(false) }
        var dragX by remember { mutableStateOf(restingX) }

        LaunchedEffect(restingX, dragging) {
            if (!dragging) {
                thumbX.animateTo(
                    targetValue = restingX,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .clip(pill)
                .background(track)
                .pointerInput(controlWidthPx, segmentWidthPx, count) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            dragX = offset.x.coerceIn(insetPx, controlWidthPx - insetPx)
                            scope.launch { thumbX.snapTo(dragX) }
                        },
                        onDragEnd = {
                            val index = (((dragX - insetPx) / segmentWidthPx).toInt())
                                .coerceIn(0, count - 1)
                            dragging = false
                            if (segments[index].first != value) {
                                onChanged(segments[index].first)
                            }
                        },
                        onDragCancel = { dragging = false },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val min = insetPx + segmentWidthPx / 2
                            val max = controlWidthPx - insetPx - segmentWidthPx / 2
                            dragX = (dragX + dragAmount).coerceIn(min, max)
                            scope.launch { thumbX.snapTo(dragX) }
                        },
                    )
                },
        ) {
            Box(
                Modifier
                    .offset { IntOffset(thumbX.value.roundToInt(), insetPx.roundToInt()) }
                    .width(with(density) { segmentWidthPx.toDp() })
                    .height(THUMB_HEIGHT.dp)
                    .clip(pill)
                    .background(colors.primary),
            )
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(SEGMENT_INSET.dp),
            ) {
                segments.forEachIndexed { index, (option, label) ->
                    val selected = index == selectedIndex
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(pill)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = colors.onSurface, bounded = true),
                                onClick = { if (option != value) onChanged(option) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        val labelOffset = if (label.any { it.code >= 0x2E80 }) 0.5f * textScale else 0f
                        ComposeText(
                            text = label,
                            modifier = Modifier.offset(y = labelOffset.dp),
                            style = (if (selected) {
                                styles.body(textScale, colors.onPrimary, strong = true)
                            } else {
                                styles.body(textScale, colors.onSurfaceVariant)
                            }).copy(textAlign = TextAlign.Center),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
