package com.haoze.diting.appearance

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalConfiguration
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

@Composable
private fun targetRatioOf(env: AppearanceScreenEnv): Float {
    val config = LocalConfiguration.current
    return config.screenWidthDp.toFloat() / config.screenHeightDp.coerceAtLeast(1).toFloat()
}

@Composable
internal fun BackgroundScreen(
    env: AppearanceScreenEnv,
    onPickImage: () -> Unit,
) {
    val colors = env.colors
    val data = env.data
    val props = data.wallpaper
    val strings = env.ui.strings
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val isLight = !colors.brightnessDark
    val hasImages = props.files.isNotEmpty()
    val dir = remember(context) { File(context.filesDir, "wallpaper") }
    val currentPath = props.file?.let { File(dir, it).absolutePath }
    val currentBitmap = rememberWallpaperBitmap(currentPath, 640)
    var showGallery by remember { mutableStateOf(false) }
    BackHandler(enabled = showGallery) { showGallery = false }
    val ratio = targetRatioOf(env)

    fun update(block: () -> Unit) {
        env.update(true, block)
    }

    Box(Modifier.fillMaxSize()) {
        AppearancePage(
            title = env.ui.text("backgroundTitle"),
            colors = colors,
            textScale = env.textScale,
            styles = env.styles,
            topInset = env.topInset,
            listTopPadding = env.listTopPadding,
            bottomSpace = env.bottomSpace,
            onBack = env.back,
            actions = {
                if (props.isAdjusted) {
                    TonalIconButton(
                        glyph = ComposeGlyphs.RESTORE,
                        iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        colors = colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        tooltip = env.ui.text("backgroundResetAuto"),
                        onClick = {
                            update { env.store.resetWallpaperLook() }
                        },
                    )
                }
            },
        ) {
            AppearanceSection(
                title = env.ui.text("backgroundSection"),
                colors = colors,
                textScale = env.textScale,
                styles = env.styles,
            ) {
                ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    if (index == 0) {
                        AppearanceToggleRow(
                            title = env.ui.text("backgroundEnable"),
                            value = props.enabled,
                            onChanged = if (hasImages) {
                                { next -> update { env.store.setWallpaperEnabled(next) } }
                            } else {
                                null
                            },
                            glyph = ComposeGlyphs.PHOTO,
                            colors = colors,
                            textScale = env.textScale,
                            styles = env.styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                        )
                    } else {
                        GalleryRow(
                            env = env,
                            props = props,
                            dir = dir,
                            ratio = ratio,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            onOpen = { showGallery = true },
                        )
                    }
                }
            }
            if (!hasImages) {
                Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
                    ComposeNullStatus(
                        label = env.ui.text("backgroundEmpty"),
                        description = env.ui.text("backgroundEmptyDescription"),
                        colors = colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        illustration = ComposeEmptyIllustration.DATA,
                        action = {
                            AddImageButton(
                                label = env.ui.text("backgroundAddImage"),
                                colors = colors,
                                env = env,
                                onClick = onPickImage,
                            )
                        },
                    )
                }
            } else {
                if (currentBitmap == null) {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ComposeCircleLoading(color = colors.primary, size = 28f)
                    }
                } else {
                    AppearanceSection(
                        title = env.ui.text("backgroundEffectSection"),
                        colors = colors,
                        textScale = env.textScale,
                        styles = env.styles,
                    ) {
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            WallpaperEffectPicker(
                                env = env,
                                bitmap = currentBitmap,
                                props = props,
                                ratio = ratio,
                                isLight = isLight,
                                onSelected = { effect ->
                                    update { env.store.setWallpaperEffect(effect) }
                                },
                            )
                        }
                    }
                    if (isCropped(currentBitmap.width, currentBitmap.height, ratio)) {
                        AppearanceSection(
                            title = env.ui.text("backgroundFocusSection"),
                            colors = colors,
                            textScale = env.textScale,
                            styles = env.styles,
                        ) {
                            Box(Modifier.padding(horizontal = 16.dp)) {
                                WallpaperFocusEditor(
                                    env = env,
                                    bitmap = currentBitmap,
                                    ratio = ratio,
                                    focusX = props.focusX.toFloat(),
                                    focusY = props.focusY.toFloat(),
                                    onFocusChange = { x, y ->
                                        update { env.store.setWallpaperFocus(x.toDouble(), y.toDouble()) }
                                    },
                                )
                            }
                        }
                    }
                }
                if (currentBitmap != null) {
                    val fadeValue = props.fadeOf(isLight).toFloat()
                    val autoTitle = autoTitleOf(props, isLight)
                    val titleValue = (props.title ?: autoTitle).toFloat()
                    val autoOpacity = autoOpacityOf(props, isLight)
                    val opacityValue = (props.opacity ?: autoOpacity).toFloat()
                    AppearanceSection(
                        title = env.ui.text("backgroundAdjustSection"),
                        colors = colors,
                        textScale = env.textScale,
                        styles = env.styles,
                    ) {
                        ComposeCardList(count = 3, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            when (index) {
                                0 -> AppearanceSliderRow(
                                    label = env.ui.text("backgroundFade"),
                                    value = fadeValue,
                                    min = 0f,
                                    max = 1f,
                                    divisions = 100,
                                    formatValue = { "${(it * 100).roundToInt()}%" },
                                    onChanged = { next ->
                                        update { env.store.setWallpaperFade(next.toDouble()) }
                                    },
                                    colors = colors,
                                    textScale = env.textScale,
                                    styles = env.styles,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    onPressedChange = onPressedChange,
                                    isCustom = props.fade != null,
                                    customHint = env.ui.text("backgroundAuto"),
                                    onReset = { update { env.store.setWallpaperFade(null) } },
                                    contentPaddingTop = 12f,
                                    contentPaddingBottom = 8f,
                                    contentPaddingEnd = 8f,
                                    sliderEndPadding = 8f,
                                )
                                1 -> AppearanceSliderRow(
                                    label = env.ui.text("backgroundTitleFade"),
                                    value = titleValue,
                                    min = 0f,
                                    max = 1f,
                                    divisions = 100,
                                    formatValue = { "${(it * 100).roundToInt()}%" },
                                    onChanged = { next ->
                                        update { env.store.setWallpaperTitle(next.toDouble()) }
                                    },
                                    colors = colors,
                                    textScale = env.textScale,
                                    styles = env.styles,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    onPressedChange = onPressedChange,
                                    isCustom = props.title != null,
                                    customHint = env.ui.text("backgroundAuto"),
                                    onReset = { update { env.store.setWallpaperTitle(null) } },
                                    contentPaddingTop = 12f,
                                    contentPaddingBottom = 8f,
                                    contentPaddingEnd = 8f,
                                    sliderEndPadding = 8f,
                                )
                                else -> AppearanceSliderRow(
                                    label = env.ui.text("backgroundBlurValue"),
                                    value = props.blurValue.toFloat(),
                                    min = 0f,
                                    max = MAX_WALLPAPER_BLUR.toFloat(),
                                    divisions = MAX_WALLPAPER_BLUR.roundToInt(),
                                    formatValue = { "${it.roundToInt()}" },
                                    onChanged = { next ->
                                        update { env.store.setWallpaperBlur(next.toDouble()) }
                                    },
                                    colors = colors,
                                    textScale = env.textScale,
                                    styles = env.styles,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    onPressedChange = onPressedChange,
                                    isCustom = props.blur != null,
                                    customHint = env.ui.text("backgroundAuto"),
                                    onReset = { update { env.store.setWallpaperBlur(null) } },
                                    contentPaddingTop = 12f,
                                    contentPaddingBottom = 8f,
                                    contentPaddingEnd = 8f,
                                    sliderEndPadding = 8f,
                                )
                            }
                        }
                    }
                    AppearanceSection(
                        title = env.ui.text("backgroundOpacitySection"),
                        colors = colors,
                        textScale = env.textScale,
                        styles = env.styles,
                    ) {
                        ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            AppearanceSliderRow(
                                label = env.ui.text("backgroundCardOpacity"),
                                value = opacityValue,
                                min = if (props.legible) MIN_WALLPAPER_OPACITY.toFloat() else 0f,
                                max = 1f,
                                divisions = 100,
                                formatValue = { "${(it * 100).roundToInt()}%" },
                                onChanged = { next ->
                                    update { env.store.setWallpaperOpacity(next.toDouble()) }
                                },
                                colors = colors,
                                textScale = env.textScale,
                                styles = env.styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                                isCustom = props.opacity != null,
                                customHint = env.ui.text("backgroundAuto"),
                                onReset = { update { env.store.setWallpaperOpacity(null) } },
                                    contentPaddingTop = 12f,
                                    contentPaddingBottom = 8f,
                                    contentPaddingEnd = 8f,
                                    sliderEndPadding = 8f,
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    AppearanceSection(
                        title = null,
                        colors = colors,
                        textScale = env.textScale,
                        styles = env.styles,
                    ) {
                        ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            if (index == 0) {
                                AppearanceToggleRow(
                                    title = env.ui.text("backgroundLegible"),
                                    value = props.legible,
                                    onChanged = { next -> update { env.store.setWallpaperLegible(next) } },
                                    glyph = ComposeGlyphs.EYE,
                                    colors = colors,
                                    textScale = env.textScale,
                                    styles = env.styles,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    onPressedChange = onPressedChange,
                                )
                            } else {
                                AppearanceToggleRow(
                                    title = env.ui.text("backgroundSeparate"),
                                    value = props.separate,
                                    onChanged = { next -> update { env.store.setWallpaperSeparate(next) } },
                                    glyph = ComposeGlyphs.PHOTO_COG,
                                    colors = colors,
                                    textScale = env.textScale,
                                    styles = env.styles,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    onPressedChange = onPressedChange,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (showGallery) {
            WallpaperGallerySheet(
                env = env,
                props = props,
                dir = dir,
                ratio = ratio,
                onDismiss = { showGallery = false },
                onPickImage = onPickImage,
                onSelect = { file -> update { env.store.selectWallpaper(file) } },
                onRemove = { files ->
                    update { env.store.removeWallpapers(files) }
                    if (props.files.containsAll(files) && props.files.size == files.size) {
                        showGallery = false
                    }
                },
            )
        }
    }
}

internal fun autoTitleOf(props: WallpaperProps, isLight: Boolean): Double {
    val fade = props.fadeOf(isLight)
    val base = when (props.effect) {
        WallpaperEffect.FADE -> 0.0
        WallpaperEffect.BLUR -> min(0.25, fade)
        else -> fade
    }
    val floor = if (props.legible) 0.18 else 0.0
    return max(base, floor).coerceIn(0.0, 1.0)
}

internal fun autoOpacityOf(props: WallpaperProps, isLight: Boolean): Double {
    val auto = props.effect.opacity(isLight)
    val floor = if (props.legible) MIN_WALLPAPER_OPACITY else 0.0
    return max(auto, floor).coerceIn(0.0, 1.0)
}

internal fun isCropped(width: Int, height: Int, targetRatio: Float): Boolean {
    if (width <= 0 || height <= 0) return false
    val targetW = targetRatio
    val targetH = 1f
    val scale = min(width / targetW, height / targetH)
    val viewW = targetW * scale
    val viewH = targetH * scale
    return viewW * viewH < width.toFloat() * height * 0.97f
}

@Composable
internal fun AddImageButton(
    label: String,
    colors: com.haoze.diting.composeshared.ComposeColors,
    env: AppearanceScreenEnv,
    onClick: () -> Unit,
) {
    val pill = remember { RoundedCornerShape(percent = 50) }
    Row(
        Modifier
            .height(40.dp)
            .clip(pill)
            .background(colors.secondaryContainer)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.onSecondaryContainer, bounded = true),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TablerIcon(
            glyph = ComposeGlyphs.PHOTO_PLUS,
            size = 18f,
            color = colors.onSecondaryContainer,
            styles = env.styles,
        )
        ComposeText(
            text = label,
            style = env.styles.button(env.textScale, colors.onSecondaryContainer),
            maxLines = 1,
        )
    }
}

@Composable
internal fun GalleryRow(
    env: AppearanceScreenEnv,
    props: WallpaperProps,
    dir: File,
    ratio: Float,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onOpen: () -> Unit,
) {
    val colors = env.colors
    val files = buildList {
        props.file?.let { add(it) }
        props.history.forEach { it.file?.let { add(it) } }
    }.distinct().take(3)
    ComposeListRow(
        title = env.ui.text("backgroundGallery"),
        subtitle = env.ui.template(
            "backgroundGallerySubtitle",
            mapOf("count" to props.files.size, "max" to MAX_WALLPAPER_IMAGES),
        ),
        colors = colors,
        textScale = env.textScale,
        styles = env.styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        leadingGlyph = ComposeGlyphs.WALLPAPER,
        leadingIconSize = ComposeTokens.LIST_ROW_ICON_SIZE,
        onPressedChange = onPressedChange,
        onClick = onOpen,
        contentPaddingEnd = ComposeTokens.LIST_CONTENT_PADDING_H.toFloat(),
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (files.isNotEmpty()) {
                    WallpaperStack(env, dir, files, ratio)
                }
                TablerIcon(
                    glyph = ComposeGlyphs.CHEVRON_RIGHT,
                    size = ComposeTokens.LIST_CHEVRON_SIZE,
                    color = colors.onSurfaceVariant,
                    styles = env.styles,
                )
            }
        },
    )
}

@Composable
internal fun WallpaperStack(
    env: AppearanceScreenEnv,
    dir: File,
    files: List<String>,
    ratio: Float,
) {
    val colors = env.colors
    val density = LocalDensity.current.density
    val thumbW = 40f * ratio
    val shape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    Box(
        Modifier
            .width((thumbW + (files.size - 1) * 12f).dp)
            .height(40.dp),
    ) {
        for (index in files.indices.reversed()) {
            val file = files[index]
            val path = remember(dir, file) { File(dir, file).absolutePath }
            val bitmap = rememberWallpaperBitmap(path, 96)
            Box(
                Modifier
                    .offset(x = (index * 12).dp)
                    .width(thumbW.dp)
                    .height(40.dp)
                    .clip(shape)
                    .background(colors.page)
                    .border(1.5.dp, colors.surfaceContainerLowest, shape),
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
    }
}

