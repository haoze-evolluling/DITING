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
internal fun WallpaperGallerySheet(
    env: AppearanceScreenEnv,
    props: WallpaperProps,
    dir: File,
    ratio: Float,
    onDismiss: () -> Unit,
    onPickImage: () -> Unit,
    onSelect: (String) -> Unit,
    onRemove: (Set<String>) -> Unit,
) {
    val colors = env.colors
    val strings = env.ui.strings
    val files = buildList {
        props.file?.let { add(it) }
        props.history.forEach { it.file?.let { add(it) } }
    }.distinct()
    var selected: Set<String>? by remember { mutableStateOf(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val title = if (selected == null) {
        env.ui.text("backgroundGallery")
    } else {
        env.ui.template("backgroundGallerySelected", mapOf("count" to selected!!.size))
    }
    ComposeSheet(
        onDismiss = onDismiss,
        colors = colors,
        textScale = env.textScale,
        styles = env.styles,
        title = title,
        topInset = env.topInset,
        actions = {
            if (selected == null) {
                if (files.isNotEmpty()) {
                    ComposePlainIconButton(
                        glyph = ComposeGlyphs.SELECT_ALL,
                        colors = colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        tooltip = env.ui.text("backgroundGalleryEdit"),
                        onClick = { selected = emptySet() },
                        buttonSize = 40f,
                    )
                }
                ComposePlainIconButton(
                    glyph = ComposeGlyphs.PHOTO_PLUS,
                    colors = colors,
                    textScale = env.textScale,
                    styles = env.styles,
                    tooltip = env.ui.text("backgroundAddImage"),
                    onClick = {
                        if (props.files.size >= MAX_WALLPAPER_IMAGES) {
                            env.snack(env.ui.template("backgroundGalleryLimit", mapOf("count" to MAX_WALLPAPER_IMAGES)), com.haoze.diting.composeshared.ComposeBannerLevel.INFO, 2200L)
                        } else {
                            onPickImage()
                        }
                    },
                    buttonSize = 40f,
                )
            } else {
                ComposePlainIconButton(
                    glyph = ComposeGlyphs.SELECT_ALL,
                    colors = colors,
                    textScale = env.textScale,
                    styles = env.styles,
                    tooltip = env.ui.text("commonSelectAll"),
                    onClick = {
                        val current = selected ?: emptySet()
                        selected = if (current.size == files.size) emptySet() else files.toSet()
                    },
                    buttonSize = 40f,
                )
                ComposePlainIconButton(
                    glyph = ComposeGlyphs.X,
                    colors = colors,
                    textScale = env.textScale,
                    styles = env.styles,
                    tooltip = env.ui.text("commonCancel"),
                    onClick = { selected = null },
                    buttonSize = 40f,
                )
            }
        },
        content = {
            Column(Modifier.fillMaxSize()) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val columns = max(1, ceil((maxWidth.value - 32f) / 120f).toInt())
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 0.dp,
                            end = 16.dp,
                            bottom = 16.dp + env.bottomSpace.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (selected == null) {
                            item(key = "__add__") {
                                AddTile(env = env, onClick = {
                                    if (props.files.size >= MAX_WALLPAPER_IMAGES) {
                                        env.snack(
                                            env.ui.template(
                                                "backgroundGalleryLimit",
                                                mapOf("count" to MAX_WALLPAPER_IMAGES),
                                            ),
                                            com.haoze.diting.composeshared.ComposeBannerLevel.INFO,
                                            2200L,
                                        )
                                    } else {
                                        onPickImage()
                                    }
                                })
                            }
                        }
                        items(files, key = { it }) { file ->
                            val checked = selected?.contains(file)
                            val path = remember(file) { File(dir, file).absolutePath }
                            val bitmap = rememberWallpaperBitmap(path, 320)
                            GalleryTile(
                                env = env,
                                bitmap = bitmap,
                                isCurrent = file == props.file,
                                checked = checked,
                                onTap = {
                                    val currentSelection = selected
                                    if (currentSelection != null) {
                                        selected = if (currentSelection.contains(file)) {
                                            currentSelection - file
                                        } else {
                                            currentSelection + file
                                        }
                                    } else if (file != props.file) {
                                        onSelect(file)
                                    }
                                },
                                onLongPress = if (selected == null) {
                                    { selected = setOf(file) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
                if (selected != null) {
                    val currentSelection = selected ?: emptySet()
                    Box(
                        Modifier.padding(
                            start = 16.dp,
                            top = 8.dp,
                            end = 16.dp,
                            bottom = 16.dp + env.bottomSpace.dp,
                        ),
                    ) {
                        DeleteButton(
                            label = env.ui.text("backgroundGalleryDelete"),
                            env = env,
                            enabled = currentSelection.isNotEmpty(),
                            onClick = { confirmDelete = true },
                        )
                    }
                }
            }
        },
    )
    if (confirmDelete) {
        val currentSelection = selected ?: emptySet()
        ConfirmDeleteDialog(
            title = env.ui.text("backgroundDeleteTitle"),
            message = env.ui.text("backgroundDeleteConfirm"),
            confirmLabel = env.ui.text("backgroundGalleryDelete"),
            env = env,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                val deletingAll = currentSelection.size == files.size
                onRemove(currentSelection)
                if (deletingAll) onDismiss()
            },
        )
    }
}

@Composable
internal fun AddTile(
    env: AppearanceScreenEnv,
    onClick: () -> Unit,
) {
    val colors = env.colors
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(9f / 16f)
            .clip(shape)
            .background(colors.primary.copy(alpha = 0.06f))
            .border(1.dp, colors.primary.copy(alpha = 0.3f), shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.primary, bounded = true),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        TablerIcon(
            glyph = ComposeGlyphs.PHOTO_PLUS,
            size = 24f,
            color = colors.primary,
            styles = env.styles,
        )
    }
}

@Composable
internal fun GalleryTile(
    env: AppearanceScreenEnv,
    bitmap: ImageBitmap?,
    isCurrent: Boolean,
    checked: Boolean?,
    onTap: () -> Unit,
    onLongPress: (() -> Unit)?,
) {
    val colors = env.colors
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    val marked = checked ?: isCurrent
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(9f / 16f)
            .clip(shape)
            .background(colors.page)
            .border(
                width = if (marked) 2.dp else 1.dp,
                color = if (marked) colors.primary else colors.outlineVariant,
                shape = shape,
            )
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.onSurface, bounded = true),
                onClick = onTap,
                onLongClick = onLongPress,
            ),
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(colors.block),
                contentAlignment = Alignment.Center,
            ) {
                TablerIcon(
                    glyph = ComposeGlyphs.PHOTO_OFF,
                    size = 24f,
                    color = colors.onSurfaceVariant,
                    styles = env.styles,
                )
            }
        }
        if (isCurrent) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(colors.surfaceContainerLowest.copy(alpha = 0.9f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                ComposeText(
                    text = env.ui.text("backgroundImageInUse"),
                    style = env.styles.supporting(env.textScale, colors.primary),
                    maxLines = 1,
                )
            }
        }
        if (checked != null) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 8.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (checked) colors.primary else colors.scrim.copy(alpha = 0.2f))
                    .border(
                        width = 1.5.dp,
                        color = if (checked) colors.primary else Color.White,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) {
                    TablerIcon(
                        glyph = ComposeGlyphs.CHECK,
                        size = 14f,
                        color = colors.onPrimary,
                        styles = env.styles,
                    )
                }
            }
        }
    }
}

