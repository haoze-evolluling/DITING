package com.haoze.diting.composeshared

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/**
 * 可拖拽重排的分组卡片列表（`ReorderableListView` + `ReorderDragHandle`）。
 *
 * 与 [ComposeCardList] 一致地管理首尾圆角与按下隐藏分隔线；拖拽中的条目按
 * `commonProxyDecorator` 放大 1.02 并抬升阴影，其余条目动画让位。
 * 传入 [header] 时首行作为固定表头（仅上圆角），重排索引只覆盖可拖拽条目。
 */
@Composable
internal fun ComposeReorderableCardList(
    count: Int,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onReorder: (oldIndex: Int, newIndex: Int) -> Unit,
    row: @Composable (
        index: Int,
        topRadius: Float,
        bottomRadius: Float,
        separatorVisible: Boolean,
        onPressedChange: (Boolean) -> Unit,
        dragHandle: @Composable () -> Unit,
    ) -> Unit,
) {
    val density = LocalDensity.current
    val heights = remember(count) { mutableStateMapOf<Int, Int>() }
    var pressedIndex by remember(count) { mutableStateOf(-1) }
    var dragIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }

    fun slotCenter(index: Int): Float {
        var top = 0f
        for (i in 0 until index) top += (heights[i] ?: 0).toFloat()
        return top + (heights[index] ?: 0) / 2f
    }

    fun targetIndex(from: Int, offset: Float): Int {
        val center = slotCenter(from) + offset
        var best = from
        var bestDistance = Float.MAX_VALUE
        for (i in 0 until count) {
            val distance = kotlin.math.abs(slotCenter(i) - center)
            if (distance < bestDistance) {
                bestDistance = distance
                best = i
            }
        }
        return best
    }

    val currentDrag = dragIndex
    val target = if (currentDrag == null) null else targetIndex(currentDrag, dragOffset)

    Column(modifier.fillMaxWidth()) {
        if (header != null) header()
        for (index in 0 until count) {
            val isFirst = index == 0 && header == null
            val isLast = index == count - 1
            val topRadius = if (isFirst) ComposeTokens.CORNER_STANDARD else 0f
            val bottomRadius = if (isLast) ComposeTokens.CORNER_STANDARD else 0f
            val dragging = currentDrag == index
            val shift = when {
                currentDrag == null || target == null || dragging -> 0f
                currentDrag < target && index in (currentDrag + 1)..target ->
                    -(heights[currentDrag] ?: 0).toFloat()
                currentDrag > target && index in target until currentDrag ->
                    (heights[currentDrag] ?: 0).toFloat()
                else -> 0f
            }
            val animatedShift by animateFloatAsState(
                targetValue = shift,
                animationSpec = tween(
                    durationMillis = REORDER_SHIFT_MILLIS,
                    easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f),
                ),
                label = "reorder-shift",
            )
            val separatorVisible = !isLast && pressedIndex != index && pressedIndex != index + 1 &&
                currentDrag != index
            val liftShape = remember(density) {
                val radius = ComposeTokens.CORNER_STANDARD * density.density
                RoundedSuperellipseShape(radius, radius, radius, radius)
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { heights[index] = it.height }
                    .then(if (dragging) Modifier.zIndex(1f) else Modifier)
                    .then(
                        if (dragging) {
                            Modifier
                                .shadow(elevation = REORDER_LIFT_ELEVATION.dp, shape = liftShape)
                                .graphicsLayer {
                                    translationY = dragOffset
                                    scaleX = REORDER_LIFT_SCALE
                                    scaleY = REORDER_LIFT_SCALE
                                }
                        } else {
                            Modifier.graphicsLayer { translationY = animatedShift }
                        },
                    )
                    .then(
                        if (enabled) {
                            Modifier.pointerInput(index, count) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        dragIndex = index
                                        dragOffset = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                    },
                                    onDragEnd = {
                                        val to = targetIndex(index, dragOffset)
                                        dragIndex = null
                                        dragOffset = 0f
                                        if (to != index) onReorder(index, to)
                                    },
                                    onDragCancel = {
                                        dragIndex = null
                                        dragOffset = 0f
                                    },
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                row(
                    index,
                    topRadius,
                    bottomRadius,
                    separatorVisible,
                    { pressed ->
                        pressedIndex = when {
                            pressed -> index
                            pressedIndex == index -> -1
                            else -> pressedIndex
                        }
                    },
                ) {
                    ComposeDragHandle(
                        colors = colors,
                        styles = styles,
                        modifier = if (enabled) {
                            Modifier.pointerInput(index, count) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragIndex = index
                                        dragOffset = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                    },
                                    onDragEnd = {
                                        val to = targetIndex(index, dragOffset)
                                        dragIndex = null
                                        dragOffset = 0f
                                        if (to != index) onReorder(index, to)
                                    },
                                    onDragCancel = {
                                        dragIndex = null
                                        dragOffset = 0f
                                    },
                                )
                            }
                        } else {
                            Modifier
                        },
                    )
                }
            }
        }
    }
}

/** 拖拽手柄（`ReorderDragHandle`：48dp 点击区域 + 24dp `grip_vertical` 图标）。 */
@Composable
internal fun ComposeDragHandle(
    colors: ComposeColors,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.size(REORDER_HANDLE_SIZE.dp),
        contentAlignment = Alignment.Center,
    ) {
        TablerIcon(
            glyph = ComposeGlyphs.GRIP_VERTICAL,
            size = 24f,
            color = colors.onSurfaceVariant,
            styles = styles,
        )
    }
}

private const val REORDER_HANDLE_SIZE = 48f
private const val REORDER_LIFT_SCALE = 1.02f
private const val REORDER_LIFT_ELEVATION = 6f
private const val REORDER_SHIFT_MILLIS = 250
