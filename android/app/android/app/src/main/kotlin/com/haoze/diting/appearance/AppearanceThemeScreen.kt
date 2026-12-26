package com.haoze.diting.appearance

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

private enum class MiniPage { DASHBOARD, RULES, LOGS, TOOLS }

@Composable
internal fun ThemeScreen(
    ui: AppearanceUiState,
    data: AppearanceData,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topInset: Float,
    listTopPadding: Float,
    bottomSpace: Float,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
    onBottomBarStyle: (BottomBarStyle) -> Unit,
) {
    val strings = ui.strings
    AppearancePage(
        title = ui.text("appearanceTitle"),
        colors = colors,
        textScale = textScale,
        styles = styles,
        topInset = topInset,
        listTopPadding = listTopPadding,
        bottomSpace = bottomSpace,
        onBack = onBack,
    ) {
        Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
            ComposeCard(
                colors = colors,
                padding = PaddingValues(vertical = 20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ThemeMiniPreview(
                        colors = colors,
                        floatingBar = data.bottomBarStyle == BottomBarStyle.FLOATING,
                        liquidGlass = data.liquidGlass.enabled,
                        transition = data.tabTransition,
                    )
                }
            }
        }

        AppearanceSection(
            title = ui.text("appearanceThemeSection"),
            colors = colors,
            textScale = textScale,
            styles = styles,
        ) {
            ComposeCardList(count = 3, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                when (index) {
                    0 -> AppearanceNavRow(
                        title = ui.text("dayNightTitle"),
                        subtitle = when (data.themeMode) {
                            AppThemeMode.SYSTEM -> ui.text("commonFollowSystem")
                            AppThemeMode.LIGHT -> ui.text("themeModeLight")
                            AppThemeMode.DARK -> ui.text("themeModeDark")
                        },
                        glyph = ComposeGlyphs.SUN,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        onClick = { onNavigate("dayNight") },
                    )
                    1 -> AppearanceNavRow(
                        title = ui.text("appearancePaletteTitle"),
                        subtitle = data.themeColorLabel(strings),
                        glyph = ComposeGlyphs.PALETTE,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        onClick = { onNavigate("color") },
                    )
                    else -> AppearanceNavRow(
                        title = ui.text("launcherIconTitle"),
                        subtitle = if (data.launcherIconStyle == "adguard") {
                            ui.text("launcherIconAdguard")
                        } else {
                            ui.text("launcherIconDefault")
                        },
                        glyph = ComposeGlyphs.PHOTO,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        onClick = { onNavigate("launcherIcon") },
                    )
                }
            }
        }

        AppearanceSection(
            title = ui.text("appearanceLayoutSection"),
            colors = colors,
            textScale = textScale,
            styles = styles,
        ) {
            ComposeCardList(count = 4, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                when (index) {
                    0 -> AppearanceNavRow(
                        title = ui.text("appearanceFontSection"),
                        subtitle = data.fontLabel(strings),
                        glyph = ComposeGlyphs.TYPOGRAPHY,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        onClick = { onNavigate("fontFamily") },
                    )
                    1 -> AppearanceNavRow(
                        title = ui.text("homeOpacityTitle"),
                        glyph = ComposeGlyphs.BLUR,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        onClick = { onNavigate("homeOpacity") },
                    )
                    2 -> AppearanceNavRow(
                        title = ui.text("bottomBarCustomTitle"),
                        subtitle = ui.template(
                            "appearanceBottomBarSelected",
                            mapOf("count" to data.bottomBarIds.size),
                        ),
                        glyph = ComposeGlyphs.LAYOUT_DASHBOARD,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        onClick = { onNavigate("bottomBar") },
                    )
                    else -> AppearanceChoiceRow(
                        title = ui.text("appearanceBottomBarStyle"),
                        subtitle = if (data.bottomBarStyle == BottomBarStyle.FLOATING) {
                            ui.text("appearanceBottomBarStyleFloating")
                        } else {
                            ui.text("appearanceBottomBarStyleDocked")
                        },
                        glyph = ComposeGlyphs.ADJUSTMENTS,
                        options = BottomBarStyle.entries,
                        value = data.bottomBarStyle,
                        optionLabel = { style ->
                            if (style == BottomBarStyle.FLOATING) {
                                ui.text("bottomBarStyleFloating")
                            } else {
                                ui.text("bottomBarStyleDocked")
                            }
                        },
                        onSelected = onBottomBarStyle,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                    )
                }
            }
        }

        AppearanceSection(
            title = ui.text("appearanceBackgroundSection"),
            colors = colors,
            textScale = textScale,
            styles = styles,
        ) {
            ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                if (index == 0) {
                    AppearanceNavRow(
                        title = ui.text("backgroundTitle"),
                        subtitle = if (data.wallpaper.enabled) ui.text("commonEnabled") else ui.text("commonDisabled"),
                        glyph = ComposeGlyphs.PHOTO,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        onClick = { onNavigate("background") },
                    )
                } else {
                    AppearanceNavRow(
                        title = ui.text("appearanceFeedbackMotionTitle"),
                        glyph = ComposeGlyphs.WIND,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        onClick = { onNavigate("feedbackMotion") },
                    )
                }
            }
        }

        AppearanceSection(
            title = ui.text("appearanceHomeNotificationSection"),
            colors = colors,
            textScale = textScale,
            styles = styles,
        ) {
            ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                if (index == 0) {
                    AppearanceNavRow(
                        title = ui.text("homeSentenceTitle"),
                        glyph = ComposeGlyphs.ALIGN_LEFT,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        onClick = { onNavigate("homeSentence") },
                    )
                } else {
                    AppearanceNavRow(
                        title = ui.text("appearanceNotification"),
                        glyph = ComposeGlyphs.BELL,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        onClick = { onNavigate("notification") },
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeMiniPreview(
    colors: ComposeColors,
    floatingBar: Boolean,
    liquidGlass: Boolean,
    transition: TabTransition,
) {
    var selected by remember { mutableIntStateOf(0) }
    var previous by remember { mutableStateOf<Int?>(null) }
    val progress = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val shape = remember {
        val r = ComposeTokens.CORNER_STANDARD * 2f
        RoundedSuperellipseShape(r, r, r, r)
    }
    fun select(index: Int) {
        if (index == selected) return
        previous = selected
        selected = index
        scope.launch {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(420))
            if (previous != null) previous = null
        }
    }
    Box(
        Modifier
            .width(180.dp)
            .aspectRatio(9f / 17f)
            .clip(shape),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawMiniScreen(
                colors = colors,
                floatingBar = floatingBar,
                liquidGlass = liquidGlass,
                selected = selected,
                previous = previous,
                progress = progress.value,
                transition = transition,
            )
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val unitDp = maxWidth.value / 20f
            val marginDp = unitDp * 1.5f
            val barHeightDp = if (floatingBar) unitDp * 3.2f else unitDp * 3.6f
            val barLeftDp = if (floatingBar) marginDp else 0f
            val barWidthDp = if (floatingBar) maxWidth.value - marginDp * 2f else maxWidth.value
            val barTopDp = if (floatingBar) maxHeight.value - marginDp - barHeightDp else maxHeight.value - barHeightDp
            val gapDp = barWidthDp / 4f
            for (i in 0 until 4) {
                Box(
                    Modifier
                        .offset(x = (barLeftDp + gapDp * i).dp, y = barTopDp.dp)
                        .width(gapDp.dp)
                        .height(barHeightDp.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { select(i) },
                        ),
                )
            }
        }
    }
}

private fun DrawScope.drawMiniScreen(
    colors: ComposeColors,
    floatingBar: Boolean,
    liquidGlass: Boolean,
    selected: Int,
    previous: Int?,
    progress: Float,
    transition: TabTransition,
) {
    val width = size.width
    val height = size.height
    val unit = width / 20f
    val margin = unit * 1.5f
    val barHeight = if (floatingBar) unit * 3.2f else unit * 3.6f
    val pageBottom = if (floatingBar) 0f else barHeight
    val bar = if (floatingBar) {
        Rect(margin, height - margin - barHeight, width - margin, height - margin)
    } else {
        Rect(0f, height - barHeight, width, height)
    }
    drawRect(colors.page, Offset.Zero, Size(width, height))
    clipRect(0f, 0f, width, height) {
        if (previous == null || progress >= 1f) {
            drawMiniPage(selected, unit, width, height, pageBottom, 0f, 1f, 1f, colors)
        } else {
            when (transition) {
                TabTransition.NONE -> drawMiniPage(
                    if (progress >= 0.5f) selected else previous,
                    unit, width, height, pageBottom, 0f, 1f, 1f, colors,
                )
                TabTransition.FADE -> {
                    drawMiniPage(previous, unit, width, height, pageBottom, 0f, 1f, 1f - progress, colors)
                    drawMiniPage(selected, unit, width, height, pageBottom, 0f, 1f, progress, colors)
                }
                TabTransition.SLIDE -> {
                    val direction = if (previous > selected) -1f else 1f
                    drawMiniPage(previous, unit, width, height, pageBottom, -direction * width * progress, 1f, 1f, colors)
                    drawMiniPage(selected, unit, width, height, pageBottom, direction * width * (1f - progress), 1f, 1f, colors)
                }
                TabTransition.SCALE -> {
                    drawMiniPage(previous, unit, width, height, pageBottom, 0f, 1f - 0.12f * progress, 1f - progress, colors)
                    drawMiniPage(selected, unit, width, height, pageBottom, 0f, 0.88f + 0.12f * progress, progress, colors)
                }
            }
        }
    }
    drawMiniBar(bar, unit, colors, floatingBar, liquidGlass)
    val gap = bar.width / 4f
    for (i in 0 until 4) {
        val center = Offset(bar.left + gap * (i + 0.5f), bar.center.y)
        val active = i == selected
        drawPill(
            center,
            unit * (if (active) 0.62f else 0.48f),
            if (active) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.55f),
        )
    }
}

