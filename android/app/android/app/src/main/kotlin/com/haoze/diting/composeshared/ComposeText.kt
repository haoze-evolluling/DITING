package com.haoze.diting.composeshared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * `Text` 的 Compose 复刻：Android `StaticLayout` 会为 CJK 回退字体保留比 `lineHeight`
 * 更高的最小行盒，这里把布局高度钳回 Flutter 的固定行高（`lineHeight * 行数`，
 * supporting 段落含拉丁字符时额外 +1dp），同时将自然行盒在目标行盒内居中，
 * 保持字形绘制位置不变；行高因此不再撑高双行列表与卡片。
 *
 * Flutter 端含拉丁字符的行会比纯 CJK 行高 1dp，因此多行且含拉丁字符的段落按行
 * 拆分渲染，逐行补上这 1dp，避免长法律文本累计偏移。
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
    textAlign: TextAlign? = null,
) {
    if (lineHeight != null) {
        Box(
            modifier.height(lineHeight.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicText(
                text = text,
                style = if (textAlign != null) style.copy(textAlign = textAlign) else style,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    val size = style.fontSize.value
    // Flutter 仅在中西文混排（多个字体回退 run）时行盒多 1dp；纯拉丁或纯中文不增加。
    val hasCjk = text.any { it.code >= 0x2E80 }
    val hasNonCjk = text.any { it.code < 0x2E80 && !it.isWhitespace() }
    val mixed = hasCjk && hasNonCjk
    if (leading == null &&
        textAlign == null &&
        mixed &&
        softWrap &&
        maxLines == Int.MAX_VALUE &&
        overflow == TextOverflow.Clip &&
        size > 0f &&
        style.lineHeight.value > 0f
    ) {
        ComposeMultilineLatinText(
            text = text,
            style = style,
            modifier = modifier,
        )
        return
    }
    ComposeMeasuredText(
        text = text,
        style = style,
        modifier = modifier,
        maxLines = maxLines,
        overflow = overflow,
        softWrap = softWrap,
        leading = leading,
        hasNonCjk = mixed,
        textAlign = textAlign,
    )
}

@Composable
private fun ComposeMeasuredText(
    text: String,
    style: TextStyle,
    modifier: Modifier,
    maxLines: Int,
    overflow: TextOverflow,
    softWrap: Boolean,
    leading: Dp?,
    hasNonCjk: Boolean,
    textAlign: TextAlign? = null,
) {
    val density = LocalDensity.current
    val size = style.fontSize.value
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
        style = if (textAlign != null) style.copy(textAlign = textAlign) else style,
        maxLines = maxLines,
        overflow = overflow,
        softWrap = softWrap,
    )
}

@Composable
private fun ComposeMultilineLatinText(
    text: String,
    style: TextStyle,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier) {
        val measureConstraints = constraints.copy(
            minHeight = 0,
            maxHeight = Constraints.Infinity,
        )
        val density = LocalDensity.current
        val fontResolver = LocalFontFamilyResolver.current
        val layoutDirection = LocalLayoutDirection.current
        val measurer = rememberTextMeasurer()
        val layoutResult = remember(
            text,
            style,
            measureConstraints,
            density,
            fontResolver,
            layoutDirection,
        ) {
            measurer.measure(
                text = AnnotatedString(text),
                style = style,
                overflow = TextOverflow.Clip,
                softWrap = true,
                maxLines = Int.MAX_VALUE,
                constraints = measureConstraints,
                layoutDirection = layoutDirection,
            )
        }
        if (layoutResult.lineCount <= 1) {
            ComposeMeasuredText(
                text = text,
                style = style,
                modifier = Modifier,
                maxLines = Int.MAX_VALUE,
                overflow = TextOverflow.Clip,
                softWrap = true,
                leading = null,
                hasNonCjk = true,
            )
            return@BoxWithConstraints
        }
        val basePx = with(density) { style.lineHeight.toDp().toPx() }
        val boostPx = with(density) { 1.dp.toPx() }
        val totalWidth = layoutResult.size.width
        val lineHeightPx = (basePx + boostPx).roundToInt()
        val baseHeightPx = basePx.roundToInt()
        val halfDpPx = with(density) { 0.5.dp.roundToPx() }
        val blockShiftPx = if (style.fontSize.value >= 14f) halfDpPx else -halfDpPx
        val lineStyle = style.copy(textAlign = TextAlign.Start)
        Column(
            Modifier
                .width(with(density) { totalWidth.toDp() })
                .offset { IntOffset(0, blockShiftPx) }
                .clearAndSetSemantics { this.text = AnnotatedString(text) },
        ) {
            for (index in 0 until layoutResult.lineCount) {
                val start = layoutResult.getLineStart(index)
                val rawEnd = layoutResult.getLineEnd(index, visibleEnd = false)
                val end = if (rawEnd > start && text[rawEnd - 1] == '\n') rawEnd - 1 else rawEnd
                val lineText = if (end >= start) text.substring(start, end) else ""
                val hasLatin = lineText.any { it.code < 0x2E80 && !it.isWhitespace() }
                val lineHeight = if (hasLatin) lineHeightPx else baseHeightPx
                val lineLeft = layoutResult.getLineLeft(index).roundToInt()
                Box(
                    Modifier
                        .width(with(density) { totalWidth.toDp() })
                        .height(with(density) { lineHeight.toDp() }),
                    contentAlignment = Alignment.TopStart,
                ) {
                    BasicText(
                        text = lineText,
                        modifier = Modifier
                            .offset { IntOffset(lineLeft, 0) }
                            .width(with(density) { totalWidth.toDp() }),
                        style = lineStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
