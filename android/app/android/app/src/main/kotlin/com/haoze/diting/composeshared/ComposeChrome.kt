package com.haoze.diting.composeshared

import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay

private const val TOOLTIP_SHOW_MILLIS = 1500L
private const val TOOLTIP_VERTICAL_OFFSET = 24f
private const val TOOLTIP_HORIZONTAL_MARGIN = 32f
private const val TOOLTIP_PADDING_H = 16f
private const val TOOLTIP_PADDING_V = 4f

/** 与 Flutter 侧一致：字号缩放由 textScale 显式控制，屏蔽系统 fontScale。 */
@Composable
internal fun ProvideFontScale(fontScale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, fontScale),
        content = content,
    )
}

internal fun resolveFontFamily(name: String?, path: String?): FontFamily? {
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
internal fun rememberTablerFamily(): FontFamily? {
    val context = LocalContext.current
    return remember {
        runCatching {
            FontFamily(Typeface.createFromAsset(context.assets, TABLER_FONT_ASSET))
        }.getOrNull()
    }
}

@Composable
internal fun rememberComposeTextStyles(
    fontFamily: String?,
    fontPath: String?,
    localeTag: String? = null,
): ComposeTextStyles {
    val tablerFamily = rememberTablerFamily()
    val textFontFamily = remember(fontFamily, fontPath) { resolveFontFamily(fontFamily, fontPath) }
    val localeList = remember(localeTag) {
        localeTag?.takeIf { it.isNotEmpty() }
            ?.let { androidx.compose.ui.text.intl.LocaleList(it) }
    }
    return remember(textFontFamily, tablerFamily, localeList) {
        ComposeTextStyles(textFontFamily, tablerFamily, localeList)
    }
}

@Composable
internal fun TablerIcon(
    glyph: Int,
    size: Float,
    color: Color,
    styles: ComposeTextStyles,
    baselineShift: Float? = null,
) {
    val style = styles.icon(size, color).let { base ->
        if (baselineShift != null) {
            base.copy(baselineShift = androidx.compose.ui.text.style.BaselineShift(baselineShift))
        } else {
            base
        }
    }
    BasicText(
        text = String(Character.toChars(glyph)),
        modifier = Modifier
            .size(size.dp)
            .wrapContentSize(Alignment.Center),
        style = style,
        maxLines = 1,
        softWrap = false,
    )
}

/** 顶栏（`CommonScaffold` 的浮动顶栏）。 */
@Composable
internal fun ComposeTopBar(
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topInset: Float,
    modifier: Modifier = Modifier,
    showBack: Boolean = false,
    onBack: () -> Unit = {},
    onTitleClick: (() -> Unit)? = null,
    titleTextStyle: androidx.compose.ui.text.TextStyle? = null,
    actions: @Composable () -> Unit = {},
) {
    val barHeight = topInset + ComposeTokens.PAGE_TOOLBAR_HEIGHT
    val scrim = remember(colors.page, topInset) {
        headerScrim(
            pageColor = colors.page,
            topInset = topInset,
            toolbarHeight = ComposeTokens.PAGE_TOOLBAR_HEIGHT,
            overhang = ComposeTokens.HEADER_OVERHANG,
        )
    }
    Box(
        modifier
            .fillMaxWidth()
            .height((barHeight + ComposeTokens.HEADER_OVERHANG).dp),
    ) {
        Box(Modifier.matchParentSize().background(scrim))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = topInset.dp)
                .height(ComposeTokens.PAGE_TOOLBAR_HEIGHT.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBack) {
                Box(
                    Modifier
                        .width(ComposeTokens.APP_BAR_LEADING_WIDTH.dp)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    TonalIconButton(
                        glyph = ComposeGlyphs.CHEVRON_LEFT,
                        iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        tooltip = null,
                        onClick = onBack,
                    )
                }
            } else {
                Spacer(Modifier.width(ComposeTokens.APP_BAR_TITLE_SPACING.dp))
            }
            ComposeText(
                text = title,
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (showBack) Modifier.offset(y = cjkLabelOffset(title, textScale))
                        else Modifier,
                    )
                    .then(
                        if (onTitleClick == null) Modifier else Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onTitleClick,
                        ),
                    ),
                style = titleTextStyle ?: if (showBack) {
                    styles.appBarCompactTitle(textScale, colors.onSurface)
                } else {
                    styles.appBarTitle(textScale, colors.onSurface)
                },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(ComposeTokens.APP_BAR_TITLE_SPACING.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ComposeTokens.APP_BAR_ACTION_GAP.dp),
            ) {
                actions()
            }
            Spacer(Modifier.width(ComposeTokens.APP_BAR_ACTION_INSET.dp))
        }
    }
}

