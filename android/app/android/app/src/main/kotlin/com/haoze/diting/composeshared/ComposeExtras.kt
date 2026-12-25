package com.haoze.diting.composeshared

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** `StatStrip` 的单项数据。 */
internal data class ComposeStatItem(
    val label: String,
    val value: String,
    val color: Color? = null,
)

/** `StatStrip` 的 Compose 复刻：等宽分栏、1dp 分隔线、数值 + 标签。 */
@Composable
internal fun ComposeStatStrip(
    stats: List<ComposeStatItem>,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(padding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        stats.forEachIndexed { index, item ->
            if (index > 0) {
                Box(
                    Modifier
                        .width(1.dp)
                        .height(28.dp)
                        .background(colors.onSurface.copy(alpha = 0.12f)),
                )
            }
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ComposeText(
                    text = item.value,
                    style = styles.sectionTitle(textScale, item.color ?: colors.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                ComposeText(
                    text = item.label,
                    style = styles.caption(textScale, colors.onSurfaceVariant),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** `FilterPill` 的 Compose 复刻：TonalChip + 选中态主色。 */
@Composable
internal fun ComposeFilterPill(
    label: String,
    selected: Boolean,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    raisedColor: Color = colors.card,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val background = if (selected) colors.primary else raisedColor
    val foreground = if (selected) colors.onPrimary else colors.onSurfaceVariant
    val hasCjk = label.any { it.code >= 0x2E80 }
    val labelOffset = if (hasCjk) 0.5f * textScale else 0f
    Box(
        modifier
            .height(32.dp)
            .clip(shape)
            .background(background)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = foreground, bounded = true),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 6.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        ComposeText(
            text = label,
            modifier = Modifier.padding(top = labelOffset.dp),
            style = styles.badge(textScale, foreground),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** `ChipRow`：高度 32 的横向滚动筛选胶囊行。 */
@Composable
internal fun ComposeChipRow(
    colors: ComposeColors,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(32.dp)
            .horizontalScroll(rememberScrollState()),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            content()
        }
    }
}

/** `KeyValueRow` 的 Compose 复刻：左 2 右 3、两端对齐。 */
@Composable
internal fun ComposeKeyValueRow(
    label: String,
    value: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    tabular: Boolean = false,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        ComposeText(
            text = label,
            modifier = Modifier.weight(2f),
            style = styles.body(textScale, colors.onSurfaceVariant),
        )
        Spacer(Modifier.width(12.dp))
        ComposeText(
            text = value,
            modifier = Modifier.weight(3f),
            style = styles.body(textScale, colors.onSurface).let { base ->
                if (tabular) base.copy(fontFeatureSettings = "tnum") else base
            },
            textAlign = TextAlign.End,
        )
    }
}

/** `SectionBlock`：标题 + 内容 + 16dp 底部间距。 */
@Composable
internal fun ComposeSectionBlock(
    title: String?,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
    ) {
        if (title != null) {
            ComposeSectionHeader(
                title = title,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            Spacer(Modifier.height(8.dp))
        }
        Box(Modifier.padding(horizontal = 16.dp)) {
            content()
        }
    }
}

/**
 * `showSheet`（`SnapSheetRoute`）的 Compose 复刻：底部弹层、24dp 顶部圆角、
 * 默认高度为可用高度的 9/16，可上拉展开至 90%，点击遮罩或下拉收起。
 */
@Composable
internal fun ComposeSheet(
    onDismiss: () -> Unit,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    title: String? = null,
    topInset: Float = 0f,
    onClose: (() -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    val sheetShape = remember(density) {
        RoundedSuperellipseShape(
            topStartRadius = ComposeTokens.CORNER_STANDARD * density,
            topEndRadius = ComposeTokens.CORNER_STANDARD * density,
            bottomEndRadius = 0f,
            bottomStartRadius = 0f,
        )
    }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(colors.scrim.copy(alpha = 0.32f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        val screenHeight = maxHeight.value
        val baseHeight = (screenHeight - topInset) * (9f / 16f)
        val maxSheetHeight = (screenHeight - topInset) * 0.9f
        var expanded by remember { mutableStateOf(false) }
        val scrollBridge = remember(expanded) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset {
                    if (!expanded && available.y < 0f) {
                        expanded = true
                        return available
                    }
                    return Offset.Zero
                }
            }
        }
        val expansion by animateFloatAsState(
            targetValue = if (expanded) 1f else 0f,
            label = "sheet-expansion",
        )
        val height = baseHeight + (maxSheetHeight - baseHeight) * expansion
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(height.dp)
                .clip(sheetShape)
                .background(colors.page)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            if (title != null) {
                SheetHeader(
                    title = title,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onClose = onClose ?: onDismiss,
                    actions = actions,
                    modifier = Modifier.pointerInput(Unit) {
                        var total = 0f
                        detectVerticalDragGestures(
                            onDragStart = { total = 0f },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                total += dragAmount
                            },
                            onDragEnd = {
                                if (total < -30f) {
                                    expanded = true
                                } else if (total > 30f) {
                                    if (expanded) expanded = false else onDismiss()
                                }
                            },
                        )
                    },
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth().nestedScroll(scrollBridge)) {
                content()
            }
        }
    }
}

@Composable
private fun SheetHeader(
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onClose: () -> Unit,
    actions: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val handleShape = remember(density) {
        val radius = 8f * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Column(
        modifier
            .fillMaxWidth()
            .height(68.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .width(28.dp)
                .height(4.dp)
                .clip(handleShape)
                .background(colors.onSurfaceVariant),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            ComposeText(
                text = title,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 76.dp),
                style = styles.cardTitle(textScale, colors.onSurface),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TonalIconButton(
                    glyph = ComposeGlyphs.X,
                    iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    tooltip = null,
                    onClick = onClose,
                )
                Spacer(Modifier.weight(1f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ComposeTokens.APP_BAR_ACTION_GAP.dp),
                ) {
                    actions?.invoke()
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/** 全宽主色胶囊按钮（Material `FilledButton.icon` 的 Compose 复刻）。 */
@Composable
internal fun ComposeFilledButton(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    glyph: Int? = null,
    loading: Boolean = false,
) {
    val pill = remember { androidx.compose.foundation.shape.RoundedCornerShape(percent = 50) }
    val enabled = onClick != null && !loading
    Box(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(pill)
            .background(
                if (onClick != null) colors.primary else colors.onSurface.copy(alpha = 0.12f),
            )
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = colors.onPrimary, bounded = true),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            ComposeCircleLoading(
                color = colors.onPrimary,
                size = 18f,
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (glyph != null) {
                    TablerIcon(
                        glyph = glyph,
                        size = 18f,
                        color = if (onClick != null) colors.onPrimary else colors.onSurface.copy(alpha = 0.38f),
                        styles = styles,
                    )
                }
                ComposeText(
                    text = label,
                    style = styles.button(
                        textScale,
                        if (onClick != null) colors.onPrimary else colors.onSurface.copy(alpha = 0.38f),
                    ).copy(fontWeight = FontWeight.W600),
                    maxLines = 1,
                )
            }
        }
    }
}
