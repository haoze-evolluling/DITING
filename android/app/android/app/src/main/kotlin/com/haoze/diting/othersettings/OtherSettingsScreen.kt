package com.haoze.diting.othersettings

import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay

/** Tabler Icons 的码位（与 `flutter_tabler_icons` 1.43.0 一致）。 */
internal object TablerGlyphs {
    const val TOOL = 0xeb40
    const val STACK_2 = 0xeef7
    const val INFO_CIRCLE = 0xeac5
    const val LANGUAGE = 0xebbe
    const val CHEVRON_RIGHT = 0xea61
    const val CHEVRON_LEFT = 0xea60
}

/** Flutter 资源中随包分发的 Tabler 图标字体。 */
private const val TABLER_FONT_ASSET =
    "flutter_assets/packages/flutter_tabler_icons/assets/fonts/tabler-icons.ttf"

private const val TOOLTIP_SHOW_MILLIS = 1500L
private const val TOOLTIP_VERTICAL_OFFSET = 24f
private const val TOOLTIP_HORIZONTAL_MARGIN = 32f
private const val TOOLTIP_PADDING_H = 16f
private const val TOOLTIP_PADDING_V = 4f

@Immutable
private data class SettingsRow(
    val glyph: Int,
    val title: String,
    val action: String,
)

/**
 * 「其他设置」页的 Compose 实现，几何尺寸、配色与排版均对齐 Flutter 侧
 * `SettingsPage` + `CommonScaffold` + `PageBody` + `generateSection` + `NavEntryRow`。
 */
@Composable
internal fun OtherSettingsScreen(
    state: OtherSettingsUiState,
    onAction: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val tablerFamily = remember {
        runCatching {
            FontFamily(
                Typeface.createFromAsset(context.assets, TABLER_FONT_ASSET),
            )
        }.getOrNull()
    }
    val textFontFamily = remember(state.fontFamily, state.fontPath) {
        resolveFontFamily(state.fontFamily, state.fontPath)
    }
    val styles = remember(textFontFamily, tablerFamily) {
        OtherSettingsTextStyles(textFontFamily, tablerFamily)
    }

    // 与 Flutter 侧一致：字号缩放由 textScale 显式控制，屏蔽系统 fontScale。
    CompositionLocalDensity(fontScale = 1f) {
        Box(modifier.fillMaxSize().background(state.pageColor)) {
            SettingsContent(state, styles, onAction)
            SettingsTopBar(
                state = state,
                styles = styles,
                onAction = onAction,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }
}

@Composable
private fun CompositionLocalDensity(fontScale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        LocalDensity provides Density(density.density, fontScale),
        content = content,
    )
}

private fun resolveFontFamily(name: String?, path: String?): FontFamily? {
    if (!path.isNullOrEmpty()) {
        val typeface = runCatching { Typeface.createFromFile(path) }.getOrNull()
        if (typeface != null) {
            return FontFamily(typeface)
        }
    }
    if (!name.isNullOrEmpty()) {
        val typeface = runCatching { Typeface.create(name, Typeface.NORMAL) }.getOrNull()
        if (typeface != null) {
            return FontFamily(typeface)
        }
    }
    return null
}

@Composable
private fun SettingsContent(
    state: OtherSettingsUiState,
    styles: OtherSettingsTextStyles,
    onAction: (String) -> Unit,
) {
    val scrollState = rememberScrollState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = state.listTopPadding.dp),
    ) {
        SettingsSection(
            title = state.strings.runSection,
            rows = listOf(
                SettingsRow(TablerGlyphs.STACK_2, state.strings.workMode, OtherSettingsActions.MODE_SELECT),
                SettingsRow(TablerGlyphs.INFO_CIRCLE, state.strings.guide, OtherSettingsActions.MODE_ONBOARDING),
            ),
            state = state,
            styles = styles,
            onAction = onAction,
        )
        SettingsSection(
            title = state.strings.systemSection,
            rows = listOf(
                SettingsRow(TablerGlyphs.LANGUAGE, state.strings.language, OtherSettingsActions.LANGUAGE),
            ),
            state = state,
            styles = styles,
            onAction = onAction,
        )
        Spacer(Modifier.height(state.bottomInset.dp))
    }
}