@Composable
internal fun TonalIconButton(
    glyph: Int,
    iconSize: Float,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    tooltip: String?,
    onClick: () -> Unit,
    enabled: Boolean = true,
    buttonSize: Float = ComposeTokens.TONAL_BUTTON_BAR,
    selected: Boolean = false,
    loading: Boolean = false,
) {
    val containerColor = if (selected) colors.primary else colors.card
    val tint = if (selected) colors.onPrimary else colors.onSurface
    val interaction = remember { MutableInteractionSource() }
    val elastic = rememberElasticPressState()
    var tooltipVisible by remember { mutableStateOf(false) }
    LaunchedEffect(tooltipVisible) {
        if (tooltipVisible) {
            delay(TOOLTIP_SHOW_MILLIS)
            tooltipVisible = false
        }
    }
    val density = LocalDensity.current.density

    Box {
        Box(
            Modifier
                .size(buttonSize.dp)
                .elasticPress(elastic)
                .graphicsLayer {
                    // ElasticPress：弹簧膨胀 + 拖拽跟随与拉伸（按面板尺寸换算）。
                    // graphicsLayer 已绕层心缩放，故 pressTransform 只给出跟手位移。
                    val transform = pressTransform(
                        lift = elastic.liftValue,
                        pull = elastic.pull,
                        panel = elastic.panelSize,
                        maxGrowth = ComposeTokens.MAX_PRESS_GROWTH * density,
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
                    enabled = enabled && !loading,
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
                color = if (enabled) tint else tint.copy(alpha = 0.38f),
                styles = styles,
                baselineShift = -0.5f / iconSize,
            )
        }
        if (tooltip != null && tooltipVisible) {
            TooltipPopup(
                text = tooltip,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
        }
    }
}

internal data class ComposeBarIconAction(
    val glyph: Int,
    val tooltip: String? = null,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val loading: Boolean = false,
    val onClick: () -> Unit,
)

/** 顶栏并排图标按钮组（`TonalButtonGroup`）：同卡片色胶囊，整体弹性按压。 */
@Composable
internal fun ComposeGroupedIconButtons(
    actions: List<ComposeBarIconAction>,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
) {
    if (actions.size < 2) {
        val action = actions.firstOrNull() ?: return
        Box(modifier) {
            TonalIconButton(
                glyph = action.glyph,
                iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                colors = colors,
                textScale = textScale,
                styles = styles,
                tooltip = action.tooltip,
                onClick = action.onClick,
                enabled = action.enabled,
                selected = action.selected,
                loading = action.loading,
            )
        }
        return
    }
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val elastic = rememberElasticPressState()
    Box(
        modifier
            .elasticPress(elastic)
            .graphicsLayer {
                val transform = pressTransform(
                    lift = elastic.liftValue,
                    pull = elastic.pull,
                    panel = elastic.panelSize,
                    maxGrowth = ComposeTokens.MAX_PRESS_GROWTH * density,
                )
                scaleX = transform.scaleX
                scaleY = transform.scaleY
                translationX = transform.translationX
                translationY = transform.translationY
            }
            .clip(shape)
            .background(colors.card),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            for (action in actions.take(2)) {
                Box(
                    Modifier
                        .size(ComposeTokens.TONAL_BUTTON_BAR.dp)
                        .clip(CircleShape)
                        .background(if (action.selected) colors.primary else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = action.enabled && !action.loading,
                            onClick = action.onClick,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (action.loading) {
                        ComposeCircleLoading(
                            color = colors.primary,
                            size = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        )
                    } else {
                        val tint = when {
                            action.selected -> colors.onPrimary
                            action.enabled -> colors.onSurface
                            else -> colors.onSurface.copy(alpha = 0.38f)
                        }
                        TablerIcon(
                            glyph = action.glyph,
                            size = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                            color = tint,
                            styles = styles,
                            baselineShift = -0.5f / ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        )
                    }
                }
            }
        }
    }
}

/** 列表尾部的透明图标按钮（`IconButton`，48dp 点击区域 + 20dp 图标）。 */
@Composable
internal fun ComposePlainIconButton(
    glyph: Int,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    tooltip: String?,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    iconSize: Float = ComposeTokens.LIST_ROW_ICON_SIZE,
    buttonSize: Float = 48f,
    tint: Color = colors.onSurfaceVariant,
) {
    val interaction = remember { MutableInteractionSource() }
    var tooltipVisible by remember { mutableStateOf(false) }
    LaunchedEffect(tooltipVisible) {
        if (tooltipVisible) {
            delay(TOOLTIP_SHOW_MILLIS)
            tooltipVisible = false
        }
    }
    Box(modifier) {
        Box(
            Modifier
                .size(buttonSize.dp)
                .clip(CircleShape)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = ripple(color = tint, bounded = true),
                    enabled = enabled,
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
                color = if (enabled) tint else tint.copy(alpha = 0.38f),
                styles = styles,
                baselineShift = -0.5f / iconSize,
            )
        }
        if (tooltip != null && tooltipVisible) {
            TooltipPopup(
                text = tooltip,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
        }
    }
}

@Composable
private fun TooltipPopup(
    text: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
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
        val radius = ComposeTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val background = remember(colors.onSurface) {
        // tooltipTheme.decoration：深色 white@230，浅色 grey700@230。
        if (colors.onSurface.luminance() > 0.5f) Color(0xE6616161) else Color(0xE6FFFFFF)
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
            ComposeText(
                text = text,
                style = styles.supporting(textScale, colors.onSurfaceVariant),
                maxLines = 1,
            )
        }
    }
}

/** 分组标题胶囊（`ListHeader` 的标题部分）。 */
@Composable
internal fun ComposeSectionHeader(
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
) {
    val pad = ComposeTokens.headerPadding(textScale)
    val labelH = ComposeTokens.headerLabelPaddingH(textScale)
    val labelV = ComposeTokens.headerLabelPaddingV(textScale)
    val density = LocalDensity.current
    val pillShape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    // 胶囊高度由 18 * textScale + 2 * 4 * mAp 决定，与 ListHeader 的测量值一致；
    // 显式固定高度可避免 Android 回退字体把行盒撑高。
    val pillHeight = ComposeTokens.SECTION_LABEL_LEADING * textScale + 2 * labelV
    Box(
        modifier
            .fillMaxWidth()
            .padding(
                start = pad.left.dp,
                top = pad.top.dp,
                end = pad.right.dp,
                bottom = pad.bottom.dp,
            )
            .heightIn(min = ComposeTokens.HEADER_ROW_MIN_HEIGHT.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                Box(
                    Modifier
                        .background(colors.inset, pillShape)
                        .height(pillHeight.dp)
                        .padding(horizontal = labelH.dp)
                        .wrapContentSize(Alignment.CenterStart),
                ) {
                    ComposeText(
                        text = title,
                        style = styles.sectionLabel(textScale, colors.onSurfaceVariant),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                trailing()
            }
            if (actions != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ComposeTokens.APP_BAR_ACTION_SPACE.dp),
                ) {
                    actions()
                }
            }
        }
    }
}

