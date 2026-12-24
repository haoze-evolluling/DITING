package com.haoze.diting.othersettings

import com.haoze.diting.composeshared.ComposeTokens

/**
 * 兼容旧测试与页面引用的设计令牌别名；权威定义位于 [ComposeTokens]。
 */
internal object OtherSettingsTokens {
    const val PAGE_TOOLBAR_HEIGHT = ComposeTokens.PAGE_TOOLBAR_HEIGHT
    const val HEADER_OVERHANG = ComposeTokens.HEADER_OVERHANG
    const val HEADER_SCRIM_ALPHA = ComposeTokens.HEADER_SCRIM_ALPHA
    const val HEADER_FADE_STEPS = ComposeTokens.HEADER_FADE_STEPS
    const val TONAL_BUTTON_BAR = ComposeTokens.TONAL_BUTTON_BAR
    const val TONAL_BUTTON_BAR_ICON = ComposeTokens.TONAL_BUTTON_BAR_ICON
    const val APP_BAR_ACTION_SPACE = ComposeTokens.APP_BAR_ACTION_SPACE
    const val APP_BAR_ACTION_GAP = ComposeTokens.APP_BAR_ACTION_GAP
    const val APP_BAR_ACTION_INSET = ComposeTokens.APP_BAR_ACTION_INSET
    const val APP_BAR_LEADING_WIDTH = ComposeTokens.APP_BAR_LEADING_WIDTH
    const val APP_BAR_TITLE_SPACING = ComposeTokens.APP_BAR_TITLE_SPACING
    const val APP_BAR_TITLE_MAX_SCALE = ComposeTokens.APP_BAR_TITLE_MAX_SCALE

    const val LIST_ROW_MIN_HEIGHT = ComposeTokens.LIST_ROW_MIN_HEIGHT
    const val LIST_ROW_VERTICAL_PADDING = ComposeTokens.LIST_ROW_VERTICAL_PADDING
    const val LIST_LEADING_SLOT_WIDTH = ComposeTokens.LIST_LEADING_SLOT_WIDTH
    const val LIST_HORIZONTAL_TITLE_GAP = ComposeTokens.LIST_HORIZONTAL_TITLE_GAP
    const val LIST_CONTENT_PADDING_H = ComposeTokens.LIST_CONTENT_PADDING_H
    const val LIST_MIN_TRAILING_WIDTH = ComposeTokens.LIST_MIN_TRAILING_WIDTH
    const val LIST_SEPARATOR_END_INDENT = ComposeTokens.LIST_SEPARATOR_END_INDENT
    const val LIST_ROW_ICON_SIZE = ComposeTokens.LIST_ROW_ICON_SIZE
    const val LIST_CHEVRON_SIZE = ComposeTokens.LIST_CHEVRON_SIZE

    const val HEADER_PADDING_LEFT = ComposeTokens.HEADER_PADDING_LEFT
    const val HEADER_PADDING_RIGHT = ComposeTokens.HEADER_PADDING_RIGHT
    const val HEADER_PADDING_TOP = ComposeTokens.HEADER_PADDING_TOP
    const val HEADER_PADDING_BOTTOM = ComposeTokens.HEADER_PADDING_BOTTOM
    const val HEADER_LABEL_PADDING_H = ComposeTokens.HEADER_LABEL_PADDING_H
    const val HEADER_LABEL_PADDING_V = ComposeTokens.HEADER_LABEL_PADDING_V
    const val HEADER_ACTIONS_GAP = ComposeTokens.HEADER_ACTIONS_GAP
    const val HEADER_ROW_MIN_HEIGHT = ComposeTokens.HEADER_ROW_MIN_HEIGHT
    const val HEADER_ROW_SPACING = ComposeTokens.HEADER_ROW_SPACING

    const val CORNER_STANDARD = ComposeTokens.CORNER_STANDARD

