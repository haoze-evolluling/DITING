package com.haoze.diting.composeshared

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 原生 Compose 页面的设计令牌，逐项对应 Flutter 侧 `lib/ui` 中的度量与排版常量，
 * 修改时需与 Flutter 端保持一致。
 */
internal object ComposeTokens {
    // 顶栏：pageToolbarHeight / appBarActionSpace / appBarActionInset / TonalButtonSize
    const val PAGE_TOOLBAR_HEIGHT = 72f
    const val HEADER_OVERHANG = 16f
    const val HEADER_SCRIM_ALPHA = 0.96f
    const val HEADER_FADE_STEPS = 8
    const val TONAL_BUTTON_BAR = 44f
    const val TONAL_BUTTON_BAR_ICON = 24f
    const val TONAL_BUTTON_SECTION = 36f
    const val TONAL_BUTTON_SECTION_ICON = 20f
    const val TONAL_BUTTON_COMPACT = 32f
    const val APP_BAR_ACTION_SPACE = 4f
    const val APP_BAR_ACTION_GAP = 8f
    const val APP_BAR_ACTION_INSET = 16f
    const val APP_BAR_LEADING_WIDTH = TONAL_BUTTON_BAR + APP_BAR_ACTION_INSET * 2
    const val APP_BAR_TITLE_SPACING = 16f
    const val APP_BAR_TITLE_MAX_SCALE = 1.34f

    // 列表：metrics.dart / list_row.dart / list_selected.dart
    const val LIST_ROW_MIN_HEIGHT = 56f
    const val LIST_ROW_VERTICAL_PADDING = 10f
    const val LIST_LEADING_SLOT_WIDTH = 24f
    const val LIST_HORIZONTAL_TITLE_GAP = 16f
    const val LIST_CONTENT_PADDING_H = 16f
    const val LIST_MIN_TRAILING_WIDTH = 32f
    const val LIST_SEPARATOR_END_INDENT = 14f
    const val GROUPED_CARD_SEPARATOR_START = 16f
    const val LIST_ROW_ICON_SIZE = 20f
    const val LIST_CHEVRON_SIZE = 20f
    const val LIST_TWO_LINE_VERTICAL_PADDING = 10f
    const val APP_ICON_TILE_SIZE = 40f

    // 分组标题：listHeaderPaddingOf / ListHeader
    const val HEADER_PADDING_LEFT = 16f
    const val HEADER_PADDING_RIGHT = 16f
    const val HEADER_PADDING_TOP = 24f
    const val HEADER_PADDING_BOTTOM = 8f
    const val HEADER_LABEL_PADDING_H = 10f
    const val HEADER_LABEL_PADDING_V = 4f
    const val HEADER_ACTIONS_GAP = 6f
    const val HEADER_ROW_MIN_HEIGHT = 36f
    const val HEADER_ROW_SPACING = 12f

    // 圆角：AppCorner.standard
    const val CORNER_STANDARD = 24f
    const val CORNER_NONE = 0f

    // 交互：ElasticPress（navigation_dock_press.dart / navigation_dock.dart）
    /** `_pressGrowth`：按下时按面板最长边膨胀，上限为 `_maxPressGrowth` 像素。 */
    const val PRESS_GROWTH = 1f / 8f
    const val MAX_PRESS_GROWTH = 16f
    /** `_liftSnap`：轻点松手后仍先膨胀到该值再回弹。 */
    const val LIFT_SNAP = 0.975f
    /** `_pullLimit`：拖拽跟随的橡皮筋上限，按面板最短边取比例。 */
    const val PULL_LIMIT = 7f / 32f
    /** `_pullStretch`：拖拽时按位移比例拉伸。 */
    const val PULL_STRETCH = 0.5f
    /** `_pressSpring`：mass 1、stiffness 311、ratio 0.593。 */
    const val PRESS_SPRING_DAMPING = 0.593f
    const val PRESS_SPRING_STIFFNESS = 311f
    /** `_trackSpring`：`withDurationAndBounce(120ms)`，bounce 0 即临界阻尼。 */
    const val TRACK_SPRING_DAMPING = 1f
    const val TRACK_SPRING_MILLIS = 120f

    // 分隔线：CommonDivider
    const val DIVIDER_ALPHA = 0.14f

    /** `DockInsetScope.pageBottomGap`：列表底部与窗口底边的间距。 */
    const val PAGE_BOTTOM_GAP = 16f

    // 悬停：PressSurface 的 hover 叠加色（与 Flutter 侧对齐，Android 无悬停）
    const val HOVER_ALPHA = 0.04f

    // 开关：CommonSwitch
    const val SWITCH_TRACK_WIDTH = 52f
    const val SWITCH_TRACK_HEIGHT = 32f
    const val SWITCH_THUMB = 24f
    const val SWITCH_MID_THUMB_WIDTH = 34f
    const val SWITCH_MID_THUMB_HEIGHT = 22f
    const val SWITCH_HELD_THUMB = 40f
    const val SWITCH_INSET = 4f
    const val SWITCH_TOGGLE_MILLIS = 300
    const val SWITCH_PRESS_MILLIS = 150
    const val SWITCH_TAP_LIFT_MILLIS = 200