/** 卡片容器：`generateSection` 的分组卡片（上下圆角 + 分隔线由行负责）。 */
@Composable
internal fun ComposeSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp),
    ) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth()) {
            content()
        }
    }
}

/** 与 `FloatingHeader._scrimOf` 相同的顶栏渐变遮罩。 */
internal fun headerScrim(
    pageColor: Color,
    topInset: Float,
    toolbarHeight: Float,
    overhang: Float,
): Brush {
    val height = topInset + toolbarHeight + overhang
    val fadeStart = if (height <= 0f) 0f else topInset / (topInset + toolbarHeight)
    val start = if (height <= 0f) 0f else (height - overhang) * fadeStart / height
    val alpha = ComposeTokens.HEADER_SCRIM_ALPHA * pageColor.alpha
    val stops = ArrayList<Pair<Float, Color>>(ComposeTokens.HEADER_FADE_STEPS + 2)
    stops.add(0f to pageColor.copy(alpha = alpha))
    for (i in 0..ComposeTokens.HEADER_FADE_STEPS) {
        val t = i.toFloat() / ComposeTokens.HEADER_FADE_STEPS
        val stop = start + (1f - start) * t
        stops.add(stop to pageColor.copy(alpha = alpha * (1f - easeInOut(t))))
    }
    return Brush.verticalGradient(colorStops = stops.toTypedArray())
}