@Composable
private fun SettingsSection(
    title: String,
    rows: List<SettingsRow>,
    state: OtherSettingsUiState,
    styles: OtherSettingsTextStyles,
    onAction: (String) -> Unit,
) {
    var pressedIndex by remember(rows) { mutableStateOf(-1) }
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(title = title, state = state, styles = styles)
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = OtherSettingsTokens.LIST_CONTENT_PADDING_H.dp),
        ) {
            rows.forEachIndexed { index, row ->
                val isFirst = index == 0
                val isLast = index == rows.lastIndex
                val topRadius = if (isFirst) OtherSettingsTokens.CORNER_STANDARD else 0f
                val bottomRadius = if (isLast) OtherSettingsTokens.CORNER_STANDARD else 0f
                // 分隔线在自身或下一行被按下时隐藏（_RenderListRowSeparator 的行为）。
                val separatorVisible = !isLast && pressedIndex != index && pressedIndex != index + 1
                SettingsEntryRow(
                    row = row,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    state = state,
                    styles = styles,
                    onAction = onAction,
                    onPressedChange = { pressed ->
                        pressedIndex = when {
                            pressed -> index
                            pressedIndex == index -> -1
                            else -> pressedIndex
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    state: OtherSettingsUiState,
    styles: OtherSettingsTextStyles,
) {
    val pad = OtherSettingsTokens.headerPadding(state.textScale)
    val labelH = OtherSettingsTokens.headerLabelPaddingH(state.textScale)
    val labelV = OtherSettingsTokens.headerLabelPaddingV(state.textScale)
    val density = LocalDensity.current
    val pillShape = remember(density) {
        val radius = OtherSettingsTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    // 胶囊高度由 18 * textScale + 2 * 4 * mAp 决定，与 ListHeader 的测量值一致；
    // 显式固定高度可避免 Android 回退字体把行盒撑高。
    val pillHeight = OtherSettingsTokens.SECTION_LABEL_LEADING * state.textScale +
        2 * labelV
    Box(
        Modifier
            .fillMaxWidth()
            .padding(
                start = pad.left.dp,
                top = pad.top.dp,
                end = pad.right.dp,
                bottom = pad.bottom.dp,
            )
            .heightIn(min = OtherSettingsTokens.HEADER_ROW_MIN_HEIGHT.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .background(state.insetColor, pillShape)
                .height(pillHeight.dp)
                .padding(horizontal = labelH.dp)
                .wrapContentSize(Alignment.CenterStart),
        ) {
            BasicText(
                text = title,
                style = styles.sectionLabel(state.textScale, state.onSurfaceVariant),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SettingsEntryRow(
    row: SettingsRow,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    state: OtherSettingsUiState,
    styles: OtherSettingsTextStyles,
    onAction: (String) -> Unit,
    onPressedChange: (Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val shape = remember(density, topRadius, bottomRadius) {
        val px = density.density
        RoundedSuperellipseShape(
            topStartRadius = topRadius * px,
            topEndRadius = topRadius * px,
            bottomEndRadius = bottomRadius * px,
            bottomStartRadius = bottomRadius * px,
        )
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    LaunchedEffect(pressed) { onPressedChange(pressed) }
    val separatorThickness = remember(density) {
        OtherSettingsTokens.dividerThickness(density.density)
    }
    val rowHeight = OtherSettingsTokens.rowHeight(state.textScale)

    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(state.cardColor)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = state.onSurface, bounded = true),
                onClick = { onAction(row.action) },
            ),
    ) {
        if (separatorVisible) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(
                        start = (OtherSettingsTokens.LIST_CONTENT_PADDING_H +
                            OtherSettingsTokens.LIST_LEADING_SLOT_WIDTH +
                            OtherSettingsTokens.LIST_HORIZONTAL_TITLE_GAP).dp,
                        end = OtherSettingsTokens.LIST_SEPARATOR_END_INDENT.dp,
                    )
                    .height(separatorThickness.dp)
                    .background(state.onSurface.copy(alpha = OtherSettingsTokens.DIVIDER_ALPHA)),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = rowHeight.dp)
                .padding(
                    horizontal = OtherSettingsTokens.LIST_CONTENT_PADDING_H.dp,
                    vertical = OtherSettingsTokens.LIST_ROW_VERTICAL_PADDING.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(OtherSettingsTokens.LIST_LEADING_SLOT_WIDTH.dp),
                contentAlignment = Alignment.Center,
            ) {
                TablerIcon(
                    glyph = row.glyph,
                    size = OtherSettingsTokens.LIST_ROW_ICON_SIZE,
                    color = state.onSurfaceVariant,
                    styles = styles,
                )
            }
            Spacer(Modifier.width(OtherSettingsTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            BasicText(
                text = row.title,
                modifier = Modifier.weight(1f),
                style = styles.rowTitle(state.textScale, state.onSurface),
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(OtherSettingsTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            TablerIcon(
                glyph = TablerGlyphs.CHEVRON_RIGHT,
                size = OtherSettingsTokens.LIST_CHEVRON_SIZE,
                color = state.onSurfaceVariant,
                styles = styles,
            )
        }
    }
}

@Composable
private fun SettingsTopBar(
    state: OtherSettingsUiState,
    styles: OtherSettingsTextStyles,
    onAction: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val barHeight = state.topInset + OtherSettingsTokens.PAGE_TOOLBAR_HEIGHT
    val scrim = remember(
        state.pageColor,
        state.topInset,
    ) {
        headerScrim(
            pageColor = state.pageColor,
            topInset = state.topInset,
            toolbarHeight = OtherSettingsTokens.PAGE_TOOLBAR_HEIGHT,
            overhang = OtherSettingsTokens.HEADER_OVERHANG,
        )
    }
    Box(
        modifier
            .fillMaxWidth()
            .height((barHeight + OtherSettingsTokens.HEADER_OVERHANG).dp),
    ) {
        Box(Modifier.matchParentSize().background(scrim))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = state.topInset.dp)
                .height(OtherSettingsTokens.PAGE_TOOLBAR_HEIGHT.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val leading = state.showBack
            val titleSpacing = if (leading) {
                0f
            } else {
                OtherSettingsTokens.APP_BAR_TITLE_SPACING
            }
            if (leading) {
                Box(
                    Modifier
                        .width(OtherSettingsTokens.APP_BAR_LEADING_WIDTH.dp)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    TonalIconButton(
                        glyph = TablerGlyphs.CHEVRON_LEFT,
                        iconSize = OtherSettingsTokens.TONAL_BUTTON_BAR_ICON,
                        state = state,
                        styles = styles,
                        tooltip = null,
                        onClick = { onAction(OtherSettingsActions.BACK) },
                    )
                }
            } else {
                Spacer(Modifier.width(titleSpacing.dp))
            }
            BasicText(
                text = state.strings.title,
                modifier = Modifier.weight(1f),
                style = if (leading) {
                    styles.appBarCompactTitle(state.textScale, state.onSurface)
                } else {
                    styles.appBarTitle(state.textScale, state.onSurface)
                },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            // leading 存在时标题末尾留 16（AppBar 的 titleEndInset），否则为 middleSpacing。
            Spacer(Modifier.width(OtherSettingsTokens.APP_BAR_TITLE_SPACING.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(OtherSettingsTokens.APP_BAR_ACTION_GAP.dp),
            ) {
                TonalIconButton(
                    glyph = TablerGlyphs.TOOL,
                    iconSize = OtherSettingsTokens.TONAL_BUTTON_BAR_ICON,
                    state = state,
                    styles = styles,
                    tooltip = state.strings.devOptions,
                    onClick = { onAction(OtherSettingsActions.DEVELOPER) },
                )
            }
            Spacer(Modifier.width(OtherSettingsTokens.APP_BAR_ACTION_INSET.dp))
        }
    }
}

@Composable
private fun TonalIconButton(
    glyph: Int,
    iconSize: Float,
    state: OtherSettingsUiState,
    styles: OtherSettingsTextStyles,
    tooltip: String?,
    onClick: () -> Unit,
) {
    val containerColor = state.cardColor
    val tint = state.onSurface
    val interaction = remember { MutableInteractionSource() }
    val elastic = rememberElasticPressState()
    var tooltipVisible by remember { mutableStateOf(false) }
    LaunchedEffect(tooltipVisible) {
        if (tooltipVisible) {
            delay(TOOLTIP_SHOW_MILLIS)
            tooltipVisible = false
        }
    }

    Box {
        Box(
            Modifier
                .size(OtherSettingsTokens.TONAL_BUTTON_BAR.dp)
                .elasticPress(elastic)
                .graphicsLayer {
                    // ElasticPress：弹簧膨胀 + 拖拽跟随与拉伸（按面板尺寸换算）。
                    // graphicsLayer 已绕层心缩放，故 pressTransform 只给出跟手位移。
                    val transform = pressTransform(
                        lift = elastic.liftValue,
                        pull = elastic.pull,
                        panel = elastic.panelSize,
                        maxGrowth = OtherSettingsTokens.MAX_PRESS_GROWTH * density,
                    )
                    scaleX = transform.scaleX
                    scaleY = transform.scaleY
                    translationX = transform.translationX
                    translationY = transform.translationY
                }
                .clip(CircleShape)
                .background(containerColor)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = ripple(color = tint, bounded = true),
                    onClick = onClick,
                    onLongClick = if (tooltip == null) {
                        null
                    } else {
                        { tooltipVisible = true }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            TablerIcon(
                glyph = glyph,
                size = iconSize,
                color = tint,
                styles = styles,
            )
        }
        if (tooltip != null && tooltipVisible) {
            TooltipPopup(
                text = tooltip,
                state = state,
                styles = styles,
            )
        }
    }
}

@Composable
private fun TooltipPopup(
    text: String,
    state: OtherSettingsUiState,
    styles: OtherSettingsTextStyles,
) {
    val density = LocalDensity.current
    val provider = remember(density) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val margin = with(density) { TOOLTIP_HORIZONTAL_MARGIN.dp.roundToPx() }
                val offsetY = with(density) { TOOLTIP_VERTICAL_OFFSET.dp.roundToPx() }
                val centered = anchorBounds.left + anchorBounds.width / 2 - popupContentSize.width / 2
                val maxX = windowSize.width - popupContentSize.width - margin
                val x = if (maxX < margin) margin else centered.coerceIn(margin, maxX)
                return IntOffset(x, anchorBounds.bottom + offsetY)
            }
        }
    }
    val shape = remember(density) {
        val radius = OtherSettingsTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val background = remember(state.pageColor) {
        // tooltipTheme.decoration：深色 white@230，浅色 grey700@230。
        if (state.onSurface.luminance() > 0.5f) Color(0xE6616161) else Color(0xE6FFFFFF)
    }
    Popup(
        popupPositionProvider = provider,
        properties = PopupProperties(
            focusable = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Box(
            Modifier
                .background(background, shape)
                .padding(
                    horizontal = TOOLTIP_PADDING_H.dp,
                    vertical = TOOLTIP_PADDING_V.dp,
                ),
        ) {
            BasicText(
                text = text,
                style = styles.supporting(state.textScale, state.onSurfaceVariant),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TablerIcon(
    glyph: Int,
    size: Float,
    color: Color,
    styles: OtherSettingsTextStyles,
) {
    BasicText(
        text = String(Character.toChars(glyph)),
        modifier = Modifier
            .size(size.dp)
            .wrapContentSize(Alignment.Center),
        style = styles.icon(size, color),
        maxLines = 1,
        softWrap = false,
    )
}

/** 与 `FloatingHeader._scrimOf` 相同的顶栏渐变遮罩。 */
private fun headerScrim(
    pageColor: Color,
    topInset: Float,
    toolbarHeight: Float,
    overhang: Float,
): Brush {
    val height = topInset + toolbarHeight + overhang
    val fadeStart = if (height <= 0f) 0f else topInset / (topInset + toolbarHeight)
    val start = if (height <= 0f) 0f else (height - overhang) * fadeStart / height
    val alpha = OtherSettingsTokens.HEADER_SCRIM_ALPHA * pageColor.alpha
    val stops = ArrayList<Pair<Float, Color>>(OtherSettingsTokens.HEADER_FADE_STEPS + 2)
    stops.add(0f to pageColor.copy(alpha = alpha))
    for (i in 0..OtherSettingsTokens.HEADER_FADE_STEPS) {
        val t = i.toFloat() / OtherSettingsTokens.HEADER_FADE_STEPS
        val stop = start + (1f - start) * t
        stops.add(stop to pageColor.copy(alpha = alpha * (1f - easeInOut(t))))
    }
    return Brush.verticalGradient(colorStops = stops.toTypedArray())
}

/** Flutter `Curves.easeInOut` = Cubic(0.42, 0.0, 0.58, 1.0)。 */
private fun easeInOut(t: Float): Float {
    if (t <= 0f) return 0f
    if (t >= 1f) return 1f
    val x1 = 0.42f
    val y1 = 0f
    val x2 = 0.58f
    val y2 = 1f
    var low = 0f
    var high = 1f
    var s = t
    repeat(24) {
        s = (low + high) / 2f
        val x = cubic(s, x1, x2)
        if (x < t) low = s else high = s
    }
    return cubic(s, y1, y2)
}

private fun cubic(s: Float, p1: Float, p2: Float): Float {
    val inv = 1f - s
    return 3f * inv * inv * s * p1 + 3f * inv * s * s * p2 + s * s * s
}

internal fun Color.luminance(): Float {
    fun channel(c: Float): Float {
        return if (c <= 0.03928f) c / 12.92f else Math.pow(((c + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    }
    return 0.2126f * channel(red) + 0.7152f * channel(green) + 0.0722f * channel(blue)
}

/** 与 `AppTextRole` 对齐的文本样式。 */
@Immutable
internal class OtherSettingsTextStyles(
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
        size = OtherSettingsTokens.PAGE_TITLE_SIZE,
        leading = OtherSettingsTokens.PAGE_TITLE_LEADING,
        weight = OtherSettingsTokens.PAGE_TITLE_WEIGHT,
        scale = OtherSettingsTokens.titleScale(textScale),
        color = color,
    )

    fun appBarCompactTitle(textScale: Float, color: Color): TextStyle = style(
        size = OtherSettingsTokens.CARD_TITLE_SIZE,
        leading = OtherSettingsTokens.CARD_TITLE_LEADING,
        weight = OtherSettingsTokens.CARD_TITLE_WEIGHT,
        scale = OtherSettingsTokens.titleScale(textScale),
        color = color,
    )

    fun sectionLabel(textScale: Float, color: Color): TextStyle = style(
        size = OtherSettingsTokens.SECTION_LABEL_SIZE,
        leading = OtherSettingsTokens.SECTION_LABEL_LEADING,
        weight = OtherSettingsTokens.SECTION_LABEL_WEIGHT,
        scale = textScale,
        color = color,
    )

    fun rowTitle(textScale: Float, color: Color): TextStyle = style(
        size = OtherSettingsTokens.ROW_TITLE_SIZE,
        leading = OtherSettingsTokens.ROW_TITLE_LEADING,
        weight = OtherSettingsTokens.ROW_TITLE_WEIGHT,
        scale = textScale,
        color = color,
    )

    fun supporting(textScale: Float, color: Color): TextStyle = style(
        size = OtherSettingsTokens.SECTION_LABEL_SIZE,
        leading = OtherSettingsTokens.SECTION_LABEL_LEADING,
        weight = 400,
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
