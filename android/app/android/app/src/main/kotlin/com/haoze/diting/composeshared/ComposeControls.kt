package com.haoze.diting.composeshared

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.graphics.Paint as AndroidPaint
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

private val EaseOutBack = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
private val EaseOutCubic = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)

private fun lerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

private fun lerpColor(start: Color, stop: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = lerp(start.red, stop.red, t),
        green = lerp(start.green, stop.green, t),
        blue = lerp(start.blue, stop.blue, t),
        alpha = lerp(start.alpha, stop.alpha, t),
    )
}

/** Flutter `CommonSwitch` 的 Compose 复刻。 */
@Composable
internal fun ComposeSwitch(
    value: Boolean,
    colors: ComposeColors,
    onChanged: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val enabled = onChanged != null
    val scope = rememberCoroutineScope()
    val toggle = remember { Animatable(if (value) 1f else 0f) }
    val press = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    val density = LocalDensity.current.density
    val trackW = ComposeTokens.SWITCH_TRACK_WIDTH
    val trackH = ComposeTokens.SWITCH_TRACK_HEIGHT

    LaunchedEffect(value) {
        if (!dragging) {
            toggle.animateTo(
                targetValue = if (value) 1f else 0f,
                animationSpec = tween(
                    durationMillis = ComposeTokens.SWITCH_TOGGLE_MILLIS,
                    easing = EaseOutBack,
                ),
            )
        }
    }

    Box(
        modifier
            .size(
                width = (ComposeTokens.SWITCH_TRACK_WIDTH + ComposeTokens.SWITCH_INSET * 2).dp,
                height = 48.dp,
            )
            .then(
                if (!enabled) {
                    Modifier
                } else {
                    Modifier.pointerInput(enabled) {
                        val slop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            scope.launch {
                                press.animateTo(
                                    1f,
                                    tween(ComposeTokens.SWITCH_PRESS_MILLIS, easing = EaseOutCubic),
                                )
                            }
                            var moved = false
                            var total = 0f
                            var startValue = toggle.value
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val dx = change.position.x - change.previousPosition.x
                                if (!moved && abs(change.position.x - down.position.x) > slop) {
                                    moved = true
                                    dragging = true
                                    startValue = toggle.value
                                }
                                if (moved) {
                                    total += dx
                                    val span = (trackW - trackH) * density
                                    val next = (startValue + total / span).coerceIn(0f, 1f)
                                    scope.launch { toggle.snapTo(next) }
                                    change.consume()
                                }
                            }
                            if (moved) {
                                dragging = false
                                val flipped = (toggle.value >= 0.5f) != value
                                scope.launch {
                                    press.animateTo(
                                        0f,
                                        tween(ComposeTokens.SWITCH_PRESS_MILLIS, easing = EaseOutCubic),
                                    )
                                    if (flipped) {
                                        onChanged?.invoke(!value)
                                    } else {
                                        toggle.animateTo(
                                            if (value) 1f else 0f,
                                            tween(
                                                durationMillis = ComposeTokens.SWITCH_TOGGLE_MILLIS,
                                                easing = EaseOutBack,
                                            ),
                                        )
                                    }
                                }
                            } else {
                                onChanged?.invoke(!value)
                                scope.launch {
                                    delay(ComposeTokens.SWITCH_TAP_LIFT_MILLIS.toLong())
                                    press.animateTo(
                                        0f,
                                        tween(ComposeTokens.SWITCH_PRESS_MILLIS, easing = EaseOutCubic),
                                    )
                                }
                            }
                        }
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(trackW.dp, trackH.dp)) {
            val w = size.width
            val h = size.height
            val on = toggle.value.coerceIn(0f, 1f)
            val lift = press.value.coerceIn(0f, 1f)
            val trackColor = if (enabled) {
                lerpColor(colors.surfaceContainerHighest, colors.primary, on)
            } else {
                lerpColor(
                    colors.surfaceContainerHighest.copy(alpha = 0.12f),
                    colors.onSurface.copy(alpha = 0.12f),
                    on,
                )
            }
            val radiusPx = ComposeTokens.CORNER_STANDARD * density
            val trackShape = RoundedSuperellipseShape(radiusPx, radiusPx, radiusPx, radiusPx)
            val trackPath = (trackShape.createOutline(Size(w, h), layoutDirection, this) as Outline.Generic).path
            drawPath(trackPath, trackColor)

            val stretch = sin(PI * on.toDouble()).toFloat()
            val baseW = lerp(ComposeTokens.SWITCH_THUMB, ComposeTokens.SWITCH_MID_THUMB_WIDTH, stretch)
            val baseH = lerp(ComposeTokens.SWITCH_THUMB, ComposeTokens.SWITCH_MID_THUMB_HEIGHT, stretch)
            val heldW = ComposeTokens.SWITCH_HELD_THUMB + 10f * stretch
            val heldH = ComposeTokens.SWITCH_HELD_THUMB - 2f * stretch
            val thumbW = lerp(baseW, heldW, lift) * density
            val thumbH = lerp(baseH, heldH, lift) * density
            val along = (trackH / 2f + (trackW - trackH) * toggle.value) * density
            val cx = along
            val cy = h / 2f
            val thumbColor = if (enabled) {
                lerpColor(colors.outline, colors.onPrimary, on)
            } else {
                lerpColor(colors.onSurface.copy(alpha = 0.38f), colors.surface, on)
            }
            val thumbFill = lerpColor(thumbColor, Color.White, lift)
            val thumbShape = RoundedSuperellipseShape(radiusPx, radiusPx, radiusPx, radiusPx)
            val thumbPath = (thumbShape.createOutline(Size(thumbW, thumbH), layoutDirection, this) as Outline.Generic)
                .path
            thumbPath.translate(Offset(cx - thumbW / 2f, cy - thumbH / 2f))
            if (lift > 0f) {
                val androidPath = thumbPath.asAndroidPath()
                val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
                paint.color = thumbFill.toArgb()
                paint.setShadowLayer(
                    6f * density,
                    0f,
                    2f * density,
                    colors.shadow.copy(alpha = 0.2f * lift).toArgb(),
                )
                drawIntoCanvas { canvas -> canvas.nativeCanvas.drawPath(androidPath, paint) }
            } else {
                drawPath(thumbPath, thumbFill)
            }
        }
    }
}

