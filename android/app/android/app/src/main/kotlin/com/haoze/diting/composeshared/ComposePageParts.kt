package com.haoze.diting.composeshared

import android.app.Activity
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlin.math.roundToInt

/** 原生 Compose 页面统一外框：主题背景、浮动顶栏、提示条与弹窗宿主。 */
@Composable
internal fun ComposePageScaffold(
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topInset: Float,
    notice: ComposeNoticeState,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
    overlay: @Composable () -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current
    SideEffect {
        val activity = context as? Activity
        activity?.window?.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(colors.page.toArgb()),
        )
        if (activity != null) {
            val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            val lightBars = colors.page.luminance() > 0.5f
            controller.isAppearanceLightStatusBars = lightBars
            controller.isAppearanceLightNavigationBars = lightBars
        }
    }
    ProvideFontScale(fontScale = 1f) {
        ComposePopupHost {
            Box(Modifier.fillMaxSize().background(colors.page)) {
                content()
                ComposeTopBar(
                    title = title,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    topInset = topInset,
                    modifier = Modifier.align(Alignment.TopCenter),
                    showBack = true,
                    onBack = onBack,
                    actions = actions,
                )
                ComposeBanner(
                    message = notice.banner,
                    visible = notice.showBanner,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    topInset = topInset,
                    onHidden = { notice.showBanner = false },
                )
                notice.dialog?.let { dialog ->
                    ComposeAlertDialog(
                        dialog = dialog,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        onDismiss = { notice.dialog = null },
                    )
                }
                overlay()
            }
        }
    }
}

@Composable
internal fun ComposeScrollPage(
    listTopPadding: Float,
    bottomSpace: Float,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = listTopPadding.dp),
    ) {
        content()
        Spacer(Modifier.height(bottomSpace.dp))
    }
}

@Composable
internal fun ComposeLazyPage(
    listTopPadding: Float,
    bottomSpace: Float,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = listTopPadding.dp, bottom = bottomSpace.dp),
        content = content,
    )
}

/** `generateSection` 的列表版本：标题 + 16dp 边距的圆角分组卡片列表。 */
@Composable
internal fun ComposeRowsSection(
    title: String?,
    count: Int,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    actions: (@Composable () -> Unit)? = null,
    row: @Composable (
        index: Int,
        topRadius: Float,
        bottomRadius: Float,
        separatorVisible: Boolean,
        onPressedChange: (Boolean) -> Unit,
    ) -> Unit,
) {
    if (count <= 0) return
    Column(modifier.fillMaxWidth()) {
        if (title != null) {
            ComposeSectionHeader(title, colors, textScale, styles, actions = actions)
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            ComposeCardList(
                count = count,
                colors = colors,
            ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                row(index, topRadius, bottomRadius, separatorVisible, onPressedChange)
            }
        }
    }
}

/** `generateSection` 的内容版本：标题 + 16dp 边距。 */
@Composable
internal fun ComposeContentSection(
    title: String?,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    actions: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) {
            ComposeSectionHeader(title, colors, textScale, styles, actions = actions)
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            content = content,
        )
    }
}

/** `FormSectionCard`：标题 + 16dp 边距的 CommonCard。 */
@Composable
internal fun ComposeCardSection(
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        ComposeSectionHeader(title, colors, textScale, styles, actions = trailing)
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            ComposeCard(
                colors = colors,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.fillMaxWidth(), content = content)
            }
        }
    }
}

/** 外层 16/12/16/0 内边距 + CommonCard(padding 16)。 */
@Composable
internal fun ComposePaddedCard(
    colors: ComposeColors,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        ComposeCard(
            colors = colors,
            modifier = Modifier.fillMaxWidth(),
            padding = padding,
        ) {
            Column(Modifier.fillMaxWidth(), content = content)
        }
    }
}

/** 统计卡片：16/8/16/0 外边距 + CommonCard + StatStrip。 */
@Composable
internal fun ComposeStatCard(
    stats: List<ComposeStatItem>,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
        ComposeCard(colors = colors, modifier = Modifier.fillMaxWidth()) {
            ComposeStatStrip(
                stats = stats,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
        }
    }
}

