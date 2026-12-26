package com.haoze.diting.server

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.rootpages.arrObj
import com.haoze.diting.rootpages.asMapOf
import com.haoze.diting.rootpages.bool
import com.haoze.diting.rootpages.float
import com.haoze.diting.rootpages.int
import com.haoze.diting.rootpages.str

@Composable
internal fun ServerRequestOverview(
    stats: List<Map<String, Any?>>,
    strings: Map<String, String>,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    val density = LocalDensity.current.density
    val blockShape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    val singleColumn = textScale >= 1.3f
    ServerCard(chrome, styles) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ServerCardHeader(
                glyph = ComposeGlyphs.CHART_PIE,
                title = strings["serverOverviewTitle"] ?: "",
                chrome = chrome,
                styles = styles,
                trailing = {
                    StatusPill(
                        label = strings["serverLast24Hours"] ?: "",
                        color = colors.primary,
                        alpha = 0.08f,
                        foreground = colors.primary,
                        chrome = chrome,
                        styles = styles,
                        horizontal = 7f,
                        vertical = 3f,
                    )
                },
            )
            val cells: @Composable (Map<String, Any?>) -> Unit = { stat ->
                Column(
                    Modifier
                        .clip(blockShape)
                        .background(colors.primary.copy(alpha = 0.045f))
                        .padding(start = 13.dp, top = 12.dp, end = 13.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val color = toneColor(stat.str("color"), colors)
                        TablerIcon(glyph = stat.int("glyph"), size = 15f, color = color, styles = styles)
                        ComposeText(
                            text = stat.str("label"),
                            modifier = Modifier.weight(1f),
                            style = styles.supporting(textScale, colors.onSurfaceVariant).copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    ComposeText(
                        text = stat.str("value"),
                        style = styles.metricSmall(textScale, colors.onSurface).copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                    )
                    ComposeText(
                        text = stat.str("hint"),
                        style = styles.micro(textScale, colors.onSurfaceVariant),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (singleColumn) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (stat in stats) cells(stat)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (row in stats.chunked(2)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            for (stat in row) {
                                Box(Modifier.weight(1f)) { cells(stat) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ServerEmptyPanel(
    glyph: Int,
    title: String,
    body: String,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.block)
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(shape)
                .background(colors.onSurfaceVariant.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            TablerIcon(glyph = glyph, size = 18f, color = colors.onSurfaceVariant, styles = styles)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            ComposeText(
                text = title,
                style = styles.body(textScale, colors.onSurface, strong = true),
            )
            ComposeText(
                text = body,
                style = styles.caption(textScale, colors.onSurfaceVariant),
            )
        }
    }
}

@Composable
internal fun MiniMetric(
    label: String,
    value: String,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    color: Color? = null,
) {
    val colors = chrome.colors
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        ComposeText(
            text = label,
            style = styles.caption(chrome.textScale, colors.onSurfaceVariant),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        ComposeText(
            text = value,
            style = styles.body(chrome.textScale, color ?: colors.onSurface, strong = true).copy(
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ServerCacheOverview(
    cache: Map<String, Any?>,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    strings: Map<String, String>,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    ServerCard(chrome, styles) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ServerCardHeader(
                glyph = ComposeGlyphs.DATABASE,
                title = strings["serverCacheEfficiency"] ?: "",
                chrome = chrome,
                styles = styles,
                trailing = {
                    StatusPill(
                        label = cache.str("hitRateText"),
                        color = colors.primary,
                        alpha = 0.08f,
                        foreground = colors.primary,
                        chrome = chrome,
                        styles = styles,
                        tabular = true,
                    )
                },
            )
            if (cache.bool("empty")) {
                ServerEmptyPanel(
                    glyph = ComposeGlyphs.DATABASE,
                    title = strings["serverNoStatistics"] ?: "",
                    body = strings["serverLogEmptyBody"] ?: "",
                    chrome = chrome,
                    styles = styles,
                )
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ComposeText(
                            text = cache.str("hitRateText"),
                            style = styles.metricSmall(textScale, colors.primary).copy(fontFeatureSettings = "tnum"),
                        )
                        ComposeText(
                            text = strings["serverCacheHit"] ?: "",
                            style = styles.caption(textScale, colors.onSurfaceVariant),
                        )
                    }
                    ComposeText(
                        text = cache.str("cachedQueriesText"),
                        style = styles.badge(textScale, colors.onSurfaceVariant).copy(fontFeatureSettings = "tnum"),
                    )
                }
                val density = LocalDensity.current.density
                val shape = remember(density) {
                    val r = ComposeTokens.CORNER_STANDARD * density
                    RoundedSuperellipseShape(r, r, r, r)
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(9.dp)
                        .clip(shape)
                        .background(colors.block),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((cache.float("hitRate") ?: 0f).coerceIn(0f, 1f))
                            .height(9.dp)
                            .background(colors.primary),
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(Modifier.weight(1f)) {
                        MiniMetric(
                            strings["serverLogCached"] ?: "",
                            cache.str("cachedText"),
                            chrome,
                            styles,
                            color = colors.primary,
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        MiniMetric(strings["serverCacheForwarded"] ?: "", cache.str("forwardedText"), chrome, styles)
                    }
                    Box(Modifier.weight(1f)) {
                        MiniMetric(
                            strings["serverCacheErrors"] ?: "",
                            cache.str("errorsText"),
                            chrome,
                            styles,
                            color = if (cache.bool("hasErrors")) colors.error else null,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ServerRankingCard(
    glyph: Int,
    title: String,
    items: List<Map<String, Any?>>,
    emptyText: String,
    emptyBody: String,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    ServerCard(chrome, styles) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ServerCardHeader(glyph = glyph, title = title, chrome = chrome, styles = styles)
            if (items.isEmpty()) {
                ServerEmptyPanel(glyph = glyph, title = emptyText, body = emptyBody, chrome = chrome, styles = styles)
            } else {
                for (item in items) {
                    val rank = item.int("rank")
                    val highlighted = rank == 1
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(shape)
                                .background(
                                    if (highlighted) colors.primary.copy(alpha = 0.08f)
                                    else colors.onSurfaceVariant.copy(alpha = 0.09f),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            ComposeText(
                                text = "$rank",
                                style = styles.badge(
                                    textScale,
                                    if (highlighted) colors.primary else colors.onSurfaceVariant,
                                ).copy(fontFeatureSettings = "tnum"),
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                ComposeText(
                                    text = item.str("name"),
                                    modifier = Modifier.weight(1f),
                                    style = if (highlighted) styles.body(textScale, colors.onSurface, strong = true)
                                    else styles.supporting(textScale, colors.onSurface),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                ComposeText(
                                    text = item.str("countText"),
                                    style = styles.badge(textScale, colors.onSurfaceVariant).copy(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                )
                            }
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(colors.onSurfaceVariant.copy(alpha = 0.09f)),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(item.float("progress").coerceIn(0f, 1f))
                                        .height(4.dp)
                                        .background(colors.primary.copy(alpha = if (highlighted) 0.82f else 0.42f)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

