package com.haoze.diting.composeshared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * `Text` 的 Compose 复刻：Android `StaticLayout` 会为 CJK 回退字体保留比 `lineHeight`
 * 更高的最小行盒，这里把布局高度钳回 Flutter 的固定行高（`lineHeight * 行数`，
 * supporting 段落含拉丁字符时额外 +1dp），同时将自然行盒在目标行盒内居中，
 * 保持字形绘制位置不变；行高因此不再撑高双行列表与卡片。
 */
@Composable
internal fun ComposeText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    leading: Dp? = null,
    lineHeight: Float? = null,
) {
    if (lineHeight != null) {
        Box(
            modifier.height(lineHeight.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicText(
                text = text,
                style = style,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    val density = LocalDensity.current
    val size = style.fontSize.value
    val ratio = if (size > 0f) style.lineHeight.value / size else 0f
    val hasNonCjk = text.any { it.code < 0x2E80 && !it.isWhitespace() }
    val basePx = with(density) { (leading ?: style.lineHeight.toDp()).toPx() }
    val extraPx = with(density) {
        if (leading == null && hasNonCjk && size > 0f) 1.dp.toPx() else 0f
    }
    val exactModifier = if (basePx > 0f) {
        Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            if (placeable.height == 0) {
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            } else {
                val lines = max(1, (placeable.height / basePx).roundToInt())
                val target = (lines * basePx + extraPx).roundToInt()
                    .coerceIn(constraints.minHeight, constraints.maxHeight)
                layout(placeable.width, target) {
                    placeable.place(0, ((target - placeable.height) / 2f).roundToInt())
                }
            }
        }
    } else {
        Modifier
    }
    BasicText(
        text = text,
        modifier = modifier.then(exactModifier),
        style = style,
        maxLines = maxLines,
        overflow = overflow,
        softWrap = softWrap,
    )
}
