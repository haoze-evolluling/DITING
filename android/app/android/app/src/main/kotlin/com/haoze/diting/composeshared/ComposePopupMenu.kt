package com.haoze.diting.composeshared

import android.graphics.Paint as AndroidPaint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal data class ComposeMenuItem(
    val label: String,
    val glyph: Int? = null,
    val danger: Boolean = false,
    val checked: Boolean? = null,
    val sectionBefore: Boolean = false,
    val subItems: List<ComposeMenuItem> = emptyList(),
    val onPressed: (() -> Unit)? = null,
)

internal enum class ComposePopupPlacement { OVER_ANCHOR_END, OVER_ANCHOR_START }

private const val POPUP_OPEN_MILLIS = 450
private const val POPUP_CLOSE_MILLIS = 500
private const val POPUP_PLATTER_IN_CONTROL = 0.41f
private const val POPUP_CORNERS_DELAY = 0.07f
private const val POPUP_CORNERS_REACH_PER_WIDTH = 0.48f
private const val POPUP_CONTENT_OUT_SECONDS = 0.1f

internal data class ComposePopupRequest(
    val id: Any,
    val anchor: IntRect,
    val items: List<ComposeMenuItem>,
    val colors: ComposeColors,
    val textScale: Float,
    val styles: ComposeTextStyles,
    val placement: ComposePopupPlacement,
    val onDismiss: () -> Unit,
)

internal class ComposePopupHostState {
    internal var request by mutableStateOf<ComposePopupRequest?>(null)
    private var activeId: Any? = null

    internal fun show(request: ComposePopupRequest) {
        activeId = request.id
        this.request = request
    }

    internal fun clear(id: Any) {
        if (activeId === id) {
            activeId = null
            request = null
        }
    }
}

internal val LocalComposePopupHost = compositionLocalOf<ComposePopupHostState?> { null }

/** 页面根部的弹窗宿主：让 popup 绘制在 Activity 同一窗口内，避免独立 Popup 窗口被系统裁剪。 */
@Composable
internal fun ComposePopupHost(content: @Composable () -> Unit) {
    val state = remember { ComposePopupHostState() }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalComposePopupHost provides state) {
            content()
        }
        val request = state.request
        if (request != null) {
            key(request.id) {
                ComposePopupOverlay(
                    request = request,
                    onFinished = { state.clear(request.id) },
                )
            }
        }
    }
}

private data class PopupInsets(val left: Int, val top: Int, val right: Int, val bottom: Int)

private fun popupCardPosition(
    anchor: IntRect,
    windowSize: IntSize,
    cardW: Int,
    cardH: Int,
    placement: ComposePopupPlacement,
    safe: PopupInsets,
    margin: Int,
    overlap: Int,
): IntOffset {
    val leftInset = safe.left + margin
    val rightInset = safe.right + margin
    val topInset = safe.top + margin
    val bottomInset = safe.bottom + margin
    val maxX = windowSize.width - rightInset - cardW
    val maxY = windowSize.height - bottomInset - cardH
    val rawX = when (placement) {
        ComposePopupPlacement.OVER_ANCHOR_END -> anchor.right - cardW
        ComposePopupPlacement.OVER_ANCHOR_START -> anchor.left
    }
    val rawY = anchor.top - overlap
    val minY = max(safe.top, min(topInset, rawY))
    val x = rawX.coerceIn(leftInset, maxOf(leftInset, maxX))
    val y = rawY.coerceIn(minY, maxOf(minY, maxY))
    return IntOffset(x, y)
}

/** 欠阻尼弹簧位移，对应 Flutter `SpringSimulation`。 */
private fun springValue(
    stiffness: Float,
    ratio: Float,
    time: Float,
    from: Float = 0f,
    to: Float = 1f,
): Float {
    if (time <= 0f) return from
    val omega0 = sqrt(stiffness)
    val zeta = ratio
    val omegaD = omega0 * sqrt(1f - zeta * zeta)
    val decay = exp(-zeta * omega0 * time)
    val x = 1f - decay * (cos(omegaD * time) + (zeta * omega0 / omegaD) * sin(omegaD * time))
    return from + (to - from) * x
}