/** `ListItem.options` 的选择行（标题行点击或点右侧值按钮都会展开菜单）。 */
@Composable
internal fun <T> ComposeOptionsRow(
    title: String,
    value: T,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelected: (T) -> Unit,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleContent: (@Composable () -> Unit)? = null,
    leadingGlyph: Int? = null,
    leadingIconSize: Float = ComposeTokens.LIST_ROW_ICON_SIZE,
    contentPaddingStart: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
    contentPaddingEnd: Float = 8f,
    verticalPadding: Float = ComposeTokens.LIST_ROW_VERTICAL_PADDING,
    onPressedChange: (Boolean) -> Unit = {},
    backgroundColor: Color? = colors.card,
) {
    var openMenu: (() -> Unit)? = null
    val items = options.map { option ->
        ComposeMenuItem(
            label = optionLabel(option),
            checked = option == value,
            onPressed = { onSelected(option) },
        )
    }
    ComposeListRow(
        title = title,
        subtitle = subtitle,
        subtitleContent = subtitleContent,
        colors = colors,
        textScale = textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        modifier = modifier,
        leadingGlyph = leadingGlyph,
        leadingIconSize = leadingIconSize,
        contentPaddingStart = contentPaddingStart,
        contentPaddingEnd = contentPaddingEnd,
        verticalPadding = verticalPadding,
        onPressedChange = onPressedChange,
        backgroundColor = backgroundColor,
        onClick = { openMenu?.invoke() },
        trailing = {
            ComposePopupMenuBox(
                items = items,
                colors = colors,
                textScale = textScale,
                styles = styles,
            ) { open ->
                openMenu = open
                ComposeOptionValueButton(
                    label = optionLabel(value),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onClick = open,
                )
            }
        },
    )
}

@Composable
internal fun ComposeTrailingText(
    text: String,
    color: Color,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    ComposeText(
        text = text,
        style = styles.supporting(textScale, color),
        maxLines = 1,
    )
}

@Composable
internal fun ComposeSwitchToggle(
    title: String,
    value: Boolean,
    onChanged: ((Boolean) -> Unit)?,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingGlyph: Int? = null,
    leadingIconSize: Float = ComposeTokens.LIST_ROW_ICON_SIZE,
    contentPaddingStart: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
    contentPaddingEnd: Float = 8f,
    verticalPadding: Float = ComposeTokens.LIST_ROW_VERTICAL_PADDING,
    onPressedChange: (Boolean) -> Unit = {},
) {
    ComposeSwitchRow(
        title = title,
        value = value,
        onChanged = onChanged,
        colors = colors,
        textScale = textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        modifier = modifier,
        subtitle = subtitle,
        leadingGlyph = leadingGlyph,
        leadingIconSize = leadingIconSize,
        contentPaddingStart = contentPaddingStart,
        contentPaddingEnd = contentPaddingEnd,
        verticalPadding = verticalPadding,
        rowClickable = true,
        onPressedChange = onPressedChange,
    )
}

/** `PopupSelectButton`：右侧文字 + chevron_down，点击展开弹出菜单。 */
@Composable
internal fun <T> ComposePopupSelectButton(
    value: T,
    items: List<Pair<T, String>>,
    onChanged: (T) -> Unit,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    val label = items.firstOrNull { it.first == value }?.second ?: ""
    val shape = remember { androidx.compose.foundation.shape.RoundedCornerShape(24.dp) }
    ComposePopupMenuBox(
        items = items.map { (option, text) ->
            ComposeMenuItem(
                label = text,
                checked = option == value,
                onPressed = { onChanged(option) },
            )
        },
        colors = colors,
        textScale = textScale,
        styles = styles,
    ) { open ->
        Row(
            Modifier
                .heightIn(min = 24.dp)
                .clip(shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = colors.onSurface, bounded = true),
                    onClick = open,
                )
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ComposeText(
                text = label,
                style = styles.body(textScale, colors.onSurfaceVariant),
                maxLines = 1,
            )
            TablerIcon(
                glyph = ComposeGlyphs.CHEVRON_DOWN,
                size = 16f,
                color = colors.onSurfaceVariant,
                styles = styles,
            )
        }
    }
}

/** Material `TextButton` 的 Compose 复刻（超椭圆、最小 64x40、水平内边距 12）。 */
@Composable
internal fun ComposeTextActionButton(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    textStyle: TextStyle? = null,
    foregroundColor: Color? = null,
    glyph: Int? = null,
    glyphSize: Float = 18f,
    gap: Float = 8f,
    minWidth: Float = 64f,
    minHeight: Float = 40f,
    paddingH: Float = 12f,
) {
    val enabled = onClick != null
    val foreground = when {
        !enabled -> colors.onSurface.copy(alpha = 0.38f)
        foregroundColor != null -> foregroundColor
        else -> colors.primary
    }
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        modifier
            .widthIn(min = minWidth.dp)
            .heightIn(min = minHeight.dp)
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = foreground, bounded = true),
                enabled = enabled,
                onClick = { onClick?.invoke() },
            )
            .padding(horizontal = paddingH.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(gap.dp),
        ) {
            if (glyph != null) {
                TablerIcon(
                    glyph = glyph,
                    size = glyphSize,
                    color = foreground,
                    styles = styles,
                )
            }
            ComposeText(
                text = label,
                style = textStyle ?: styles.button(textScale, foreground),
                maxLines = 1,
            )
        }
    }
}

