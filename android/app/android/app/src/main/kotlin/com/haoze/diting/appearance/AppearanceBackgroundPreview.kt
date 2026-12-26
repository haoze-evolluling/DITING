package com.haoze.diting.appearance

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeNullStatus
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.ComposeSheet
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private fun effectLabel(env: AppearanceScreenEnv, effect: WallpaperEffect): String = when (effect) {
    WallpaperEffect.TOP -> env.ui.text("backgroundEffectTop")
    WallpaperEffect.CLEAR -> env.ui.text("backgroundEffectClear")
    WallpaperEffect.MUTED -> env.ui.text("backgroundEffectMuted")
    WallpaperEffect.BLUR -> env.ui.text("backgroundEffectBlur")
    WallpaperEffect.FADE -> env.ui.text("backgroundEffectFade")
    WallpaperEffect.ORIGINAL -> env.ui.text("backgroundEffectOriginal")
}

private fun targetRatioOf(env: AppearanceScreenEnv): Float {
    val chrome = env.ui.chrome
    val usableWidth = 900f
    return 9f / 16f
}

@Composable
internal fun WallpaperEffectPicker(
    env: AppearanceScreenEnv,
    bitmap: ImageBitmap,
    props: WallpaperProps,
    ratio: Float,
    isLight: Boolean,
    onSelected: (WallpaperEffect) -> Unit,
) {
    val colors = env.colors
    val density = LocalDensity.current.density
    val width = sqrt(10000f * ratio)
    val shape = remember(density) {
        val r = 12f * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .padding(vertical = 14.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (effect in WallpaperEffect.entries) {
                val selected = effect == props.effect
                Column(
                    Modifier.width(width.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val previewProps = props.copyWith(
                        effect = effect,
                        fade = null,
                        blur = null,
                        title = null,
                        opacity = null,
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(ratio)
                            .clip(shape)
                            .background(colors.page)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) colors.primary else colors.outlineVariant,
                                shape = shape,
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelected(effect) },
                            ),
                    ) {
                        WallpaperThumb(
                            bitmap = bitmap,
                            props = previewProps,
                            ratio = ratio,
                            isLight = isLight,
                            blurRadiusDp = (effect.blur * 0.16f).toFloat(),
                            colors = colors,
                            env = env,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    ComposeText(
                        text = effectLabel(env, effect),
                        style = env.styles.supporting(
                            env.textScale,
                            if (selected) colors.primary else colors.onSurfaceVariant,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun WallpaperThumb(
    bitmap: ImageBitmap,
    props: WallpaperProps,
    ratio: Float,
    isLight: Boolean,
    blurRadiusDp: Float,
    colors: com.haoze.diting.composeshared.ComposeColors,
    env: AppearanceScreenEnv,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        Canvas(
            Modifier
                .fillMaxSize()
                .then(if (blurRadiusDp > 0f) Modifier.blur(blurRadiusDp.dp) else Modifier),
        ) {
            val w = size.width
            val h = size.height
            val sw = bitmap.width.toFloat()
            val sh = bitmap.height.toFloat()
            val scale = min(sw / w, sh / h)
            val cropW = w * scale
            val cropH = h * scale
            val sx = (props.focusX.toFloat() * sw - cropW / 2f).coerceIn(0f, max(0f, sw - cropW))
            val sy = (props.focusY.toFloat() * sh - cropH / 2f).coerceIn(0f, max(0f, sh - cropH))
            val saturation = props.effect.saturation.toFloat()
            val filter = if (saturation != 1f) ColorFilter.colorMatrix(saturationMatrix(saturation)) else null
            drawImage(
                image = bitmap,
                srcOffset = IntOffset(sx.roundToInt(), sy.roundToInt()),
                srcSize = IntSize(cropW.roundToInt().coerceAtLeast(1), cropH.roundToInt().coerceAtLeast(1)),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)),
                colorFilter = filter,
                filterQuality = FilterQuality.Medium,
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val fade = props.fadeOf(isLight).toFloat()
            val title = autoTitleOf(props, isLight).toFloat()
            drawRect(
                brush = Brush.verticalGradient(
                    0f to colors.page.copy(alpha = title),
                    0.28f to colors.page.copy(alpha = title),
                    0.62f to colors.page.copy(alpha = fade),
                    1f to colors.page.copy(alpha = fade),
                    startY = 0f,
                    endY = h,
                ),
                size = size,
            )
            val sampleColor = colors.card.copy(alpha = autoOpacityOf(props, isLight).toFloat())
            val left = w * 0.09f
            val boxW = w * 0.82f
            val boxH = h * 0.72f
            val top = (h - boxH) * 0.75f
            val gap = 4.dp.toPx()
            val corner = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            val rowH = boxH - gap * 2f
            val topH = rowH * 3f / 10f - gap * 2f / 3f
            val bottomH = topH
            val midH = rowH - topH - bottomH - gap * 2f
            drawRoundRect(
                color = sampleColor,
                topLeft = Offset(left, top),
                size = Size(boxW, topH),
                cornerRadius = corner,
            )
            val midTop = top + topH + gap
            val midW = (boxW - gap) / 2f
            drawRoundRect(
                color = sampleColor,
                topLeft = Offset(left, midTop),
                size = Size(midW, midH),
                cornerRadius = corner,
            )
            drawRoundRect(
                color = sampleColor,
                topLeft = Offset(left + midW + gap, midTop),
                size = Size(midW, midH),
                cornerRadius = corner,
            )
            drawRoundRect(
                color = sampleColor,
                topLeft = Offset(left, midTop + midH + gap),
                size = Size(boxW, bottomH),
                cornerRadius = corner,
            )
        }
    }
}

internal fun saturationMatrix(value: Float): ColorMatrix {
    val red = 0.2126f
    val green = 0.7152f
    val blue = 0.0722f
    val rest = 1f - value
    return ColorMatrix(
        floatArrayOf(
            red * rest + value, green * rest, blue * rest, 0f, 0f,
            red * rest, green * rest + value, blue * rest, 0f, 0f,
            red * rest, green * rest, blue * rest + value, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
}

@Composable
internal fun WallpaperFocusEditor(
    env: AppearanceScreenEnv,
    bitmap: ImageBitmap,
    ratio: Float,
    focusX: Float,
    focusY: Float,
    onFocusChange: (Float, Float) -> Unit,
) {
    val colors = env.colors
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    var focus by remember { mutableStateOf(Offset(focusX, focusY)) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(focusX, focusY) {
        if (!dragging) focus = Offset(focusX, focusY)
    }
    val sourceW = bitmap.width.toFloat()
    val sourceH = bitmap.height.toFloat()
    ComposeCard(
        colors = colors,
        padding = PaddingValues(16.dp),
    ) {
        Box(
            Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .heightIn(max = 200.dp)
                    .widthIn(max = 320.dp)
                    .aspectRatio(sourceW / sourceH)
                    .clip(shape),
            ) {
                val frame = wallpaperSourceRect(sourceW, sourceH, ratio, focus)
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(sourceW, sourceH, ratio, bitmap) {
                            fun updateAt(position: Offset) {
                                val viewW = size.width.toFloat()
                                val viewH = size.height.toFloat()
                                val sx = sourceW / viewW
                                val sy = sourceH / viewH
                                val px = position.x * sx
                                val py = position.y * sy
                                val view = wallpaperSourceRect(sourceW, sourceH, ratio, focus)
                                val nextX = ((px - view.width / 2f) / sourceW).coerceIn(0f, 1f)
                                val nextY = ((py - view.height / 2f) / sourceH).coerceIn(0f, 1f)
                                focus = Offset(nextX, nextY)
                            }
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                dragging = true
                                val frame = wallpaperSourceRect(sourceW, sourceH, ratio, focus)
                                val viewW = size.width.toFloat()
                                val viewH = size.height.toFloat()
                                val px = down.position.x * sourceW / viewW
                                val py = down.position.y * sourceH / viewH
                                val vertical = (viewH - frame.height / (sourceH / viewH)) >
                                    (viewW - frame.width / (sourceW / viewW))
                                var total = Offset.Zero
                                var last = down.position
                                var moved = false
                                down.consume()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    val delta = change.position - last
                                    last = change.position
                                    total += delta
                                    moved = true
                                    if (vertical) {
                                        updateAt(Offset(change.position.x, change.position.y))
                                    } else {
                                        updateAt(Offset(change.position.x, change.position.y))
                                    }
                                    change.consume()
                                }
                                dragging = false
                                val normalized = focus
                                if (!moved) {
                                    focus = Offset(
                                        ((down.position.x * sourceW / viewW - frame.width / 2f) / sourceW).coerceIn(0f, 1f),
                                        ((down.position.y * sourceH / viewH - frame.height / 2f) / sourceH).coerceIn(0f, 1f),
                                    )
                                }
                                onFocusChange(focus.x, focus.y)
                            }
                        },
                ) {
                    val w = size.width
                    val h = size.height
                    drawImage(
                        image = bitmap,
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                        filterQuality = FilterQuality.Medium,
                    )
                    val viewW = sourceW
                    val viewH = sourceH
                    val frameSrc = wallpaperSourceRect(sourceW, sourceH, ratio, focus)
                    val rect = androidx.compose.ui.geometry.Rect(
                        left = frameSrc.left / viewW * w,
                        top = frameSrc.top / viewH * h,
                        right = frameSrc.right / viewW * w,
                        bottom = frameSrc.bottom / viewH * h,
                    )
                    val scrim = colors.scrim.copy(alpha = 0.5f)
                    drawRect(scrim, topLeft = Offset.Zero, size = Size(w, rect.top.coerceAtLeast(0f)))
                    drawRect(
                        scrim,
                        topLeft = Offset(0f, rect.bottom),
                        size = Size(w, (h - rect.bottom).coerceAtLeast(0f)),
                    )
                    drawRect(scrim, topLeft = Offset(0f, rect.top), size = Size(rect.left.coerceAtLeast(0f), rect.height))
                    drawRect(
                        scrim,
                        topLeft = Offset(rect.right, rect.top),
                        size = Size((w - rect.right).coerceAtLeast(0f), rect.height),
                    )
                    val border = if (colors.brightnessDark) colors.onSurface else colors.surfaceContainerLowest
                    val radius = 12.dp.toPx()
                    drawRoundRect(
                        color = border,
                        topLeft = Offset(rect.left + 1f, rect.top + 1f),
                        size = Size((rect.width - 2f).coerceAtLeast(0f), (rect.height - 2f).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(radius, radius),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }
        }
    }
}

internal fun wallpaperSourceRect(
    sourceW: Float,
    sourceH: Float,
    targetRatio: Float,
    focus: Offset,
): androidx.compose.ui.geometry.Rect {
    val targetW = targetRatio
    val targetH = 1f
    val scale = min(sourceW / targetW, sourceH / targetH)
    val viewW = targetW * scale
    val viewH = targetH * scale
    val left = (focus.x * sourceW - viewW / 2f).coerceIn(0f, max(0f, sourceW - viewW))
    val top = (focus.y * sourceH - viewH / 2f).coerceIn(0f, max(0f, sourceH - viewH))
    return androidx.compose.ui.geometry.Rect(left, top, left + viewW, top + viewH)
}

@Composable
internal fun rememberWallpaperBitmap(path: String?, maxSide: Int): ImageBitmap? {
    val state = produceState<ImageBitmap?>(null, path, maxSide) {
        value = if (path == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                    var sample = 1
                    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeFile(path, options)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    return state.value
}