private fun cubicEase(t: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
    if (t <= 0f) return 0f
    if (t >= 1f) return 1f
    fun c(s: Float, p1: Float, p2: Float): Float {
        val inv = 1f - s
        return 3f * inv * inv * s * p1 + 3f * inv * s * s * p2 + s * s * s
    }
    var low = 0f
    var high = 1f
    var s = t
    repeat(24) {
        s = (low + high) / 2f
        val x = c(s, x1, x2)
        if (x < t) low = s else high = s
    }
    return c(s, y1, y2)
}

private fun easeIn(t: Float): Float = cubicEase(t, 0.42f, 0f, 1f, 1f)
private fun easeOut(t: Float): Float = cubicEase(t, 0f, 0f, 0.58f, 1f)

@Composable
internal fun ComposePopupMenuBox(
    items: List<ComposeMenuItem>,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    placement: ComposePopupPlacement = ComposePopupPlacement.OVER_ANCHOR_END,
    target: @Composable (open: () -> Unit) -> Unit,
) {
    val host = LocalComposePopupHost.current
    val popupId = remember { Any() }
    var open by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf(IntRect.Zero) }
    DisposableEffect(popupId) {
        onDispose { host?.clear(popupId) }
    }
    Box(
        modifier.onGloballyPositioned { coords ->
            val bounds = coords.boundsInWindow()
            anchor = IntRect(
                bounds.left.roundToInt(),
                bounds.top.roundToInt(),
                bounds.right.roundToInt(),
                bounds.bottom.roundToInt(),
            )
        },
    ) {
        target {
            if (host == null) return@target
            open = true
            host.show(
                ComposePopupRequest(
                    id = popupId,
                    anchor = anchor,
                    items = items,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    placement = placement,
                    onDismiss = { open = false },
                ),
            )
        }
    }
}