    const val PRESS_GROWTH = ComposeTokens.PRESS_GROWTH
    const val MAX_PRESS_GROWTH = ComposeTokens.MAX_PRESS_GROWTH
    const val LIFT_SNAP = ComposeTokens.LIFT_SNAP
    const val PULL_LIMIT = ComposeTokens.PULL_LIMIT
    const val PULL_STRETCH = ComposeTokens.PULL_STRETCH
    const val PRESS_SPRING_DAMPING = ComposeTokens.PRESS_SPRING_DAMPING
    const val PRESS_SPRING_STIFFNESS = ComposeTokens.PRESS_SPRING_STIFFNESS
    const val TRACK_SPRING_DAMPING = ComposeTokens.TRACK_SPRING_DAMPING
    const val TRACK_SPRING_MILLIS = ComposeTokens.TRACK_SPRING_MILLIS

    const val DIVIDER_ALPHA = ComposeTokens.DIVIDER_ALPHA
    const val PAGE_BOTTOM_GAP = ComposeTokens.PAGE_BOTTOM_GAP
    const val HOVER_ALPHA = ComposeTokens.HOVER_ALPHA

    const val PAGE_TITLE_SIZE = ComposeTokens.PAGE_TITLE_SIZE
    const val PAGE_TITLE_LEADING = ComposeTokens.PAGE_TITLE_LEADING
    const val PAGE_TITLE_WEIGHT = ComposeTokens.PAGE_TITLE_WEIGHT
    const val CARD_TITLE_SIZE = ComposeTokens.CARD_TITLE_SIZE
    const val CARD_TITLE_LEADING = ComposeTokens.CARD_TITLE_LEADING
    const val CARD_TITLE_WEIGHT = ComposeTokens.CARD_TITLE_WEIGHT
    const val ROW_TITLE_SIZE = ComposeTokens.ROW_TITLE_SIZE
    const val ROW_TITLE_LEADING = ComposeTokens.ROW_TITLE_LEADING
    const val ROW_TITLE_WEIGHT = ComposeTokens.ROW_TITLE_WEIGHT
    const val SECTION_LABEL_SIZE = ComposeTokens.SECTION_LABEL_SIZE
    const val SECTION_LABEL_LEADING = ComposeTokens.SECTION_LABEL_LEADING
    const val SECTION_LABEL_WEIGHT = ComposeTokens.SECTION_LABEL_WEIGHT

    fun adaptiveScale(textScale: Float): Float = ComposeTokens.adaptiveScale(textScale)

    fun titleScale(textScale: Float): Float = ComposeTokens.titleScale(textScale)

    fun headerPadding(textScale: Float): com.haoze.diting.composeshared.HeaderPadding =
        ComposeTokens.headerPadding(textScale)

    fun headerLabelPaddingH(textScale: Float): Float = ComposeTokens.headerLabelPaddingH(textScale)

    fun headerLabelPaddingV(textScale: Float): Float = ComposeTokens.headerLabelPaddingV(textScale)

    fun rowHeight(textScale: Float): Float = ComposeTokens.rowHeight(textScale)

    fun dividerThickness(density: Float): Float = ComposeTokens.dividerThickness(density)
}

/** Tabler Icons 码位别名；权威定义位于 `ComposeGlyphs`。 */
internal object TablerGlyphs {
    const val TOOL = com.haoze.diting.composeshared.ComposeGlyphs.TOOL
    const val STACK_2 = com.haoze.diting.composeshared.ComposeGlyphs.STACK_2
    const val INFO_CIRCLE = com.haoze.diting.composeshared.ComposeGlyphs.INFO_CIRCLE
    const val LANGUAGE = com.haoze.diting.composeshared.ComposeGlyphs.LANGUAGE
    const val CHEVRON_RIGHT = com.haoze.diting.composeshared.ComposeGlyphs.CHEVRON_RIGHT
    const val CHEVRON_LEFT = com.haoze.diting.composeshared.ComposeGlyphs.CHEVRON_LEFT
}