    // 滑块：slider.dart（CommonSlider）
    const val SLIDER_HEIGHT = 32f
    const val SLIDER_TRACK_HEIGHT = 4f
    const val SLIDER_THUMB_RADIUS = 10f

    // 复选框：AppCheckbox
    const val CHECKBOX_TARGET = 48f
    const val CHECKBOX_BOX = 18f
    const val CHECKBOX_PRESS_RADIUS = CHECKBOX_TARGET / 2 - 4f
    const val CHECKBOX_ANIMATION_MILLIS = 150

    // 弹窗菜单：popup.dart
    const val POPUP_SCREEN_MARGIN = 16f
    const val POPUP_ANCHOR_OVERLAP = 8f
    const val POPUP_AVOID_GAP = 8f
    const val POPUP_CARD_INSET = 8f
    const val POPUP_MIN_WIDTH = 160f
    const val POPUP_MAX_WIDTH = 280f
    const val POPUP_ITEM_ICON_SIZE = 20f
    const val POPUP_SUBMENU_ARROW_SIZE = 16f
    const val POPUP_ITEM_PADDING_H = 12f
    const val POPUP_ITEM_PADDING_V = 12f
    const val POPUP_ITEM_ARROW_PADDING_RIGHT = 8f
    const val POPUP_DIVIDER_HEIGHT = POPUP_CARD_INSET * 2 + 1f
    const val POPUP_DEFAULT_MAX_VISIBLE_ITEMS = 7

    // 对话框：dialog.dart
    const val DIALOG_ACTION_GAP = 8f
    const val DIALOG_ACTION_INSET = 16f
    const val DIALOG_ACTION_HEIGHT = 48f
    const val DIALOG_TEXT_INSET = 30f
    const val DIALOG_ALERT_WIDTH = 348f
    const val DIALOG_CONTENT_MAX_WIDTH = 300f
    const val DIALOG_INSET = 40f
    const val DIALOG_FIELD_INPUT_GAP = 4f
    const val DIALOG_PRESS_GROWTH = 4f
    const val DIALOG_PRESS_PULL = 3f
    const val DIALOG_TITLE_PADDING_TOP = 21f
    const val DIALOG_CONTENT_PADDING_BOTTOM = 20f
    const val DIALOG_FIELD_MIN_HEIGHT = 48f
    const val DIALOG_FIELD_PADDING_H = 10f

    // 文本输入：FormRowTextField
    const val FIELD_CURSOR_WIDTH = 2f
    const val FIELD_CARET_MARGIN = 1f + FIELD_CURSOR_WIDTH
    const val FIELD_TITLE_MAX_WIDTH_FACTOR = 0.5f
    const val FIELD_TITLE_SPACING = 16f
    const val FIELD_ACTION_ICON_SIZE = 20f

    // 提示条：banner.dart / banner_view.dart
    const val BANNER_GAP = 8f
    const val BANNER_INSET = 8f
    const val BANNER_MAX_WIDTH = 556f
    const val BANNER_MIN_HEIGHT = 52f
    const val BANNER_PADDING_H = 18f
    const val BANNER_PADDING_V = 12f
    const val BANNER_EXIT_MILLIS = 170

    // 搜索框：search_field.dart（Flutter 前缀图标盒居中后实际内缩 16.5 / 45.5）
    const val SEARCH_GLYPH_INSET = 16.5f
    const val SEARCH_TEXT_INSET = 45.5f
    const val SEARCH_CLEAR_REACH = 49f
    const val SEARCH_CLEAR_SIZE = 24f
    const val SEARCH_HEIGHT = 44f
    const val SEARCH_DEBOUNCE_MILLIS = 250L
    const val SEARCH_PADDING_TOP = 12f

    // 空状态
    const val EMPTY_STATE_MIN_HEIGHT = 240f

    // 排版：AppTextRole
    const val PAGE_TITLE_SIZE = 24f
    const val PAGE_TITLE_LEADING = 30f
    const val PAGE_TITLE_WEIGHT = 600

    const val SECTION_TITLE_SIZE = 20f
    const val SECTION_TITLE_LEADING = 26f
    const val SECTION_TITLE_WEIGHT = 600

    const val CARD_TITLE_SIZE = 17f
    const val CARD_TITLE_LEADING = 22f
    const val CARD_TITLE_WEIGHT = 600

    const val ROW_TITLE_SIZE = 17f
    const val ROW_TITLE_LEADING = 22f
    const val ROW_TITLE_WEIGHT = 400

    const val SECTION_LABEL_SIZE = 13f
    const val SECTION_LABEL_LEADING = 18f
    const val SECTION_LABEL_WEIGHT = 600