private fun DrawScope.drawMiniPage(
    index: Int,
    unit: Float,
    width: Float,
    height: Float,
    pageBottom: Float,
    dx: Float,
    scale: Float,
    opacity: Float,
    colors: ComposeColors,
) {
    if (opacity <= 0f) return
    val page = MiniPage.entries[index % MiniPage.entries.size]
    translate(dx, 0f) {
        if (scale != 1f) {
            val cx = width / 2f
            val cy = height / 2f
            translate(cx, cy) {
                scale(scale, scale, Offset.Zero) {
                    translate(-cx, -cy) {
                        drawMiniPageContent(page, unit, width, height, pageBottom, opacity, colors)
                    }
                }
            }
        } else {
            drawMiniPageContent(page, unit, width, height, pageBottom, opacity, colors)
        }
    }
}

private fun DrawScope.drawMiniPageContent(
    page: MiniPage,
    unit: Float,
    width: Float,
    height: Float,
    pageBottom: Float,
    opacity: Float,
    colors: ComposeColors,
) {
    val ink = colors.onSurfaceVariant
    val card = colors.card
    val titleWidth = when (page) {
        MiniPage.DASHBOARD -> unit * 6f
        MiniPage.RULES -> unit * 4.4f
        MiniPage.LOGS -> unit * 5.2f
        MiniPage.TOOLS -> unit * 4f
    }
    drawMiniFill(Rect(unit * 1.5f, unit * 1.5f, unit * 1.5f + titleWidth, unit * 2.6f), ink.copy(alpha = 0.5f * opacity))
    drawPill(Offset(width - unit * 2.2f, unit * 1.95f), unit * 0.55f, ink.copy(alpha = 0.22f * opacity))
    when (page) {
        MiniPage.DASHBOARD -> {
            val center = Offset(width / 2f, unit * 7.4f)
            drawPill(center, unit * 2.1f, colors.primary.copy(alpha = opacity))
            drawPill(center, unit * 1.1f, colors.onPrimary.copy(alpha = opacity))
            drawMiniFill(Rect(unit * 1.5f, unit * 10.4f, width - unit * 1.5f, unit * 13.0f), card.copy(alpha = opacity))
            drawMiniFill(Rect(unit * 1.5f, unit * 13.6f, width - unit * 1.5f, unit * 15.8f), card.copy(alpha = opacity))
        }
        MiniPage.RULES -> drawMiniRows(unit, width, height, pageBottom, 6, opacity, colors)
        MiniPage.LOGS -> drawMiniCards(unit, width, height, pageBottom, 3, opacity, colors)
        MiniPage.TOOLS -> drawMiniRows(unit, width, height, pageBottom, 4, opacity, colors)
    }
}

