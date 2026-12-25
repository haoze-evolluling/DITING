package com.haoze.diting.composeshared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/**
 * 底部悬浮 dock（对应 Flutter `NavigationDock` / `FloatingNavigationBar`）。
 *
 * 数值逐项对齐 `lib/ui/navigation_dock.dart`：胶囊高度 62、内边距 4、两侧外边距 21、
 * 阴影留白 8、选中「透镜」为 `SurfaceLevel.floatingOf.next` 色。
 */
internal data class ComposeDockDestination(
    val key: String,
    val label: String,
    val glyph: Int,
    val filledGlyph: Int? = null,
)

private const val DOCK_BAR_HEIGHT = 62f
private const val DOCK_BAR_PADDING = 4f
private const val DOCK_EDGE_MARGIN = 21f
private const val DOCK_SHADOW_ROOM = 8f
private const val DOCK_ICON_SIZE = 28f
private const val DOCK_LABEL_GAP = 2f
private const val DOCK_LABEL_INSET = 2f
private const val DOCK_MAX_ITEM_EXTENT = 86f
private const val DOCK_MIN_CELL = 54f
private const val DOCK_TITLE_ROOM = 12f
private const val DOCK_FULL_WIDTH_COUNT = 5
private const val DOCK_WIDEST_PHONE = 440f
private const val DOCK_CROWDED_OVERLAP = 8.25f
private const val DOCK_MIN_FOUR_LENS = 94f

/** `dockContentGap`：页面滚动内容与 dock 之间的间距。 */
internal const val DOCK_CONTENT_GAP = 16f

/** 底部胶囊占据的总高度（不含状态栏）。 */
internal fun composeDockInset(bottomInset: Float): Float =
    DOCK_BAR_HEIGHT + max(DOCK_EDGE_MARGIN, bottomInset) + DOCK_CONTENT_GAP

private class DockLayout(
    val inset: Float,
    val cells: List<Float>,
    val lenses: List<Float>,
) {
    val centers: List<Float> = buildList {
        var start = inset
        for (cell in cells) {
            add(start + cell / 2f)
            start += cell
        }
    }

    fun centerAt(position: Float): Float {
        if (cells.isEmpty()) return 0f
        if (cells.size == 1) return centers[0]
        val index = position.toInt().coerceIn(0, cells.size - 2)
        val pitch = centers[index + 1] - centers[index]
        return centers[index] + (position - index) * pitch
    }

    fun lensAt(position: Float): Float {
        if (cells.isEmpty()) return 0f
        val last = cells.size - 1
        val clamped = position.coerceIn(0f, last.toFloat())
        val index = clamped.toInt()
        if (index >= last) return lenses[last]
        return lenses[index] + (lenses[index + 1] - lenses[index]) * (clamped - index)
    }

    companion object {
        fun even(span: Float, count: Int, lens: Float): DockLayout {
            if (count <= 1) {
                return DockLayout(
                    inset = DOCK_BAR_PADDING,
                    cells = if (count == 1) listOf(max(span - DOCK_BAR_PADDING * 2, 0f)) else emptyList(),
                    lenses = if (count == 1) listOf(span) else emptyList(),
                )
            }
            val overlap = (lens * count - span) / (count - 1)
            return DockLayout(
                inset = overlap / 2f,
                cells = List(count) { max(lens - overlap, 0f) },
                lenses = List(count) { lens },
            )
        }

        fun titled(span: Float, rooms: List<Float>, overlap: Float): DockLayout {
            val room = max(span - overlap, 0f)
            val total = rooms.sum()
            val cells = if (total <= room) {
                rooms.map { it * room / total }
            } else {
                squeeze(rooms, room)
            }
            return DockLayout(
                inset = overlap / 2f,
                cells = cells,
                lenses = cells.map { it + overlap },
            )
        }

        private fun squeeze(rooms: List<Float>, room: Float): List<Float> {
            val floor = min(room / rooms.size, DOCK_ICON_SIZE + DOCK_LABEL_INSET * 2)
            val wide = rooms.sortedDescending()
            var cut = 0f
            var taken = 0f
            for (count in 1..wide.size) {
                taken += wide[count - 1]
                cut = (taken - (room - (wide.size - count) * floor)) / count
                if (count == wide.size || wide[count] - cut <= floor) break
            }
            return rooms.map { max(it - cut, floor) }
        }
    }
}

/**
 * `_dockLayout`：目的地不超过 3 个时一律等分；更多时按 iOS 式标题宽度分配。
 */
