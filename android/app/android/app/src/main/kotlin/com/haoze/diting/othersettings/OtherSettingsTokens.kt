package com.haoze.diting.othersettings

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 「其他设置」页的设计令牌，逐项对应 Flutter 侧 `lib/ui` 中的度量与排版常量，
 * 修改时需与 Flutter 端保持一致。
 */
internal object OtherSettingsTokens {
    // 顶栏：pageToolbarHeight / appBarActionSpace / appBarActionInset / TonalButtonSize
    const val PAGE_TOOLBAR_HEIGHT = 72f
    const val HEADER_OVERHANG = 16f
    const val HEADER_SCRIM_ALPHA = 0.96f
    const val HEADER_FADE_STEPS = 8
    const val TONAL_BUTTON_BAR = 44f
    const val TONAL_BUTTON_BAR_ICON = 24f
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
    const val LIST_ROW_ICON_SIZE = 20f
    const val LIST_CHEVRON_SIZE = 20f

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

    // 排版：AppTextRole
    const val PAGE_TITLE_SIZE = 24f
    const val PAGE_TITLE_LEADING = 30f
    const val PAGE_TITLE_WEIGHT = 600

    const val CARD_TITLE_SIZE = 17f
    const val CARD_TITLE_LEADING = 22f
    const val CARD_TITLE_WEIGHT = 600

    const val ROW_TITLE_SIZE = 17f
    const val ROW_TITLE_LEADING = 22f
    const val ROW_TITLE_WEIGHT = 400

    const val SECTION_LABEL_SIZE = 13f
    const val SECTION_LABEL_LEADING = 18f
    const val SECTION_LABEL_WEIGHT = 600

    /** `1.mAp(context)`：字号缩放对间距只施加一半影响，且不会超过 1 倍。 */
    fun adaptiveScale(textScale: Float): Float =
        min(1f + (textScale - 1f) * 0.5f, 1f)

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