    const val BODY_SIZE = 15f
    const val BODY_LEADING = 22f
    const val BODY_WEIGHT = 400
    const val BODY_STRONG_WEIGHT = 600

    const val SUPPORTING_SIZE = 13f
    const val SUPPORTING_LEADING = 18f

    const val CAPTION_SIZE = 12f
    const val CAPTION_LEADING = 16f

    const val MICRO_SIZE = 11f
    const val MICRO_LEADING = 14f

    // 底栏标签：AppTextRole.dockLabel
    const val DOCK_LABEL_SIZE = 10f
    const val DOCK_LABEL_LEADING = 14.5f

    // 仪表盘数字：AppTextRole.metric* / numeric
    const val METRIC_LARGE_SIZE = 28f
    const val METRIC_LARGE_LEADING = 34f
    const val METRIC_MEDIUM_SIZE = 22f
    const val METRIC_MEDIUM_LEADING = 28f
    const val METRIC_SMALL_SIZE = 20f
    const val METRIC_SMALL_LEADING = 26f
    const val METRIC_COMPACT_SIZE = 17f
    const val METRIC_COMPACT_LEADING = 22f
    const val METRIC_UNIT_SIZE = 13f
    const val METRIC_UNIT_LEADING = 18f
    const val NUMERIC_SIZE = 13f
    const val NUMERIC_LEADING = 18f

    const val BUTTON_SIZE = 15f
    const val BUTTON_LEADING = 20f
    const val BUTTON_WEIGHT = 600

    const val LABEL_LARGE_SIZE = 14f
    const val LABEL_LARGE_LEADING = 20f
    const val LABEL_LARGE_WEIGHT = 500

    const val BADGE_SIZE = 12f
    const val BADGE_LEADING = 16f
    const val BADGE_WEIGHT = 600

    /** `1.mAp(context)`：字号缩放对间距只施加一半影响，且不会超过 1 倍。 */
    fun adaptiveScale(textScale: Float): Float =
        min(1f + (textScale - 1f) * 0.5f, 1f)

    /** `1.ap(context)`：字号缩放对间距施加一半影响。 */
    fun apScale(textScale: Float): Float = 1f + (textScale - 1f) * 0.5f

    fun titleScale(textScale: Float): Float = min(textScale, APP_BAR_TITLE_MAX_SCALE)

    /** ListHeader 的外边距，已扣除动作按钮造成的 overhang。 */
    fun headerPadding(textScale: Float): HeaderPadding {
        val scale = adaptiveScale(textScale)
        val lineHeight = SECTION_LABEL_LEADING * textScale
        val overhang = (HEADER_ROW_MIN_HEIGHT - lineHeight) / 2f
        return HeaderPadding(
            left = HEADER_PADDING_LEFT * scale,
            top = max(0f, HEADER_PADDING_TOP * scale - overhang),
            right = HEADER_PADDING_RIGHT * scale,
            bottom = max(HEADER_ACTIONS_GAP, HEADER_PADDING_BOTTOM * scale - overhang),
        )
    }

    fun headerLabelPaddingH(textScale: Float): Float = HEADER_LABEL_PADDING_H * adaptiveScale(textScale)

    fun headerLabelPaddingV(textScale: Float): Float = HEADER_LABEL_PADDING_V * adaptiveScale(textScale)

    /** listRowExtent(titleHeight: 22 * textScale)：单行条目高度。 */
    fun rowHeight(textScale: Float): Float =
        max(LIST_ROW_MIN_HEIGHT, ROW_TITLE_LEADING * textScale + 2 * LIST_ROW_VERTICAL_PADDING)

    /**
     * listRowExtent(titleHeight, subtitleHeight)：双行条目高度。
     * 副标题包含拉丁字符/数字时，Flutter 段落实际高度为 19dp（22 + 19 + 20 = 61dp）；
     * 纯中文副标题仍为 18dp（22 + 18 + 20 = 60dp）。
     */
    fun twoLineRowHeight(textScale: Float, extraLatinLine: Boolean = false): Float = max(
        LIST_ROW_MIN_HEIGHT,
        (ROW_TITLE_LEADING + SUPPORTING_LEADING + if (extraLatinLine) 1f else 0f) * textScale +
            2 * LIST_TWO_LINE_VERTICAL_PADDING,
    )

    /** 与 `_RenderListRowSeparator._thickness` 相同的发丝线宽度（单位 dp）。 */
    fun dividerThickness(density: Float): Float {
        val pixels = (density * 0.75f).roundToInt()
        val resolved = if (pixels < 1) 1 else pixels
        return resolved / density
    }

    fun pageTitleColor(color: Color): Color = color

    /** 列表行内边距（水平）。 */
    val rowContentPadding: Float = LIST_CONTENT_PADDING_H
}

internal data class HeaderPadding(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)