/** Flutter `AppCheckbox` 的 Compose 复刻（`isCircle` 对应圆形/圆角方框两种形态）。 */
@Composable
internal fun ComposeCheckbox(
    checked: Boolean,
    colors: ComposeColors,
    onChanged: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    isCircle: Boolean = true,
) {
    val enabled = onChanged != null
    val progress = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked) {
        progress.animateTo(
            targetValue = if (checked) 1f else 0f,
            animationSpec = tween(ComposeTokens.CHECKBOX_ANIMATION_MILLIS, easing = EaseOutCubic),
        )
    }
    val press = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val active = if (enabled) colors.primary else colors.onSurface.copy(alpha = 0.38f)
    val idle = if (enabled) colors.onSurfaceVariant else colors.onSurface.copy(alpha = 0.38f)
    val mark = if (enabled) colors.onPrimary else colors.surface
    val boxSize = ComposeTokens.CHECKBOX_BOX
    val density = LocalDensity.current.density
    Box(
        modifier
            .size(ComposeTokens.CHECKBOX_TARGET.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    scope.launch {
                        press.animateTo(
                            1f,
                            tween(ComposeTokens.CHECKBOX_ANIMATION_MILLIS, easing = LinearEasing),
                        )
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                    }
                    scope.launch {
                        press.animateTo(
                            0f,
                            tween(ComposeTokens.CHECKBOX_ANIMATION_MILLIS, easing = LinearEasing),
                        )
                    }
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = { onChanged?.invoke(!checked) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(ComposeTokens.CHECKBOX_PRESS_RADIUS.dp * 2)) {
            val radius = size.minDimension / 2f
            if (press.value > 0f) {
                drawCircle(
                    color = colors.primary.copy(alpha = 0.12f * press.value),
                    radius = radius,
                )
            }
            val boxPx = boxSize * density
            val left = (size.width - boxPx) / 2f
            val top = (size.height - boxPx) / 2f
            val t = progress.value
            val corner = (if (isCircle) boxSize / 2f else 2f) * density
            // 与 Flutter AppCheckbox 一致：描边路径为 box 内缩 1dp 后的形状，
            // 填充与勾选路径基于完整 box；描边/填充按动画进度交叉淡入淡出。
            if (t < 1f) {
                val outline = roundedSuperellipsePath(
                    width = boxPx - 2f * density,
                    height = boxPx - 2f * density,
                    topLeft = corner,
                    topRight = corner,
                    bottomRight = corner,
                    bottomLeft = corner,
                )
                translate(left + density, top + density) {
                    drawPath(
                        path = outline,
                        color = idle.copy(alpha = idle.alpha * (1f - t)),
                        style = Stroke(width = 2f * density),
                    )
                }
            }
            if (t > 0f) {
                val fill = roundedSuperellipsePath(
                    width = boxPx,
                    height = boxPx,
                    topLeft = corner,
                    topRight = corner,
                    bottomRight = corner,
                    bottomLeft = corner,
                )
                translate(left, top) {
                    drawPath(
                        path = fill,
                        color = active.copy(alpha = active.alpha * t),
                    )
                }
                val s = boxPx
                val check = Path().apply {
                    moveTo(s * 0.22f, s * 0.52f)
                    lineTo(s * 0.42f, s * 0.72f)
                    lineTo(s * 0.78f, s * 0.3f)
                }
                val measure = PathMeasure()
                measure.setPath(check, false)
                val partial = Path()
                measure.getSegment(0f, measure.length * t, partial, true)
                translate(left, top) {
                    drawPath(
                        path = partial,
                        color = mark,
                        style = Stroke(width = 2f * density, cap = StrokeCap.Square),
                    )
                }
            }
        }
    }
}

