package com.haoze.diting.appearance

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeDialogAction
import com.haoze.diting.composeshared.ComposeDialogActionKind
import com.haoze.diting.composeshared.ComposeDialogShell
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlinx.coroutines.coroutineScope
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
internal fun ColorScreen(
    env: AppearanceScreenEnv,
    swatches: Map<Int, AppearanceSwatch>,
    onAddColor: () -> Unit,
    onDeleteColor: (Int) -> Unit,
    onThemeChanged: () -> Unit,
) {
    val colors = env.colors
    val data = env.data
    val dynamicAvailable = data.systemColor != null
    val dynamicSeed = data.systemColor ?: DEFAULT_PRIMARY_COLOR
    fun select(color: Int?) {
        env.update(false) { env.store.selectColor(color) }
        onThemeChanged()
    }
    AppearancePage(
        title = env.ui.text("appearancePaletteTitle"),
        colors = colors,
        textScale = env.textScale,
        styles = env.styles,
        topInset = env.topInset,
        listTopPadding = env.listTopPadding,
        bottomSpace = env.bottomSpace,
        onBack = env.back,
    ) {
        AppearanceSectionHeader(
            title = env.ui.text("appearancePaletteInfoLabel"),
            colors = colors,
            textScale = env.textScale,
            styles = env.styles,
            trailing = if (dynamicAvailable) {
                {
                    Box(
                        Modifier
                            .height(32.dp)
                            .clip(
                                RoundedSuperellipseShape(
                                    ComposeTokens.CORNER_STANDARD * LocalDensity.current.density,
                                    ComposeTokens.CORNER_STANDARD * LocalDensity.current.density,
                                    ComposeTokens.CORNER_STANDARD * LocalDensity.current.density,
                                    ComposeTokens.CORNER_STANDARD * LocalDensity.current.density,
                                ),
                            )
                            .background(colors.onSurface.copy(alpha = 0.12f))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ComposeText(
                            text = env.ui.text("appearanceDynamicColor"),
                            style = env.styles.supporting(env.textScale, colors.onSurfaceVariant),
                            maxLines = 1,
                        )
                    }
                }
            } else {
                null
            },
            actions = if (!data.isThemeColorDefault()) {
                {
                    TonalIconButton(
                        glyph = ComposeGlyphs.ROTATE_CLOCKWISE,
                        iconSize = ComposeTokens.TONAL_BUTTON_SECTION_ICON,
                        colors = colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        tooltip = env.ui.text("commonReset"),
                        buttonSize = ComposeTokens.TONAL_BUTTON_SECTION,
                        onClick = {
                            env.update(false) { env.store.resetColors() }
                            onThemeChanged()
                        },
                    )
                }
            } else {
                null
            },
        )
        Box(Modifier.padding(horizontal = 16.dp)) {
            ComposeCard(colors = colors, padding = PaddingValues(16.dp)) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val density = LocalDensity.current
                    val gap = 16f
                    val columns = max(ceil(maxWidth.value / 96f).toInt(), 3)
                    val itemWidth = (maxWidth.value - (columns - 1) * gap) / columns
                    val items = buildList {
                        add(
                            SwatchSpec(
                                seed = dynamicSeed,
                                label = if (dynamicAvailable) env.ui.text("appearanceDynamicColor") else env.ui.text("commonFollowSystem"),
                                selected = data.selectedColor == null,
                                dynamic = true,
                                onClick = { select(null) },
                            ),
                        )
                        for (color in data.themeColors) {
                            add(
                                SwatchSpec(
                                    seed = color,
                                    label = themeColorHex(color),
                                    selected = data.selectedColor == color,
                                    dynamic = false,
                                    onClick = { select(color) },
                                    onLongClick = { onDeleteColor(color) },
                                ),
                            )
                        }
                        add(
                            SwatchSpec(
                                seed = 0,
                                label = env.ui.text("appearanceAddColor"),
                                selected = false,
                                dynamic = false,
                                add = true,
                                onClick = onAddColor,
                            ),
                        )
                    }
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(gap.dp),
                    ) {
                        for (rowItems in items.chunked(columns)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(gap.dp)) {
                                for (item in rowItems) {
                                    PaletteSwatch(
                                        spec = item,
                                        widthDp = itemWidth,
                                        swatch = swatches[item.seed],
                                        colors = colors,
                                        env = env,
                                        modifier = Modifier.size(itemWidth.dp),
                                    )
                                }
                                repeat(columns - rowItems.size) {
                                    Spacer(Modifier.width(itemWidth.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class SwatchSpec(
    val seed: Int,
    val label: String,
    val selected: Boolean,
    val dynamic: Boolean,
    val add: Boolean = false,
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
)

@Composable
private fun PaletteSwatch(
    spec: SwatchSpec,
    widthDp: Float,
    swatch: AppearanceSwatch?,
    colors: ComposeColors,
    env: AppearanceScreenEnv,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    if (spec.add) {
        Box(
            modifier
                .clip(shape)
                .background(colors.block)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = colors.onSurface, bounded = true),
                    onClick = spec.onClick,
                )
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            TablerIcon(
                glyph = ComposeGlyphs.PLUS,
                size = 32f,
                color = colors.primary,
                styles = env.styles,
            )
        }
        return
    }
    val fill = if (spec.selected) colors.secondaryContainer else colors.card
    val side = if (spec.selected) colors.primary else colors.outlineVariant
    val sideWidth = if (spec.selected) 2.dp else 1.dp
    val triple = swatch ?: AppearanceSwatch(spec.seed, spec.seed, spec.seed)
    Box(
        modifier
            .clip(shape)
            .background(fill)
            .border(sideWidth, side, shape)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.onSurface, bounded = true),
                onClick = spec.onClick,
                onLongClick = spec.onLongClick,
            )
            .padding(8.dp),
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(36.dp)),
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .background(Color(triple.primary)),
            )
            Column(Modifier.weight(1f).fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth().background(Color(triple.secondary)))
                Box(Modifier.weight(1f).fillMaxWidth().background(Color(triple.tertiary)))
            }
        }
        if (spec.selected) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(colors.inversePrimary.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center,
            ) {
                TablerIcon(
                    glyph = ComposeGlyphs.CHECK,
                    size = 17f,
                    color = colors.onSurface,
                    styles = env.styles,
                )
            }
        }
        if (spec.dynamic) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(colors.surface.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center,
            ) {
                TablerIcon(
                    glyph = ComposeGlyphs.COLOR_PICKER,
                    size = 15f,
                    color = colors.onSurfaceVariant,
                    styles = env.styles,
                )
            }
        }
    }
}

