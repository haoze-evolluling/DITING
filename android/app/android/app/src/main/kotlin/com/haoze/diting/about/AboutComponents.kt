package com.haoze.diting.about

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon

private const val RAINBOW_AVATAR_PADDING = 4f
private const val RAINBOW_RING_WIDTH = 2.5f
private const val RAINBOW_RING_GAP = RAINBOW_AVATAR_PADDING - RAINBOW_RING_WIDTH

@Composable
internal fun rememberAssetBitmap(assetPath: String): ImageBitmap? {
    val context = LocalContext.current
    return remember(assetPath) {
        runCatching {
            context.assets.open(assetPath).use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()
            }
        }.getOrNull()
    }
}

@Composable
internal fun AboutStatusPill(
    label: String,
    color: Color,
    foregroundColor: Color,
    textScale: Float,
    styles: ComposeTextStyles,
    paddingH: Float,
    paddingV: Float,
    style: TextStyle,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        Modifier
            .clip(shape)
            .background(color)
            .padding(horizontal = paddingH.dp, vertical = paddingV.dp),
        contentAlignment = Alignment.Center,
    ) {
        ComposeText(
            text = label,
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            lineHeight = style.lineHeight.value,
        )
    }
}

@Composable
internal fun AboutAvatar(
    member: AboutRecognitionMember,
    repository: AboutRecognitionRepository,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    size: Float = 48f,
) {
    val frame = member.frame
    if (frame == null) {
        AboutAvatarCircle(
            fileName = member.avatarFileName,
            repository = repository,
            colors = colors,
            textScale = textScale,
            styles = styles,
            diameter = size,
        )
        return
    }
    Box(modifier.size(size.dp), contentAlignment = Alignment.Center) {
        RainbowAvatarRing(Modifier.matchParentSize())
        AboutAvatarCircle(
            fileName = member.avatarFileName,
            repository = repository,
            colors = colors,
            textScale = textScale,
            styles = styles,
            diameter = size - RAINBOW_AVATAR_PADDING * 2,
        )
    }
}

@Composable
private fun AboutAvatarCircle(
    fileName: String?,
    repository: AboutRecognitionRepository,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    diameter: Float,
) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, fileName, repository) {
        value = if (fileName == null) null else repository.loadAvatar(fileName)
    }
    Box(
        Modifier
            .size(diameter.dp)
            .clip(CircleShape)
            .background(colors.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            TablerIcon(
                glyph = ComposeGlyphs.USER,
                size = diameter * 0.55f,
                color = colors.onSurfaceVariant.copy(alpha = 0.55f),
                styles = styles,
            )
        }
    }
}

@Composable
private fun RainbowAvatarRing(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "rainbow-avatar")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "rainbow-avatar-rotation",
    )
    val density = LocalDensity.current.density
    Canvas(modifier) {
        val centreX = size.width / 2f
        val centreY = size.height / 2f
        // 以组件尺寸换算，避免不同头像尺寸时环半径失真。
        val scaledRadius = (size.minDimension / 2f) -
            (RAINBOW_AVATAR_PADDING - RAINBOW_RING_GAP - RAINBOW_RING_WIDTH / 2f) * density
        val colours = intArrayOf(
            0xFFFF4D6D.toInt(),
            0xFFFF8A3D.toInt(),
            0xFFFFD23F.toInt(),
            0xFF5BD98A.toInt(),
            0xFF3EC7F0.toInt(),
            0xFF6C7BFF.toInt(),
            0xFFDA5BE8.toInt(),
            0xFFFF4D6D.toInt(),
        )
        val shader = android.graphics.SweepGradient(centreX, centreY, colours, null)
        shader.setLocalMatrix(
            android.graphics.Matrix().apply { setRotate(rotation, centreX, centreY) },
        )
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val glowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = RAINBOW_RING_WIDTH * density
                this.shader = shader
                maskFilter = BlurMaskFilter(3f * density, BlurMaskFilter.Blur.NORMAL)
            }
            val ringPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = RAINBOW_RING_WIDTH * density
                this.shader = shader
            }
            native.drawCircle(centreX, centreY, scaledRadius, glowPaint)
            native.drawCircle(centreX, centreY, scaledRadius, ringPaint)
        }
    }
}

@Composable
internal fun AboutNullStatus(
    label: String,
    description: String,
    actionLabel: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    minHeight: Float = 280f,
) {
    val density = LocalDensity.current.density
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = minHeight.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(horizontal = 32.dp, vertical = 24.dp)
                .widthIn(max = 320.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val shape = remember(density) {
                val radius = ComposeTokens.CORNER_STANDARD * density
                RoundedSuperellipseShape(radius, radius, radius, radius)
            }
            Box(
                Modifier
                    .size(120.dp)
                    .clip(shape)
                    .background(if (isError) colors.errorContainer else colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                TablerIcon(
                    glyph = if (isError) ComposeGlyphs.ALERT_CIRCLE else ComposeGlyphs.CLOUD_DOWNLOAD,
                    size = 52f,
                    color = if (isError) colors.onErrorContainer else colors.onPrimaryContainer,
                    styles = styles,
                )
            }
            Spacer(Modifier.height(16.dp))
            ComposeText(
                text = label,
                style = styles.cardTitle(textScale, colors.onSurface)
                    .copy(textAlign = TextAlign.Center),
                maxLines = 3,
            )
            Spacer(Modifier.height(8.dp))
            ComposeText(
                text = description,
                style = styles.body(textScale, colors.onSurfaceVariant)
                    .copy(textAlign = TextAlign.Center),
            )
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier
                    .height(40.dp)
                    .clip(RoundedSuperellipseShape(24 * density, 24 * density, 24 * density, 24 * density))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onAction,
                    )
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                ComposeText(
                    text = actionLabel,
                    style = styles.button(textScale, colors.primary),
                    maxLines = 1,
                )
            }
        }
    }
}

/** `ListItem` 的链接行（前置图标、标题、副标题、右侧外链图标）。 */
@Composable
internal fun AboutLinkRow(
    title: String,
    subtitle: String,
    glyph: Int,
    onClick: () -> Unit,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
) {
    com.haoze.diting.composeshared.ComposeListRow(
        title = title,
        subtitle = subtitle,
        colors = colors,
        textScale = textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        leadingGlyph = glyph,
        onClick = onClick,
        onPressedChange = onPressedChange,
        trailing = {
            TablerIcon(
                glyph = ComposeGlyphs.EXTERNAL_LINK,
                size = ComposeTokens.LIST_ROW_ICON_SIZE,
                color = colors.onSurfaceVariant,
                styles = styles,
            )
        },
    )
}
