package com.haoze.diting.composeshared

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * `NullStatus` + `EmptyStateBox` 的 Compose 复刻：空状态/错误状态插图、标题与描述。
 *
 * 与 Flutter 一致：整体 `Alignment(0, -0.2)`、内边距 32/24、最大宽度 320、最小高度 240，
 * 插图默认 160（窗口高度小于 560dp 时用 120）。
 */
@Composable
internal fun ComposeNullStatus(
    label: String?,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    description: String? = null,
    illustration: ComposeEmptyIllustration = ComposeEmptyIllustration.DATA,
    minHeight: Float = ComposeTokens.EMPTY_STATE_MIN_HEIGHT,
    action: (@Composable () -> Unit)? = null,
) {
    val compact = LocalConfiguration.current.screenHeightDp < 560
    val side = if (compact) 120f else 160f
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = minHeight.dp),
        contentAlignment = BiasAlignment(0f, -0.2f),
    ) {
        Column(
            Modifier
                .padding(horizontal = 32.dp, vertical = 24.dp)
                .widthIn(max = 320.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ComposeNullIllustration(
                illustration = illustration,
                colors = colors,
                styles = styles,
                side = side,
            )
            if (label != null) {
                Spacer(Modifier.height((if (compact) 12 else 16).dp))
                ComposeText(
                    text = label,
                    style = styles.cardTitle(textScale, colors.onSurface)
                        .copy(textAlign = TextAlign.Center),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (description != null) {
                Spacer(Modifier.height(8.dp))
                ComposeText(
                    text = description,
                    style = styles.body(textScale, colors.onSurfaceVariant)
                        .copy(textAlign = TextAlign.Center),
                )
            }
            if (action != null) {
                Spacer(Modifier.height(24.dp))
                action()
            }
        }
    }
}

/** 空状态插图主体（`EmptyIllustration`）：`cookie12Sided` + `server` 等，静止姿态与 Flutter 一致。 */
@Composable
private fun ComposeNullIllustration(
    illustration: ComposeEmptyIllustration,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    side: Float,
) {
    val density = LocalDensity.current.density
    val shapePath = remember(illustration) { composeMaterialShapePath(illustration) }
    val blobPath = remember { composeCookie4ShapePath() }
    val error = illustration == ComposeEmptyIllustration.ERROR
    val shapeColor = if (error) colors.errorContainer else colors.primaryContainer
    val inkColor = if (error) colors.onErrorContainer else colors.onPrimaryContainer
    val highlightColor = if (error) colors.error else colors.primary
    val accentColor = if (error) colors.error else colors.tertiary
    val accentContainer = if (error) colors.errorContainer else colors.tertiaryContainer
    val glyph = when (illustration) {
        ComposeEmptyIllustration.SEARCH -> ComposeGlyphs.SEARCH
        ComposeEmptyIllustration.APPS -> ComposeGlyphs.LIST
        ComposeEmptyIllustration.DATA -> ComposeGlyphs.SERVER
        ComposeEmptyIllustration.ERROR -> ComposeGlyphs.ALERT_CIRCLE
        ComposeEmptyIllustration.LOGS -> ComposeGlyphs.LOGS
        ComposeEmptyIllustration.DNS -> ComposeGlyphs.SERVER_2
        ComposeEmptyIllustration.RULES -> ComposeGlyphs.LIST_DETAILS
    }
    Box(Modifier.size(side.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(side.dp)) {
            val s = size.minDimension
            val c = Offset(size.width / 2f, size.height / 2f)
            fun drawShape(path: Path, extent: Float, color: Color, center: Offset) {
                translate(center.x - extent / 2f, center.y - extent / 2f) {
                    scale(extent, extent, pivot = Offset.Zero) {
                        drawPath(path, color)
                    }
                }
            }
            // 光晕：与主体同形，范围 0.84 / 主体 0.72。
            drawShape(shapePath, s * 0.84f, highlightColor.copy(alpha = 0.14f), c)
            drawShape(shapePath, s * 0.72f, shapeColor, c)
            // 点缀：blob（cookie4Sided，旋转 15°）、dot 与 ring。
            val blobCenter = Offset(c.x - 0.32f * s, c.y + 0.30f * s)
            val blobSize = s * 0.14f
            rotate(15f, pivot = blobCenter) {
                drawShape(blobPath, blobSize, accentContainer, blobCenter)
            }
            drawCircle(
                color = accentColor,
                radius = s * 0.025f,
                center = Offset(c.x - 0.40f * s, c.y - 0.18f * s),
            )
            val ringCenter = Offset(c.x + 0.42f * s, c.y + 0.15f * s)
            val ringDiameter = s * 0.075f
            drawCircle(
                color = highlightColor,
                radius = (ringDiameter - ringDiameter * 0.28f) / 2f,
                center = ringCenter,
                style = Stroke(width = ringDiameter * 0.28f),
            )
        }
        Box(Modifier.offset(y = (-2.5f).dp)) {
            TablerIcon(
                glyph = glyph,
                size = side * 0.4f,
                color = inkColor,
                styles = styles,
            )
        }
    }
}