private fun DrawScope.drawMiniRows(
    unit: Float,
    width: Float,
    height: Float,
    pageBottom: Float,
    count: Int,
    opacity: Float,
    colors: ComposeColors,
) {
    val ink = colors.onSurfaceVariant
    var y = unit * 4.2f
    for (i in 0 until count) {
        if (y >= height - pageBottom) break
        drawMiniFill(Rect(unit * 1.5f, y, width - unit * 1.5f, y + unit * 2f), colors.card.copy(alpha = opacity))
        drawPill(Offset(unit * 2.4f, y + unit), unit * 0.42f, ink.copy(alpha = 0.22f * opacity))
        drawMiniFill(Rect(unit * 3.4f, y + unit * 0.7f, unit * 7.4f + (i % 3) * unit, y + unit * 1.3f), ink.copy(alpha = 0.35f * opacity))
        y += unit * 2.5f
    }
}

private fun DrawScope.drawMiniCards(
    unit: Float,
    width: Float,
    height: Float,
    pageBottom: Float,
    count: Int,
    opacity: Float,
    colors: ComposeColors,
) {
    val ink = colors.onSurfaceVariant
    var y = unit * 4.2f
    for (i in 0 until count) {
        if (y >= height - pageBottom) break
        val h = unit * if (i == 0) 3.6f else 2.6f
        drawMiniFill(Rect(unit * 1.5f, y, width - unit * 1.5f, y + h), colors.card.copy(alpha = opacity))
        drawMiniFill(Rect(unit * 2.5f, y + unit * 0.9f, unit * 7f, y + unit * 1.6f), ink.copy(alpha = 0.35f * opacity))
        val rows = if (i == 0) 2 else 1
        for (row in 1..rows) {
            drawMiniFill(
                Rect(
                    unit * 2.5f,
                    y + unit * (0.9f + row * 0.9f),
                    unit * (3f + row + 2.5f),
                    y + unit * (0.9f + row * 0.9f + 0.45f),
                ),
                ink.copy(alpha = 0.2f * opacity),
            )
        }
        y += h + unit * 0.8f
    }
}