/** Flutter `Curves.easeInOut` = Cubic(0.42, 0.0, 0.58, 1.0)。 */
internal fun easeInOut(t: Float): Float {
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

/** 列表条目点击容器：圆角、卡片色、分隔线、按下隐藏分隔线（`DecorationListItem`）。 */
@Composable
internal fun ComposeListRowContainer(
    colors: ComposeColors,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    density: Float,
    separatorStart: Float? = null,
    onPressedChange: (Boolean) -> Unit = {},
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    backgroundColor: Color? = colors.card,
    content: @Composable () -> Unit,
) {
    val shape = remember(density, topRadius, bottomRadius) {
        RoundedSuperellipseShape(
            topStartRadius = topRadius * density,
            topEndRadius = topRadius * density,
            bottomEndRadius = bottomRadius * density,
            bottomStartRadius = bottomRadius * density,
        )
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    LaunchedEffect(pressed) { onPressedChange(pressed) }
    val separatorThickness = remember(density) { ComposeTokens.dividerThickness(density) }
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (backgroundColor != null) {
                    Modifier.background(backgroundColor)
                } else {
                    Modifier
                },
            )
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = ripple(color = colors.onSurface, bounded = true),
                        onClick = onClick,
                    )
                },
            ),
    ) {
        if (separatorVisible) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(
                        start = (separatorStart ?: (ComposeTokens.LIST_CONTENT_PADDING_H +
                            ComposeTokens.LIST_LEADING_SLOT_WIDTH +
                            ComposeTokens.LIST_HORIZONTAL_TITLE_GAP)).dp,
                        end = ComposeTokens.LIST_SEPARATOR_END_INDENT.dp,
                    )
                    .height(separatorThickness.dp)
                    .background(colors.divider),
            )
        }
        content()
    }
}

/** 分组内可点击卡片（`GroupedCardItem`）：24dp 超椭圆按位置取上下圆角 + 16/14 分隔线。 */
@Composable
internal fun ComposeGroupedCardItem(
    colors: ComposeColors,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(0.dp),
    onPressedChange: (Boolean) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    ComposeListRowContainer(
        colors = colors,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        density = density,
        separatorStart = ComposeTokens.GROUPED_CARD_SEPARATOR_START,
        onPressedChange = onPressedChange,
        onClick = onClick,
        modifier = modifier,
    ) {
        Box(Modifier.fillMaxWidth().padding(padding)) { content() }
    }
}

/**
 * 分组卡片列表：统一管理首尾圆角与「按下隐藏分隔线」行为（`DecorationListItem`）。
 */
@Composable
internal fun ComposeCardList(
    count: Int,
    colors: ComposeColors,
    modifier: Modifier = Modifier,
    row: @Composable (
        index: Int,
        topRadius: Float,
        bottomRadius: Float,
        separatorVisible: Boolean,
        onPressedChange: (Boolean) -> Unit,
    ) -> Unit,
) {
    var pressedIndex by remember(count) { mutableStateOf(-1) }
    Column(Modifier.fillMaxWidth()) {
        for (index in 0 until count) {
            val isFirst = index == 0
            val isLast = index == count - 1
            val topRadius = if (isFirst) ComposeTokens.CORNER_STANDARD else 0f
            val bottomRadius = if (isLast) ComposeTokens.CORNER_STANDARD else 0f
            val separatorVisible = !isLast && pressedIndex != index && pressedIndex != index + 1
            row(index, topRadius, bottomRadius, separatorVisible) { pressed ->
                pressedIndex = when {
                    pressed -> index
                    pressedIndex == index -> -1
                    else -> pressedIndex
                }
            }
        }
    }
}