@Composable
internal fun AddColorDialog(
    color: Int,
    onColorChange: (Int) -> Unit,
    onEditHex: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    env: AppearanceScreenEnv,
) {
    val colors = env.colors
    val foreground = if (colorLuminance(color) > 0.5f) Color.Black else Color.White
    ComposeDialogShell(
        title = env.ui.text("appearanceAddColor"),
        hasFields = false,
        colors = colors,
        textScale = env.textScale,
        styles = env.styles,
        onDismiss = onCancel,
        actions = listOf(
            ComposeDialogAction(
                label = env.ui.text("uiCancel"),
                kind = ComposeDialogActionKind.NEUTRAL,
                onClick = onCancel,
            ),
            ComposeDialogAction(
                label = env.ui.text("commonSave"),
                kind = ComposeDialogActionKind.DEFAULT,
                onClick = onSave,
            ),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ColorPalettePicker(
                color = color,
                onColorChange = onColorChange,
                modifier = Modifier.size(250.dp),
            )
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(Color(color))
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = foreground, bounded = true),
                        onClick = onEditHex,
                    )
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                ComposeText(
                    text = themeColorHex(color),
                    style = env.styles.button(env.textScale, foreground),
                    maxLines = 1,
                )
            }
        }
    }
}

internal fun colorLuminance(argb: Int): Float {
    fun channel(c: Int): Float {
        val s = c / 255f
        return if (s <= 0.03928f) s / 12.92f else Math.pow(((s + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    }
    return 0.2126f * channel((argb shr 16) and 0xFF) +
        0.7152f * channel((argb shr 8) and 0xFF) +
        0.0722f * channel(argb and 0xFF)
}

private enum class PickerHit { NONE, SQUARE, TRACK }

@Composable
internal fun ColorPalettePicker(
    color: Int,
    onColorChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val alpha = (color ushr 24) and 0xFF
    val hsvInitial = remember(color) { FloatArray(3).also { AndroidColor.colorToHSV(color, it) } }
    var hue by remember { mutableFloatStateOf(hsvInitial[0]) }
    var saturation by remember { mutableFloatStateOf(hsvInitial[1]) }
    var value by remember { mutableFloatStateOf(hsvInitial[2]) }
    LaunchedEffect(color) {
        val currentArgb = argbOf(hue, saturation, value, alpha)
        if (currentArgb != color) {
            val hsv = FloatArray(3)
            AndroidColor.colorToHSV(color, hsv)
            hue = hsv[0]
            saturation = hsv[1]
            value = hsv[2]
        }
    }
    fun emit() {
        val next = argbOf(hue, saturation, value, alpha)
        if (next != color) onColorChange(next)
    }
    val density = LocalDensity.current
    Box(
        modifier.pointerInput(Unit) {
            val thicknessPx = 20f * density.density
            val paddingPx = 8f * density.density
            fun trackCenterRadius(w: Float, h: Float) =
                min(w, h) / 2f - thicknessPx / 2f
            fun squareRadius(w: Float, h: Float): Float {
                val r = trackCenterRadius(w, h)
                return (r - thicknessPx / 2f - paddingPx) / sqrt(2f)
            }
            fun hitMode(position: Offset, w: Float, h: Float): PickerHit {
                val dx = position.x - w / 2f
                val dy = position.y - h / 2f
                val sq = squareRadius(w, h)
                if (abs(dx) < sq && abs(dy) < sq) return PickerHit.SQUARE
                val length = sqrt(dx * dx + dy * dy)
                val radius = min(w, h) / 2f - thicknessPx
                if (length >= radius && length <= radius + thicknessPx) return PickerHit.TRACK
                return PickerHit.NONE
            }
            fun updateAt(position: Offset, mode: PickerHit, w: Float, h: Float) {
                val dx = position.x - w / 2f
                val dy = position.y - h / 2f
                when (mode) {
                    PickerHit.SQUARE -> {
                        val sq = squareRadius(w, h)
                        saturation = (dx * 0.5f / sq + 0.5f).coerceIn(0f, 1f)
                        value = (0.5f - dy * 0.5f / sq).coerceIn(0f, 1f)
                        emit()
                    }
                    PickerHit.TRACK -> {
                        hue = ((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI) + 360.0).toFloat() % 360f
                        emit()
                    }
                    PickerHit.NONE -> Unit
                }
            }
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.toFloat()
                val h = size.height.toFloat()
                val mode = hitMode(down.position, w, h)
                updateAt(down.position, mode, w, h)
                down.consume()
                if (mode != PickerHit.NONE) {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        updateAt(change.position, mode, w, h)
                        change.consume()
                    }
                }
            }
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val thickness = 20f * density.density
            val padding = 8f * density.density
            val center = Offset(size.width / 2f, size.height / 2f)
            val trackRadius = min(size.width, size.height) / 2f - thickness / 2f
            val squareRadius = (trackRadius - thickness / 2f - padding) / sqrt(2f)
            val squareRect = androidx.compose.ui.geometry.Rect(
                center.x - squareRadius,
                center.y - squareRadius,
                center.x + squareRadius,
                center.y + squareRadius,
            )
            val hueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(Color.White, hueColor),
                    startX = squareRect.left,
                    endX = squareRect.right,
                ),
                topLeft = Offset(squareRect.left, squareRect.top),
                size = Size(squareRect.width, squareRect.height),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black),
                    startY = squareRect.top,
                    endY = squareRect.bottom,
                ),
                topLeft = Offset(squareRect.left, squareRect.top),
                size = Size(squareRect.width, squareRect.height),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
            for (i in 0 until 360) {
                drawArc(
                    color = Color(AndroidColor.HSVToColor(floatArrayOf(i.toFloat(), 1f, 1f))),
                    startAngle = i - 0.5f,
                    sweepAngle = 1f,
                    useCenter = false,
                    topLeft = Offset(center.x - trackRadius, center.y - trackRadius),
                    size = Size(trackRadius * 2f, trackRadius * 2f),
                    style = Stroke(width = thickness),
                )
            }
            val thumbX = center.x + (saturation - 0.5f) * squareRadius / 0.5f
            val thumbY = center.y + (0.5f - value) * squareRadius / 0.5f
            val squareThumb = Offset(thumbX, thumbY)
            drawCircle(Color.Black, 12.dp.toPx(), squareThumb, style = Stroke(5.dp.toPx()))
            drawCircle(Color.White, 12.dp.toPx(), squareThumb, style = Stroke(3.dp.toPx()))
            val angle = ((hue + 360f) * PI / 180.0).toFloat()
            val trackThumb = Offset(
                center.x + cos(angle) * trackRadius,
                center.y + sin(angle) * trackRadius,
            )
            val trackThumbRadius = thickness / 2f + 4.dp.toPx()
            drawCircle(Color.Black, trackThumbRadius, trackThumb, style = Stroke(5.dp.toPx()))
            drawCircle(Color.White, trackThumbRadius, trackThumb, style = Stroke(3.dp.toPx()))
        }
    }
}

private fun argbOf(h: Float, s: Float, v: Float, alpha: Int): Int {
    val rgb = AndroidColor.HSVToColor(floatArrayOf(h, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))) and 0xFFFFFF
    return (alpha shl 24) or rgb
}
