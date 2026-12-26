package com.haoze.diting.composeshared

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 与 Flutter 侧 `AppTextRole` 对齐的文本样式，供所有原生 Compose 页面复用。
 */
@Immutable
internal class ComposeTextStyles(
    private val textFamily: FontFamily?,
    private val iconFamily: FontFamily?,
    private val localeList: androidx.compose.ui.text.intl.LocaleList? = null,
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
        localeList = localeList,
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

    fun pageTitle(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.PAGE_TITLE_SIZE,
        leading = ComposeTokens.PAGE_TITLE_LEADING,
        weight = ComposeTokens.PAGE_TITLE_WEIGHT,
        scale = textScale,
        color = color,
    )

    fun sectionTitle(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.SECTION_TITLE_SIZE,
        leading = ComposeTokens.SECTION_TITLE_LEADING,
        weight = ComposeTokens.SECTION_TITLE_WEIGHT,
        scale = textScale,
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

    fun micro(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.MICRO_SIZE,
        leading = ComposeTokens.MICRO_LEADING,
        weight = 400,
        scale = textScale,
        color = color,
    )

    /** `AppTextRole.dockLabel`：10sp / 14.5sp、字重 500，用于底部 dock 标签。 */
    fun dockLabel(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.DOCK_LABEL_SIZE,
        leading = ComposeTokens.DOCK_LABEL_LEADING,
        weight = 500,
        scale = textScale,
        color = color,
    )

    private fun metric(
        size: Float,
        leading: Float,
        weight: Int,
        textScale: Float,
        color: Color,
    ): TextStyle = style(size, leading, weight, textScale, color).copy(
        letterSpacing = (-0.02f * size * textScale).sp,
        fontFeatureSettings = "tnum",
    )

    /** `AppTextRole.metricLarge`：28 / 34、字重 700。 */
    fun metricLarge(textScale: Float, color: Color): TextStyle =
        metric(ComposeTokens.METRIC_LARGE_SIZE, ComposeTokens.METRIC_LARGE_LEADING, 700, textScale, color)

    /** `AppTextRole.metricMedium`：22 / 28、字重 700。 */
    fun metricMedium(textScale: Float, color: Color): TextStyle =
        metric(ComposeTokens.METRIC_MEDIUM_SIZE, ComposeTokens.METRIC_MEDIUM_LEADING, 700, textScale, color)

    /** `AppTextRole.metricSmall`：20 / 26、字重 700。 */
    fun metricSmall(textScale: Float, color: Color): TextStyle =
        metric(ComposeTokens.METRIC_SMALL_SIZE, ComposeTokens.METRIC_SMALL_LEADING, 700, textScale, color)

    /** `AppTextRole.metricCompact`：17 / 22、字重 700。 */
    fun metricCompact(textScale: Float, color: Color): TextStyle =
        metric(ComposeTokens.METRIC_COMPACT_SIZE, ComposeTokens.METRIC_COMPACT_LEADING, 700, textScale, color)

    /** `AppTextRole.metricUnit`：13 / 18、字重 600、等宽数字。 */
    fun metricUnit(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.METRIC_UNIT_SIZE,
        leading = ComposeTokens.METRIC_UNIT_LEADING,
        weight = 600,
        scale = textScale,
        color = color,
    ).copy(fontFeatureSettings = "tnum")

    /** `AppTextRole.numeric`：13 / 18、等宽数字。 */
    fun numeric(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.NUMERIC_SIZE,
        leading = ComposeTokens.NUMERIC_LEADING,
        weight = 400,
        scale = textScale,
        color = color,
    ).copy(fontFeatureSettings = "tnum")

    fun bodyReading(textScale: Float, color: Color): TextStyle = style(
        size = 17f,
        leading = 26f,
        weight = 400,
        scale = textScale,
        color = color,
    )

    fun legalText(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.SUPPORTING_SIZE,
        leading = 22f,
        weight = 400,
        scale = textScale,
        color = color,
    )

    fun code(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.SUPPORTING_SIZE,
        leading = 20f,
        weight = 400,
        scale = textScale,
        color = color,
    ).copy(fontFeatureSettings = "tnum")

    fun button(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.BUTTON_SIZE,
        leading = ComposeTokens.BUTTON_LEADING,
        weight = ComposeTokens.BUTTON_WEIGHT,
        scale = textScale,
        color = color,
    )

    fun labelLarge(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.LABEL_LARGE_SIZE,
        leading = ComposeTokens.LABEL_LARGE_LEADING,
        weight = ComposeTokens.LABEL_LARGE_WEIGHT,
        scale = textScale,
        color = color,
    )

    fun badge(textScale: Float, color: Color): TextStyle = style(
        size = ComposeTokens.BADGE_SIZE,
        leading = ComposeTokens.BADGE_LEADING,
        weight = ComposeTokens.BADGE_WEIGHT,
        scale = textScale,
        color = color,
    ).copy(fontFeatureSettings = "tnum")

    fun icon(size: Float, color: Color): TextStyle = TextStyle(
        fontFamily = iconFamily,
        fontSize = size.sp,
        lineHeight = size.sp,
        letterSpacing = 0.sp,
        color = color,
        localeList = localeList,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Proportional,
            trim = LineHeightStyle.Trim.None,
        ),
    )
}

/**
 * 行标题（17sp/22sp）在中文回退字体下 Android 行盒高于 Flutter 的固定 22sp 行高，
 * 视觉上会下沉约 1.5dp；仅对包含 CJK 字形的文本做等量上移以保持基线一致。
 */
internal fun cjkRowTitleOffset(text: String, textScale: Float): Dp {
    val hasCjk = text.any { it.code >= 0x2E80 }
    if (!hasCjk) return 0.dp
    val hasLatin = text.any { it.code < 0x2E80 && it.isLetterOrDigit() }
    val dp = if (hasLatin) -1.5f else -0.5f
    return (dp * textScale).dp
}

/** 13sp/17sp 半粗中文标题在 Android 行盒中约下沉 0.5dp 的光学修正。 */
internal fun cjkLabelOffset(text: String, textScale: Float): Dp {
    val hasCjk = text.any { it.code >= 0x2E80 }
    return if (hasCjk) (-0.5f * textScale).dp else 0.dp
}