/** Material `FilledButton` 的 Compose 复刻（超椭圆、40 高、水平内边距 24）。 */
@Composable
internal fun ComposeFilledActionButton(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    glyph: Int? = null,
    minWidth: Float = 64f,
) {
    val enabled = onClick != null
    val foreground = if (enabled) colors.onPrimary else colors.onSurface.copy(alpha = 0.38f)
    val background = if (enabled) colors.primary else colors.onSurface.copy(alpha = 0.12f)
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        modifier
            .widthIn(min = minWidth.dp)
            .height(40.dp)
            .clip(shape)
            .background(background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = foreground, bounded = true),
                enabled = enabled,
                onClick = { onClick?.invoke() },
            )
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (glyph != null) {
                TablerIcon(glyph = glyph, size = 18f, color = foreground, styles = styles)
            }
            ComposeText(
                text = label,
                style = styles.button(textScale, foreground),
                maxLines = 1,
            )
        }
    }
}

/** `CommonLinearProgress`：支持确定进度与不确定动画。 */
@Composable
internal fun ComposeLinearProgress(
    value: Float?,
    colors: ComposeColors,
    modifier: Modifier = Modifier,
    minHeight: Float = 4f,
) {
    val track = colors.secondaryContainer
    val fill = colors.primary
    if (value != null) {
        val clamped = value.coerceIn(0f, 1f)
        Canvas(modifier.fillMaxWidth().height(minHeight.dp)) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(color = track, cornerRadius = radius)
            if (clamped > 0f) {
                drawRoundRect(
                    color = fill,
                    size = Size(size.width * clamped, size.height),
                    cornerRadius = radius,
                )
            }
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "linear-progress")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "progress",
    )
    val head1 = CubicBezierEasing(0.2f, 0f, 0.8f, 1f)
    val tail1 = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    val head2 = CubicBezierEasing(0f, 0f, 0.65f, 1f)
    val tail2 = CubicBezierEasing(0.1f, 0f, 0.45f, 1f)
    fun interval(t: Float, start: Float, end: Float): Float =
        ((t - start) / (end - start)).coerceIn(0f, 1f)
    Canvas(modifier.fillMaxWidth().height(minHeight.dp)) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = track, cornerRadius = radius)
        fun pill(start: Float, end: Float) {
            if (end <= start) return
            drawRoundRect(
                color = fill,
                topLeft = Offset(start * size.width, 0f),
                size = Size((end - start) * size.width, size.height),
                cornerRadius = radius,
            )
        }
        val l1Tail = tail1.transform(interval(t, 333f / 1800f, (333f + 750f) / 1800f))
        val l1Head = head1.transform(interval(t, 0f, 750f / 1800f))
        pill(l1Tail, l1Head)
        val l2Tail = tail2.transform(interval(t, 1267f / 1800f, (1267f + 533f) / 1800f))
        val l2Head = head2.transform(interval(t, 1000f / 1800f, (1000f + 567f) / 1800f))
        pill(l2Tail, l2Head)
    }
}

/** 可点击的 `TonalChip`（用于 ChipRow 中的「+ 分组」「+ 新建」）。 */
@Composable
internal fun ComposeTonalChipButton(
    label: String,
    color: Color,
    foregroundColor: Color,
    textScale: Float,
    styles: ComposeTextStyles,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Float? = null,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val hasCjk = label.any { it.code >= 0x2E80 }
    val labelOffset = if (hasCjk) 0.5f * textScale else 0f
    Box(
        modifier
            .then(if (height != null) Modifier.height(height.dp) else Modifier)
            .clip(shape)
            .background(color)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = foregroundColor, bounded = true),
                onClick = onClick,
            )
            .padding(horizontal = 6.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        ComposeText(
            text = label,
            modifier = Modifier.padding(top = labelOffset.dp),
            style = styles.badge(textScale, foregroundColor),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 读取系统栏高度，供页面自行计算顶部内边距。 */
@Composable
internal fun rememberSystemBarInsets(): Pair<Float, Float> {
    val density = LocalDensity.current
    val bars = WindowInsets.systemBars
    val top = with(density) { bars.getTop(this).toDp().value }
    val bottom = with(density) { bars.getBottom(this).toDp().value }
    return top to bottom
}