@Composable
private fun ComposePopupOverlay(
    request: ComposePopupRequest,
    onFinished: () -> Unit,
) {
    val density = LocalDensity.current
    val densityValue = density.density
    val marginPx = with(density) { ComposeTokens.POPUP_SCREEN_MARGIN.dp.roundToPx() }
    val overlapPx = with(density) { ComposeTokens.POPUP_ANCHOR_OVERLAP.dp.roundToPx() }
    val view = LocalView.current
    val windowSize = remember(view) {
        IntSize(
            view.width.takeIf { it > 0 } ?: 1080,
            view.height.takeIf { it > 0 } ?: 2400,
        )
    }
    val safe = remember(view) {
        val insets = ViewCompat.getRootWindowInsets(view)
        val types = WindowInsetsCompat.Type.systemBars() or
            WindowInsetsCompat.Type.displayCutout() or
            WindowInsetsCompat.Type.ime()
        val i = insets?.getInsets(types)
        PopupInsets(i?.left ?: 0, i?.top ?: 0, i?.right ?: 0, i?.bottom ?: 0)
    }

    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val clock = remember { Animatable(0f) }

    var displayPath by remember { mutableStateOf<List<Int>>(emptyList()) }
    val unfold = remember { Animatable(1f) }
    var folding by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        clock.snapTo(0f)
        clock.animateTo(1f, tween(POPUP_OPEN_MILLIS, easing = LinearEasing))
    }

    fun closeWith(action: (() -> Unit)?) {
        if (closing) return
        closing = true
        action?.invoke()
        scope.launch {
            clock.snapTo(0f)
            clock.animateTo(1f, tween(POPUP_CLOSE_MILLIS, easing = LinearEasing))
            request.onDismiss()
            onFinished()
        }
    }

    fun pushSubmenu(index: Int) {
        if (folding) return
        displayPath = displayPath + index
        scope.launch {
            unfold.snapTo(0f)
            unfold.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 260f))
        }
    }

    fun popSubmenu() {
        if (displayPath.isEmpty() || folding) return
        folding = true
        scope.launch {
            unfold.animateTo(0f, spring(dampingRatio = 1f, stiffness = 260f))
            if (folding) {
                displayPath = displayPath.dropLast(1)
                unfold.snapTo(1f)
                folding = false
            }
        }
    }

    fun dismissRequest() {
        if (displayPath.isNotEmpty() && !folding) popSubmenu() else closeWith(null)
    }

    BackHandler(enabled = true) { dismissRequest() }

    val levels = ArrayList<List<ComposeMenuItem>>()
    levels.add(request.items)
    var owner: ComposeMenuItem? = null
    for (index in displayPath) {
        val current = levels.last()
        val item = current.getOrNull(index) ?: break
        if (item.subItems.isEmpty()) break
        owner = item
        levels.add(item.subItems)
    }
    val activeItems = levels.last()

    val maxHeight = (ComposeTokens.POPUP_DEFAULT_MAX_VISIBLE_ITEMS + 0.5f) *
        (ComposeTokens.POPUP_ITEM_PADDING_V * 2 + ComposeTokens.BODY_LEADING * request.textScale)

    var cardSize by remember { mutableStateOf(IntSize.Zero) }
    var rootWidth by remember { mutableStateOf(0) }
    LaunchedEffect(folding, displayPath, cardSize.width) {
        if (!folding && displayPath.isEmpty() && cardSize.width > 0) {
            rootWidth = cardSize.width
        }
    }
    val minWidthDp = if (displayPath.isEmpty() || rootWidth <= 0) {
        ComposeTokens.POPUP_MIN_WIDTH
    } else {
        maxOf(ComposeTokens.POPUP_MIN_WIDTH, rootWidth * 1.12f / densityValue)
    }
    val cardW = cardSize.width
    val cardH = cardSize.height
    val ready = cardW > 0 && cardH > 0
    val cardPos = if (ready) {
        popupCardPosition(
            anchor = request.anchor,
            windowSize = windowSize,
            cardW = cardW,
            cardH = cardH,
            placement = request.placement,
            safe = safe,
            margin = marginPx,
            overlap = overlapPx,
        )
    } else {
        IntOffset.Zero
    }
    val anchorCenter = Offset(request.anchor.center.x.toFloat(), request.anchor.center.y.toFloat())
    val cardCenter = Offset(cardPos.x + cardW / 2f, cardPos.y + cardH / 2f)
    val cardRadius = ComposeTokens.CORNER_STANDARD * densityValue
    val startScale = if (ready) {
        (POPUP_PLATTER_IN_CONTROL * min(request.anchor.width, request.anchor.height) / cardW)
            .coerceAtMost(1f)
    } else {
        0f
    }
    var scale = 0f
    var cornerLocal = cardRadius
    var contentAlpha = 0f
    var shadowStrength = 0f
    var platterCenter = cardCenter
    if (ready) {
        if (!closing) {
            val time = clock.value * (POPUP_OPEN_MILLIS / 1000f)
            val progress = springValue(400f, 0.754f, time)
            scale = startScale + (1f - startScale) * progress
            val cornerX = springValue(
                stiffness = 324f,
                ratio = 0.75f,
                time = max(0f, time - POPUP_CORNERS_DELAY),
                from = 1f,
                to = 0f,
            )
            cornerLocal = min(
                cardH / 2f,
                cardRadius + cardW * POPUP_CORNERS_REACH_PER_WIDTH * cornerX,
            )
            contentAlpha = progress.coerceIn(0f, 1f)
            shadowStrength = progress.coerceIn(0f, 1f)
            platterCenter = Offset(
                anchorCenter.x + (cardCenter.x - anchorCenter.x) * progress,
                anchorCenter.y + (cardCenter.y - anchorCenter.y) * progress,
            )
        } else {
            val time = clock.value * (POPUP_CLOSE_MILLIS / 1000f)
            val raw = springValue(165f, 0.8f, time)
            val ringing = 1f - easeIn(((time - 0.4f) / 0.1f).coerceIn(0f, 1f))
            val effective = (1f + (raw - 1f) * ringing).coerceIn(0f, 1.05f)
            scale = 1f + (startScale - 1f) * effective
            cornerLocal = (min(cardH / 2f, cardRadius) +
                (cardH / 2f - min(cardH / 2f, cardRadius)) * effective)
            contentAlpha = (1f - easeOut((time / POPUP_CONTENT_OUT_SECONDS).coerceIn(0f, 1f)))
                .coerceIn(0f, 1f)
            shadowStrength = (1f - effective).coerceIn(0f, 1f)
            platterCenter = Offset(
                cardCenter.x + (anchorCenter.x - cardCenter.x) * effective,
                cardCenter.y + (anchorCenter.y - cardCenter.y) * effective,
            )
        }
    }
    val shape = remember(cornerLocal) {
        RoundedSuperellipseShape(cornerLocal, cornerLocal, cornerLocal, cornerLocal)
    }

    Box(
        Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { dismissRequest() },
            ),
    ) {
        if (ready) {
            Canvas(Modifier.fillMaxSize()) {
                val platterW = cardW * scale
                val platterH = cardH * scale
                val platterRect = Size(platterW, platterH)
                val platterShape = RoundedSuperellipseShape(
                    cornerLocal * scale,
                    cornerLocal * scale,
                    cornerLocal * scale,
                    cornerLocal * scale,
                )
                val outline = platterShape.createOutline(platterRect, layoutDirection, this)
                val path = (outline as? Outline.Generic)?.path ?: return@Canvas
                val placed = path.apply {
                    translate(Offset(platterCenter.x - platterW / 2f, platterCenter.y - platterH / 2f))
                }
                drawPopupPlatter(placed, request.colors, shadowStrength, densityValue)
            }
        }
        Box(
            propagateMinConstraints = true,
            modifier = Modifier
                .widthIn(
                    min = minWidthDp.dp,
                    max = ComposeTokens.POPUP_MAX_WIDTH.dp,
                )
                .onSizeChanged { cardSize = it }
                .offset { IntOffset(cardPos.x, cardPos.y) }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = if (ready) platterCenter.x - cardCenter.x else 0f
                    translationY = if (ready) platterCenter.y - cardCenter.y else 0f
                    alpha = if (ready) 1f else 0f
                }
                .clip(shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Box(
                Modifier
                    .graphicsLayer { alpha = contentAlpha }
                    .padding(ComposeTokens.POPUP_CARD_INSET.dp),
            ) {
                Column(
                    Modifier
                        .widthIn(
                            min = (minWidthDp - ComposeTokens.POPUP_CARD_INSET * 2f)
                                .coerceAtLeast(0f).dp,
                            max = (ComposeTokens.POPUP_MAX_WIDTH -
                                ComposeTokens.POPUP_CARD_INSET * 2f).dp,
                        )
                        .width(IntrinsicSize.Max)
                        .then(
                            if (maxHeight > 0f) {
                                Modifier.heightIn(max = maxHeight.dp)
                            } else {
                                Modifier
                            },
                        )
                        .verticalScroll(rememberScrollState())
                        .animateContentSize(
                            animationSpec = spring(dampingRatio = 0.75f, stiffness = 300f),
                        ),
                ) {
                    if (owner != null) {
                        PopupMenuRow(
                            item = owner,
                            colors = request.colors,
                            textScale = request.textScale,
                            styles = request.styles,
                            isOwner = true,
                            arrowRotation = 90f * unfold.value,
                            onTap = { popSubmenu() },
                        )
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = ComposeTokens.POPUP_CARD_INSET.dp)
                                .height(1.dp)
                                .background(request.colors.divider),
                        )
                    }
                    Box(
                        Modifier.graphicsLayer {
                            alpha = unfold.value.coerceIn(0f, 1f)
                        },
                    ) {
                        Column {
                            activeItems.forEachIndexed { index, item ->
                                if (index > 0 && item.sectionBefore) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(ComposeTokens.POPUP_DIVIDER_HEIGHT.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .height(1.dp)
                                                .background(request.colors.divider),
                                        )
                                    }
                                }
                                PopupMenuRow(
                                    item = item,
                                    colors = request.colors,
                                    textScale = request.textScale,
                                    styles = request.styles,
                                    onTap = if (
                                        item.subItems.isNotEmpty() || item.onPressed != null
                                    ) {
                                        {
                                            when {
                                                item.subItems.isNotEmpty() -> pushSubmenu(index)
                                                item.onPressed != null -> closeWith(item.onPressed)
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawPopupPlatter(
    path: androidx.compose.ui.graphics.Path,
    colors: ComposeColors,
    strength: Float,
    density: Float,
) {
    val androidPath = path.asAndroidPath()
    val native = drawContext.canvas.nativeCanvas
    val fill = colors.floating.toArgb()
    val strengthScale = if (colors.brightnessDark) 3f else 1f
    if (strength > 0.01f) {
        fun shadowLayer(blurDp: Float, dyDp: Float, alpha: Float) {
            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
            paint.color = fill
            paint.setShadowLayer(
                blurDp * density,
                0f,
                dyDp * density,
                colors.shadow.copy(alpha = alpha * strengthScale * strength).toArgb(),
            )
            native.drawPath(androidPath, paint)
        }
        shadowLayer(10f, 2f, 0.05f)
        shadowLayer(30f, 4f, 0.04f)
    }
    val fillPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    fillPaint.color = fill
    native.drawPath(androidPath, fillPaint)
}

@Composable
private fun PopupMenuRow(
    item: ComposeMenuItem,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onTap: (() -> Unit)?,
    isOwner: Boolean = false,
    arrowRotation: Float = 0f,
) {
    val enabled = onTap != null
    val color = if (item.danger) colors.error else colors.onSurface
    val foreground = if (enabled) color else color.copy(alpha = 0.3f)
    val hasArrow = item.subItems.isNotEmpty() || item.checked == true
    val shape = remember {
        val density = 1f
        RoundedSuperellipseShape(
            ComposeTokens.CORNER_STANDARD * density,
            ComposeTokens.CORNER_STANDARD * density,
            ComposeTokens.CORNER_STANDARD * density,
            ComposeTokens.CORNER_STANDARD * density,
        )
    }
    val paddingH = ComposeTokens.POPUP_ITEM_PADDING_H
    val paddingEnd = if (hasArrow) ComposeTokens.POPUP_ITEM_ARROW_PADDING_RIGHT else paddingH
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.onSurface, bounded = true),
                enabled = enabled,
                onClick = { onTap?.invoke() },
            )
            .padding(
                start = paddingH.dp,
                end = paddingEnd.dp,
                top = ComposeTokens.POPUP_ITEM_PADDING_V.dp,
                bottom = ComposeTokens.POPUP_ITEM_PADDING_V.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.glyph != null) {
            TablerIcon(
                glyph = item.glyph,
                size = ComposeTokens.POPUP_ITEM_ICON_SIZE,
                color = foreground,
                styles = styles,
            )
            Spacer(Modifier.width(12.dp))
        }
        ComposeText(
            text = item.label,
            modifier = Modifier.weight(1f),
            style = styles.body(textScale, foreground),
            maxLines = 1,
        )
        if (item.checked == true) {
            Spacer(Modifier.width(8.dp))
            TablerIcon(
                glyph = ComposeGlyphs.CHECK,
                size = ComposeTokens.POPUP_SUBMENU_ARROW_SIZE,
                color = foreground,
                styles = styles,
            )
        } else if (item.subItems.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.graphicsLayer {
                    rotationZ = if (isOwner) arrowRotation else 0f
                },
            ) {
                TablerIcon(
                    glyph = ComposeGlyphs.CHEVRON_RIGHT,
                    size = ComposeTokens.POPUP_SUBMENU_ARROW_SIZE,
                    color = foreground,
                    styles = styles,
                )
            }
        }
    }
}
