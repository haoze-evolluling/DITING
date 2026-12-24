package com.haoze.diting.composeshared

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

/**
 * 与 Flutter 侧 `AppTextRole` 对齐的文本样式，供所有原生 Compose 页面复用。
 */
@Immutable
internal class ComposeTextStyles(
    private val textFamily: FontFamily?,
    private val iconFamily: FontFamily?,
) {
    private fun style(
        size: Float,
        leading: Float,
        weight: Int,
        scale: Float,
        color: Color,
    ): TextStyle = TextStyle(
        fontFamily = textFamily,
        fontSize = (size * scale).sp,
        lineHeight = (leading * scale).sp,
        fontWeight = FontWeight(weight),
        letterSpacing = 0.sp,
        color = color,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Proportional,
            trim = LineHeightStyle.Trim.None,
        ),
    )

    fun appBarTitle(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.PAGE_TITLE_SIZE,
        leading = ComposeTokens.PAGE_TITLE_LEADING,
        weight = ComposeTokens.PAGE_TITLE_WEIGHT,
        scale = ComposeTokens.titleScale(textScale),
        color = color,
    )

    fun appBarCompactTitle(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.CARD_TITLE_SIZE,
        leading = ComposeTokens.CARD_TITLE_LEADING,
        weight = ComposeTokens.CARD_TITLE_WEIGHT,
        scale = ComposeTokens.titleScale(textScale),
        color = color,
    )

    fun sectionLabel(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.SECTION_LABEL_SIZE,
        leading = ComposeTokens.SECTION_LABEL_LEADING,
        weight = ComposeTokens.SECTION_LABEL_WEIGHT,
        scale = textScale,
        color = color,
    )

    fun rowTitle(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.ROW_TITLE_SIZE,
        leading = ComposeTokens.ROW_TITLE_LEADING,
        weight = ComposeTokens.ROW_TITLE_WEIGHT,
        scale = textScale,
        color = color,
    )

    fun cardTitle(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.CARD_TITLE_SIZE,
        leading = ComposeTokens.CARD_TITLE_LEADING,
        weight = ComposeTokens.CARD_TITLE_WEIGHT,
        scale = textScale,
        color = color,
    )

    fun body(textScale: Float, color: Color, strong: Boolean = false): TextStyle = style(
        size = ComposeTokens.BODY_SIZE,
        leading = ComposeTokens.BODY_LEADING,
        weight = if (strong) ComposeTokens.BODY_STRONG_WEIGHT else ComposeTokens.BODY_WEIGHT,
        scale = textScale,
        color = color,
    )

    fun supporting(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.SUPPORTING_SIZE,
        leading = ComposeTokens.SUPPORTING_LEADING,
        weight = 400,
        scale = textScale,
        color = color,
    )

    fun caption(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.CAPTION_SIZE,
        leading = ComposeTokens.CAPTION_LEADING,
        weight = 400,
        scale = textScale,
        color = color,
    )

    fun button(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.BUTTON_SIZE,
        leading = ComposeTokens.BUTTON_LEADING,
        weight = ComposeTokens.BUTTON_WEIGHT,
        scale = textScale,
        color = color,
    )

    fun badge(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.BADGE_SIZE,
        leading = ComposeTokens.BADGE_LEADING,
        weight = ComposeTokens.BADGE_WEIGHT,
        scale = textScale,
        color = color,
    )

    fun icon(size: Float, color: Color): TextStyle = TextStyle(
        fontFamily = iconFamily,
        fontSize = size.sp,
        lineHeight = size.sp,
        letterSpacing = 0.sp,
        color = color,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Proportional,
            trim = LineHeightStyle.Trim.None,
        ),
    )
}
