package com.haoze.diting.composeshared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** 卡片内控件使用的「上一级表面色」（对应 Flutter 的 `context.raisedSurfaceLevel`）。 */
internal val LocalComposeRaisedColor = staticCompositionLocalOf<Color?> { null }

/** `CommonCard` 的 Compose 复刻：卡片色 + 24dp 超椭圆圆角，可选点击。 */
@Composable
internal fun ComposeCard(
    colors: ComposeColors,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(0.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        modifier
            .clip(shape)
            .background(colors.card)
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = colors.onSurface, bounded = true),
                        onClick = onClick,
                    )
                },
            )
            .padding(padding),
    ) {
        CompositionLocalProvider(LocalComposeRaisedColor provides colors.block) {
            content()
        }
    }
}

/** `IconBadge` 的 Compose 复刻。 */
@Composable
internal fun ComposeIconBadge(
    glyph: Int,
    color: Color,
    foregroundColor: Color,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    size: Float = 44f,
    glyphSize: Float = 22f,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        modifier
            .size(size.dp)
            .clip(shape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        TablerIcon(
            glyph = glyph,
            size = glyphSize,
            color = foregroundColor,
            styles = styles,
        )
    }
}

/** `MetaChip` 的 Compose 复刻：卡片内分组色（block）+ 4/2 内边距 + badge 排版。 */
@Composable
internal fun ComposeMetaChip(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        modifier
            .clip(shape)
            .background(colors.block)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        ComposeText(
            text = label,
            style = styles.badge(textScale, colors.onSurfaceVariant),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** `TonalChip` 的 Compose 复刻：badge 排版 + 6/1 内边距 + 大写高度居中。 */
@Composable
internal fun ComposeTonalChip(
    label: String,
    color: Color,
    foregroundColor: Color,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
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
            .clip(shape)
            .background(color)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        ComposeText(
            text = label,
            modifier = Modifier.offset(y = labelOffset.dp),
            style = styles.badge(textScale, foregroundColor),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** `InlineNotice` 的 Compose 复刻：warningContainer + 10dp 内边距 + 图标。 */
@Composable
internal fun ComposeInlineNotice(
    message: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    glyph: Int = ComposeGlyphs.ALERT_TRIANGLE,
    glyphSize: Float = 16f,
    backgroundColor: Color = colors.warningContainer,
    foregroundColor: Color = colors.onWarningContainer,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(backgroundColor)
            .padding(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TablerIcon(
                glyph = glyph,
                size = glyphSize,
                color = foregroundColor,
                styles = styles,
            )
            ComposeText(
                text = message,
                modifier = Modifier.weight(1f),
                style = styles.supporting(textScale, foregroundColor),
            )
        }
    }
}

/** `TonalButton`（bar 尺寸）的 Compose 复刻：44dp 高、可选 24dp 图标。 */
@Composable
internal fun ComposeTonalButtonBar(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    glyph: Int? = null,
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
            .background(LocalComposeRaisedColor.current ?: colors.card)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = colors.onSurface, bounded = true),
                enabled = enabled,
                onClick = { onClick?.invoke() },
            )
            .height(ComposeTokens.TONAL_BUTTON_BAR.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (glyph != null) {
                TablerIcon(
                    glyph = glyph,
                    size = 18f,
                    color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f),
                    styles = styles,
                )
            }
            ComposeText(
                text = label,
                modifier = Modifier.offset(y = 1.dp),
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

/** `ProgressLine` 的 Compose 复刻：超椭圆裁切轨道与填充条。 */
@Composable
internal fun ComposeProgressLine(
    progress: Float,
    colors: ComposeColors,
    modifier: Modifier = Modifier,
    minHeight: Float = 8f,
    fillColor: Color = colors.primary,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val value = progress.coerceIn(0f, 1f)
    androidx.compose.foundation.Canvas(
        modifier
            .fillMaxWidth()
            .height(minHeight.dp)
            .clip(shape)
            .background(colors.card),
    ) {
        if (value > 0f) {
            drawRect(
                color = fillColor,
                size = androidx.compose.ui.geometry.Size(size.width * value, size.height),
            )
        }
    }
}

/** 用 `{name}` 占位符填充本地化模板。 */
internal fun String.fillTemplate(values: Map<String, String>): String {
    var result = this
    for ((key, value) in values) {
        result = result.replace("{$key}", value)
    }
    return result
}