private fun DrawScope.drawMiniBar(
    bar: Rect,
    unit: Float,
    colors: ComposeColors,
    floatingBar: Boolean,
    liquidGlass: Boolean,
) {
    if (floatingBar && liquidGlass) {
        drawMiniFill(bar, colors.surfaceContainerHighest.copy(alpha = if (colors.brightnessDark) 0.55f else 0.62f))
        val rim = unit * 0.12f
        drawMiniOutline(bar.deflate(rim / 2f), Color.White.copy(alpha = 0.55f), rim)
        return
    }
    if (floatingBar) {
        drawMiniFill(
            Rect(bar.left, bar.top + unit * 0.3f, bar.right, bar.bottom + unit * 0.3f),
            colors.shadow.copy(alpha = 0.12f),
            shadow = true,
        )
        drawMiniFill(bar, colors.floating)
        return
    }
    drawRect(colors.floating, Offset(bar.left, bar.top), Size(bar.width, bar.height))
}

private fun DrawScope.drawMiniFill(rect: Rect, color: Color, shadow: Boolean = false) {
    val radius = min(24f * density, min(rect.width, rect.height) / 2f)
    drawRoundRect(
        color = color,
        topLeft = Offset(rect.left, rect.top),
        size = Size(rect.width, rect.height),
        cornerRadius = CornerRadius(radius, radius),
    )
}

private fun DrawScope.drawMiniOutline(rect: Rect, color: Color, width: Float) {
    val radius = min(24f * density, min(rect.width, rect.height) / 2f)
    drawRoundRect(
        color = color,
        topLeft = Offset(rect.left, rect.top),
        size = Size(rect.width, rect.height),
        cornerRadius = CornerRadius(radius, radius),
        style = Stroke(width = width),
    )
}

private fun DrawScope.drawPill(center: Offset, radius: Float, color: Color) {
    drawCircle(color = color, radius = radius, center = center)
}