private fun dockLayout(span: Float, titles: List<Float>): DockLayout {
    val count = titles.size
    if (count <= 3) {
        return DockLayout.even(
            span,
            count,
            (span + DOCK_BAR_PADDING * 2 * (count - 1)) / max(count, 1),
        )
    }
    val widest = titles.maxOrNull() ?: 0f
    val rooms = titles.map { max(DOCK_MIN_CELL, it + DOCK_TITLE_ROOM) }
    val shortTitles = widest + DOCK_TITLE_ROOM <= DOCK_MIN_CELL
    val rest: Float
    val reach: Float
    val most: Float
    val loose: Float
    val slack: Float
    if (count == 4) {
        rest = if (shortTitles) 40f / 3f else 28f / 3f
        reach = 40f
        most = 22f
        loose = 28f
        slack = 82f
    } else {
        rest = 8.25f
        reach = 34f
        most = 20f
        loose = 22f
        slack = 78f
    }
    val wanted = rooms.sum()
    if (span < wanted + slack) {
        return DockLayout.titled(span, rooms, DOCK_CROWDED_OVERLAP)
    }
    val lens = max((span + rest * (count - 1)) / count, widest + reach)
    if ((lens * count - span) / (count - 1) > most) {
        return DockLayout.titled(span, rooms, loose)
    }
    val resolved = if (count == 4 && shortTitles) max(lens, DOCK_MIN_FOUR_LENS) else lens
    return DockLayout.even(span, count, resolved)
}

/** 底部悬浮 dock，[selectedIndex] 为 -1 时无选中项。 */
@Composable
internal fun ComposeNavigationDock(
    destinations: List<ComposeDockDestination>,
    selectedIndex: Int,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    bottomInset: Float,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (destinations.isEmpty()) return
    val bottomMargin = max(DOCK_EDGE_MARGIN, bottomInset)
    val barWidth = if (destinations.size >= DOCK_FULL_WIDTH_COUNT) {
        DOCK_WIDEST_PHONE - DOCK_EDGE_MARGIN * 2
    } else {
        destinations.size * DOCK_MAX_ITEM_EXTENT + DOCK_BAR_PADDING * 4
    }
    Box(
        modifier
            .fillMaxWidth()
            .height((DOCK_SHADOW_ROOM + DOCK_BAR_HEIGHT + bottomMargin).dp),
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = DOCK_EDGE_MARGIN.dp)) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = DOCK_SHADOW_ROOM.dp)
                    .width(barWidth.dp)
                    .height(DOCK_BAR_HEIGHT.dp),
            ) {
                DockBar(
                    destinations = destinations,
                    selectedIndex = selectedIndex,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    barWidth = barWidth,
                    onSelected = onSelected,
                )
            }
        }
    }
}

@Composable
private fun DockBar(
    destinations: List<ComposeDockDestination>,
    selectedIndex: Int,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    barWidth: Float,
    onSelected: (Int) -> Unit,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val measureStyle = styles.dockLabel(textScale, ComposeColors().onSurfaceVariant)
    val labelWidths = destinations.map { destination ->
        measurer.measure(
            text = destination.label,
            style = measureStyle,
            maxLines = 1,
            softWrap = false,
        ).size.width / density.density
    }
    val innerHeight = DOCK_BAR_HEIGHT - DOCK_BAR_PADDING * 2
    val layout = dockLayout(barWidth - DOCK_BAR_PADDING * 2, labelWidths)
    ComposeFloatingBarSurface(colors = colors) {
        Box(Modifier.fillMaxSize().padding(DOCK_BAR_PADDING.dp)) {
            val pill = pillShape(density.density)
            if (selectedIndex >= 0 && selectedIndex < destinations.size) {
                val lensWidth = layout.lensAt(selectedIndex.toFloat())
                val lensLeft = layout.centerAt(selectedIndex.toFloat()) - lensWidth / 2f
                Box(
                    Modifier
                        .padding(start = lensLeft.dp)
                        .width(lensWidth.dp)
                        .height(innerHeight.dp)
                        .clip(pill)
                        .background(if (colors.brightnessDark) colors.inset else colors.block),
                )
            }
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = layout.inset.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                destinations.forEachIndexed { index, destination ->
                    val selected = index == selectedIndex
                    val tint = if (selected) colors.primary else colors.onSurfaceVariant
                    Box(
                        Modifier
                            .width(layout.cells[index].dp)
                            .height(innerHeight.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = true, color = colors.primary),
                            ) { onSelected(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = DOCK_LABEL_INSET.dp),
                        ) {
                            TablerIcon(
                                glyph = if (selected) {
                                    destination.filledGlyph ?: destination.glyph
                                } else {
                                    destination.glyph
                                },
                                size = DOCK_ICON_SIZE,
                                color = tint,
                                styles = styles,
                            )
                            Spacer(Modifier.height(DOCK_LABEL_GAP.dp))
                            BasicText(
                                text = destination.label,
                                style = styles.dockLabel(textScale, tint),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 胶囊形状：`StadiumBorder`。 */
private fun pillShape(density: Float) = RoundedSuperellipseShape(
    topStartRadius = 1000f * density,
    topEndRadius = 1000f * density,
    bottomEndRadius = 1000f * density,
    bottomStartRadius = 1000f * density,
)