@Composable
internal fun DeleteButton(
    label: String,
    env: AppearanceScreenEnv,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = env.colors
    val pill = remember { RoundedCornerShape(percent = 50) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(pill)
            .background(colors.error.copy(alpha = 0.12f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = if (enabled) ripple(color = colors.error, bounded = true) else null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val content = if (enabled) colors.error else colors.onSurface.copy(alpha = 0.38f)
        TablerIcon(
            glyph = ComposeGlyphs.TRASH,
            size = 18f,
            color = content,
            styles = env.styles,
        )
        Spacer(Modifier.width(8.dp))
        ComposeText(
            text = label,
            style = env.styles.button(env.textScale, content),
            maxLines = 1,
        )
    }
}

@Composable
internal fun ConfirmDeleteDialog(
    title: String,
    message: String,
    confirmLabel: String,
    env: AppearanceScreenEnv,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = env.colors
    com.haoze.diting.composeshared.ComposeDialogShell(
        title = title,
        hasFields = false,
        colors = colors,
        textScale = env.textScale,
        styles = env.styles,
        onDismiss = onDismiss,
        actions = listOf(
            com.haoze.diting.composeshared.ComposeDialogAction(
                label = env.ui.text("commonCancel"),
                kind = com.haoze.diting.composeshared.ComposeDialogActionKind.NEUTRAL,
                onClick = onDismiss,
            ),
            com.haoze.diting.composeshared.ComposeDialogAction(
                label = confirmLabel,
                kind = com.haoze.diting.composeshared.ComposeDialogActionKind.DESTRUCTIVE,
                onClick = onConfirm,
            ),
        ),
    ) {
        ComposeText(
            text = message,
            style = env.styles.body(env.textScale, colors.onSurfaceVariant),
        )
    }
}