/** Flutter `SectionNote` 的 Compose 复刻。 */
@Composable
internal fun ComposeSectionNote(
    text: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    glyph: Int? = null,
    accent: Color? = null,
    modifier: Modifier = Modifier,
) {
    if (text.isEmpty()) return
    val scale = ComposeTokens.adaptiveScale(textScale)
    Row(
        modifier
            .fillMaxWidth()
            .padding(
                start = (16f * scale).dp,
                top = (8f * scale).dp,
                end = (16f * scale).dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(if (glyph == null) 0f.dp else (10f * scale).dp),
    ) {
        if (glyph != null) {
            Box(Modifier.padding(top = (2f * scale).dp)) {
                TablerIcon(
                    glyph = glyph,
                    size = 18f * scale,
                    color = accent ?: colors.onSurfaceVariant,
                    styles = styles,
                )
            }
        }
        ComposeText(
            text = text,
            modifier = Modifier.weight(1f),
            style = styles.supporting(textScale, colors.onSurfaceVariant),
        )
    }
}

/** Flutter `TonalButton`（section 尺寸）的 Compose 复刻。 */
@Composable
internal fun ComposeTonalButton(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    glyph: Int? = null,
    height: Float = ComposeTokens.TONAL_BUTTON_SECTION,
    background: Color = colors.card,
) {
    val elastic = rememberElasticPressState()
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val interaction = remember { MutableInteractionSource() }
    val enabled = onClick != null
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
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = colors.onSurface, bounded = true),
                enabled = enabled,
                onClick = { onClick?.invoke() },
            )
            .height(height.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (glyph == null) {
            ComposeText(
                text = label,
                style = styles.button(
                    textScale,
                    if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TablerIcon(
                    glyph = glyph,
                    size = ComposeTokens.TONAL_BUTTON_SECTION_ICON,
                    color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f),
                    styles = styles,
                )
                ComposeText(
                    text = label,
                    style = styles.button(
                        textScale,
                        if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Flutter `TextButton` 的 Compose 复刻（用于空状态/错误状态中的文字操作）。 */
@Composable
internal fun ComposeTextButton(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val enabled = onClick != null
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        modifier
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.primary, bounded = true),
                enabled = enabled,
                onClick = { onClick?.invoke() },
            )
            .heightIn(min = 40.dp)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        ComposeText(
            text = label,
            style = styles.button(
                textScale,
                if (enabled) colors.primary else colors.onSurface.copy(alpha = 0.38f),
            ),
            maxLines = 1,
        )
    }
}

/** 应用图标（`AppIconAvatar`）：40dp 圆角图标或占位字形。 */
@Composable
internal fun ComposeAppIcon(
    icon: androidx.compose.ui.graphics.ImageBitmap?,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    size: Float = ComposeTokens.APP_ICON_TILE_SIZE,
) {
    Box(
        modifier
            .size(size.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(ComposeTokens.CORNER_STANDARD.dp))
            .background(colors.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            androidx.compose.foundation.Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier.size(size.dp),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        } else {
            TablerIcon(
                glyph = ComposeGlyphs.LIST,
                size = size * 0.6f,
                color = colors.onSurfaceVariant,
                styles = styles,
            )
        }
    }
}

internal enum class ComposeEmptyIllustration { APPS, SEARCH, DATA, ERROR, LOGS, DNS, RULES }

/** 空状态占位（`AppListEmptyState` / `NullStatus`）。 */
@Composable
internal fun ComposeEmptyState(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    illustration: ComposeEmptyIllustration = ComposeEmptyIllustration.SEARCH,
) {
    val density = LocalDensity.current.density
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = ComposeTokens.EMPTY_STATE_MIN_HEIGHT.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 32.dp, vertical = 24.dp)
                .widthIn(max = 320.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ComposeEmptyIllustrationBox(
                illustration = illustration,
                colors = colors,
                styles = styles,
                density = density,
            )
            Spacer(Modifier.height(16.dp))
            ComposeText(
                text = label,
                style = styles.cardTitle(textScale, colors.onSurface).copy(
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                ),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ComposeEmptyIllustrationBox(
    illustration: ComposeEmptyIllustration,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    density: Float,
) {
    val side = 160f
    val shapePath = remember(illustration) { composeMaterialShapePath(illustration) }
    Box(Modifier.size(side.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(side.dp)) {
            val s = size.minDimension
            val c = Offset(size.width / 2f, size.height / 2f)
            fun drawShape(extent: Float, color: androidx.compose.ui.graphics.Color) {
                translate(c.x - extent / 2f, c.y - extent / 2f) {
                    scale(extent, extent, pivot = Offset.Zero) {
                        drawPath(shapePath, color)
                    }
                }
            }
            // 光晕：与主体同形，范围 0.84 / 0.72。
            drawShape(s * 0.84f, colors.primary.copy(alpha = 0.14f))
            drawShape(s * 0.72f, colors.primaryContainer)
            // 点缀：blob / dot / ring。
            val blobCenter = Offset(c.x - 0.32f * s, c.y + 0.30f * s)
            val blobSize = s * 0.14f
            rotate(15f, blobCenter) {
                drawRoundRect(
                    color = colors.tertiaryContainer,
                    topLeft = Offset(blobCenter.x - blobSize / 2f, blobCenter.y - blobSize / 2f),
                    size = Size(blobSize, blobSize),
                    cornerRadius = CornerRadius(blobSize * 0.32f, blobSize * 0.32f),
                )
            }
            drawCircle(
                color = colors.tertiary,
                radius = s * 0.025f,
                center = Offset(c.x - 0.40f * s, c.y - 0.18f * s),
            )
            val ringCenter = Offset(c.x + 0.42f * s, c.y + 0.15f * s)
            val ringDiameter = s * 0.075f
            drawCircle(
                color = colors.primary,
                radius = (ringDiameter - ringDiameter * 0.28f) / 2f,
                center = ringCenter,
                style = Stroke(width = ringDiameter * 0.28f),
            )
        }
        TablerIcon(
            glyph = if (illustration == ComposeEmptyIllustration.SEARCH) ComposeGlyphs.SEARCH else ComposeGlyphs.LIST,
            size = side * 0.4f,
            color = colors.onPrimaryContainer,
            styles = styles,
        )
    }
}

/** 搜索框（`SearchField`），带清空按钮。 */
@Composable
internal fun ComposeSearchField(
    value: String,
    hint: String,
    clearTooltip: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    height: Float = ComposeTokens.SEARCH_HEIGHT,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(shape)
            .background(colors.card)
            .padding(start = ComposeTokens.SEARCH_GLYPH_INSET.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TablerIcon(
            glyph = ComposeGlyphs.SEARCH,
            size = 20f,
            color = colors.onSurfaceVariant,
            styles = styles,
        )
        Spacer(Modifier.width((ComposeTokens.SEARCH_TEXT_INSET - ComposeTokens.SEARCH_GLYPH_INSET - 20f).dp))
        androidx.compose.foundation.text.BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            singleLine = true,
            textStyle = styles.body(textScale, colors.onSurface),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.primary),
            decorationBox = { inner ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        ComposeText(
                            text = hint,
                            style = styles.body(textScale, colors.onSurfaceVariant),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        if (value.isNotEmpty()) {
            Box(
                Modifier
                    .size(ComposeTokens.SEARCH_CLEAR_REACH.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onValueChange("") },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                TablerIcon(
                    glyph = ComposeGlyphs.CIRCLE_X_FILLED,
                    size = ComposeTokens.SEARCH_CLEAR_SIZE,
                    color = colors.onSurface,
                    styles = styles,
                )
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
    }
}

/** 搜索框外层的 250ms 防抖包装（`DebouncedSearchField`）。 */
@Composable
internal fun ComposeDebouncedSearchField(
    hint: String,
    clearTooltip: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(
        start = 16.dp,
        top = ComposeTokens.SEARCH_PADDING_TOP.dp,
        end = 16.dp,
    ),
) {
    var text by remember { mutableStateOf("") }
    LaunchedEffect(text) {
        if (text.isEmpty()) return@LaunchedEffect
        kotlinx.coroutines.delay(ComposeTokens.SEARCH_DEBOUNCE_MILLIS)
        onChanged(text)
    }
    Box(modifier.padding(padding)) {
        ComposeSearchField(
            value = text,
            hint = hint,
            clearTooltip = clearTooltip,
            colors = colors,
            textScale = textScale,
            styles = styles,
            onValueChange = { next ->
                text = next
                if (next.isEmpty()) onChanged("")
            },
        )
    }
}

@Composable
internal fun ComposeCircleLoading(
    color: Color,
    size: Float = 24f,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val transition = rememberInfiniteTransition(label = "loading")
    val turns by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "turn",
    )
    Canvas(modifier.size(size.dp)) {
        // 与 Flutter `_CometRingPainter` 一致：20/24 活跃区、彗尾 72%、尾端圆点。
        val side = this.size.minDimension
        val strokeWidth = max(side / 12f, 1.5f * density)
        val radius = (side * (20f / 24f) - strokeWidth) / 2f
        if (radius <= 0f) return@Canvas
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(
            color = color.copy(alpha = 0.12f),
            radius = radius,
            center = center,
            style = Stroke(width = strokeWidth),
        )
        val tail = 0.72f
        val sweep = tail * 360f
        rotate(degrees = turns * 360f, pivot = center) {
            val brush = Brush.sweepGradient(
                colorStops = arrayOf(
                    0f to color.copy(alpha = 0f),
                    tail / 2f to color.copy(alpha = 0.3f),
                    tail to color,
                    tail to color.copy(alpha = 0f),
                    1f to color.copy(alpha = 0f),
                ),
                center = center,
            )
            drawArc(
                brush = brush,
                startAngle = 0f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = strokeWidth),
            )
            val rad = Math.toRadians(sweep.toDouble())
            val tailCenter = Offset(
                center.x + (kotlin.math.cos(rad) * radius).toFloat(),
                center.y + (kotlin.math.sin(rad) * radius).toFloat(),
            )
            drawCircle(color = color, radius = strokeWidth / 2f, center = tailCenter)
        }
    }
}

/** 选中标记（`SelectionCheck`）：24dp 主色 check 图标。 */
@Composable
internal fun ComposeSelectionCheck(
    colors: ComposeColors,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.size(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        TablerIcon(
            glyph = ComposeGlyphs.CHECK,
            size = 24f,
            color = colors.primary,
            styles = styles,
        )
    }
}

/** 用于列表卡片的统一行高计算。 */
internal fun composeRowHeight(textScale: Float, twoLine: Boolean): Float =
    if (twoLine) ComposeTokens.twoLineRowHeight(textScale) else ComposeTokens.rowHeight(textScale)

/** 列表行右侧「当前值 + 选择箭头」按钮（`ListItem.options` 的 `_OptionsValueButton`）。 */
@Composable
internal fun ComposeOptionValueButton(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Float = 48f,
    iconSize: Float = 18f,
    maxLabelWidth: Float = 160f,
) {
    Row(
        modifier
            .height(height.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.onSurface, bounded = true),
                onClick = onClick,
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ComposeText(
            text = label,
            modifier = Modifier.widthIn(max = maxLabelWidth.dp),
            style = styles.rowTitle(textScale, colors.onSurfaceVariant),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(4.dp))
        TablerIcon(
            glyph = ComposeGlyphs.SELECTOR,
            size = iconSize,
            color = colors.onSurfaceVariant,
            styles = styles,
        )
    }
}
