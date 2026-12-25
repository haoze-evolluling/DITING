package com.haoze.diting.logpages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeChipRow
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeFilterPill
import com.haoze.diting.composeshared.ComposeFloatingBarSurface
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeIconBadge
import com.haoze.diting.composeshared.ComposeKeyValueRow
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMetaChip
import com.haoze.diting.composeshared.ComposeNullStatus
import com.haoze.diting.composeshared.ComposePageLoading
import com.haoze.diting.composeshared.ComposeSectionBlock
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSectionNote
import com.haoze.diting.composeshared.ComposeSheet
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTonalChip
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.resolveRole
import com.haoze.diting.composeshared.ComposeSearchField

@Composable
internal fun LogsOverviewCardView(
    tiles: List<LogTileData>,
    ratio: LogRatioData?,
    showFooterNote: String? = null,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    ComposeCard(
        colors = colors,
        padding = PaddingValues(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (row in tiles.chunked(2)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        for (tile in row) {
                            TileView(
                                tile = tile,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            if (ratio != null) {
                val visible = ratio.segments.filter { it.value > 0 }
                val total = visible.sumOf { it.value }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ComposeText(
                            text = ratio.label,
                            modifier = Modifier.weight(1f),
                            style = styles.supporting(textScale, colors.onSurfaceVariant),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        ComposeText(
                            text = ratio.value,
                            style = styles.sectionLabel(textScale, colors.onSurface).copy(
                                fontFeatureSettings = "tnum",
                            ),
                            maxLines = 1,
                        )
                    }
                    val density = LocalDensity.current.density
                    val shape = remember(density) {
                        val radius = ComposeTokens.CORNER_STANDARD * density
                        RoundedSuperellipseShape(radius, radius, radius, radius)
                    }
                    if (total == 0) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(shape)
                                .background(colors.surfaceContainerHighest),
                        )
                    } else {
                        Row(
                            Modifier.fillMaxWidth().height(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (segment in visible) {
                                val fraction = (segment.value.toFloat() / total).coerceIn(0.02f, 1f)
                                val flex = kotlin.math.round(1000 * fraction).toInt().coerceAtLeast(1)
                                Box(
                                    Modifier
                                        .weight(flex.toFloat())
                                        .height(8.dp)
                                        .clip(shape)
                                        .background(colors.resolveRole(segment.color, colors.onSurface)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (showFooterNote != null) {
        ComposeSectionNote(
            text = showFooterNote,
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
    }
}

@Composable
private fun TileView(
    tile: LogTileData,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val accent = colors.resolveRole(tile.color, colors.onSurfaceVariant)
    Column(
        modifier
            .clip(shape)
            .background(colors.block)
            .padding(start = 12.dp, top = 10.dp, end = 12.dp, bottom = 11.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            TablerIcon(
                glyph = tile.glyph,
                size = 13f,
                color = accent,
                styles = styles,
            )
            ComposeText(
                text = tile.label,
                modifier = Modifier.weight(1f),
                style = styles.caption(textScale, colors.onSurfaceVariant),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ComposeText(
            text = tile.value,
            style = styles.metricSmall(
                textScale,
                colors.resolveRole(tile.color, colors.onSurface),
            ).copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptySectionCard(
    glyph: Int,
    title: String,
    description: String,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    ComposeCard(
        colors = colors,
        padding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 22.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ComposeIconBadge(
                glyph = glyph,
                color = colors.surfaceContainerHighest,
                foregroundColor = colors.onSurfaceVariant,
                styles = styles,
                size = 44f,
                glyphSize = 20f,
            )
            Spacer(Modifier.height(8.dp))
            ComposeText(
                text = title,
                style = styles.cardTitle(textScale, colors.onSurface).copy(textAlign = TextAlign.Center),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            ComposeText(
                text = description,
                style = styles.body(textScale, colors.onSurfaceVariant).copy(textAlign = TextAlign.Center),
            )
        }
    }
}

@Composable
internal fun RaceSections(
    state: LogSubpageUiState,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    val strings = state.strings
    val data = state.race
    if (state.status == "error") {
        ErrorRow(
            title = strings["overview"] ?: "",
            subtitle = state.errorText ?: "",
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
    } else if (data == null) {
        LoadingSection(state.loadingLabel, colors, textScale, styles)
    } else {
        ComposeSectionHeader(
            title = strings["overview"] ?: "",
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        Box(Modifier.padding(horizontal = 16.dp)) {
            LogsOverviewCardView(
                tiles = data.tiles,
                ratio = data.ratio,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
        }
        ComposeSectionNote(
            text = data.note,
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        if (data.strategies.isNotEmpty()) {
            ComposeSectionHeader(
                title = strings["strategyTitle"] ?: "",
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            Box(Modifier.padding(horizontal = 16.dp)) {
                ComposeCardList(count = data.strategies.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    val item = data.strategies[index]
                    ComposeListRow(
                        title = item.label,
                        subtitle = item.subtitle,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        subtitleMaxLines = 2,
                        leadingContent = {
                            ComposeIconBadge(
                                glyph = item.glyph,
                                color = colors.block,
                                foregroundColor = colors.primary,
                                styles = styles,
                                size = 34f,
                                glyphSize = 17f,
                            )
                        },
                        trailing = {
                            ComposeText(
                                text = item.trailing,
                                style = styles.body(textScale, colors.onSurfaceVariant),
                                maxLines = 1,
                            )
                        },
                    )
                }
            }
        }
        if (data.winners.isEmpty()) {
            ComposeSectionHeader(
                title = strings["winnerTitle"] ?: "",
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            Box(Modifier.padding(horizontal = 16.dp)) {
                EmptySectionCard(
                    glyph = ComposeGlyphs.ARROWS_SHUFFLE,
                    title = strings["noWinnersTitle"] ?: "",
                    description = strings["noWinnersBody"] ?: "",
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
            }
        } else {
            ComposeSectionHeader(
                title = strings["winnerTitle"] ?: "",
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            Box(Modifier.padding(horizontal = 16.dp)) {
                ComposeCardList(count = data.winners.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    val item = data.winners[index]
                    val density = LocalDensity.current.density
                    val barShape = remember(density) {
                        val radius = ComposeTokens.CORNER_STANDARD * density
                        RoundedSuperellipseShape(radius, radius, radius, radius)
                    }
                    ComposeListRow(
                        title = item.name,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        subtitleContent = {
                            Column(
                                Modifier.padding(top = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ComposeText(
                                    text = item.subtitle,
                                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(barShape)
                                        .background(colors.onSurface.copy(alpha = 0.08f)),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(0.01f + 0.99f * item.share.coerceIn(0f, 1f))
                                            .height(5.dp)
                                            .background(colors.primary),
                                    )
                                }
                            }
                        },
                        leadingContent = {
                            RankBadge(rank = item.rank, colors = colors, textScale = textScale, styles = styles)
                        },
                        trailing = {
                            ComposeText(
                                text = item.trailing,
                                style = styles.body(textScale, colors.primary, strong = true),
                                maxLines = 1,
                            )
                        },
                    )
                }
            }
        }
        if (data.smartSelections.isNotEmpty()) {
            ComposeSectionHeader(
                title = strings["smartTitle"] ?: "",
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            Box(Modifier.padding(horizontal = 16.dp)) {
                ComposeCardList(count = data.smartSelections.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    val item = data.smartSelections[index]
                    ComposeListRow(
                        title = item.title,
                        subtitle = item.subtitle,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        subtitleMaxLines = 2,
                        leadingContent = {
                            ComposeIconBadge(
                                glyph = ComposeGlyphs.SPARKLES,
                                color = colors.block,
                                foregroundColor = colors.primary,
                                styles = styles,
                                size = 34f,
                                glyphSize = 17f,
                            )
                        },
                        trailing = {
                            ComposeText(
                                text = item.trailing,
                                style = styles.body(textScale, colors.onSurfaceVariant),
                                maxLines = 1,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RankBadge(
    rank: Int,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    val (fg, bg) = when (rank) {
        1 -> colors.onPrimary to colors.primary
        2, 3 -> colors.primary to colors.primary.copy(alpha = 0.12f)
        else -> colors.onSurfaceVariant to colors.block
    }
    val density = LocalDensity.current.density
    val badgeShape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        Modifier
            .size(26.dp)
            .clip(badgeShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        ComposeText(
            text = rank.toString(),
            style = styles.badge(textScale, fg),
            maxLines = 1,
        )
    }
}

@Composable
internal fun BootstrapSections(
    state: LogSubpageUiState,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    val strings = state.strings
    val data = state.bootstrap
    if (state.status == "error") {
        ErrorRow(
            title = strings["overview"] ?: "",
            subtitle = state.errorText ?: "",
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
    } else if (data == null) {
        LoadingSection(state.loadingLabel, colors, textScale, styles)
    } else {
        ComposeSectionHeader(
            title = strings["overview"] ?: "",
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        Box(Modifier.padding(horizontal = 16.dp)) {
            LogsOverviewCardView(
                tiles = data.tiles,
                ratio = data.ratio,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
        }
        ComposeSectionNote(
            text = data.note,
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        ComposeSectionHeader(
            title = strings["nodesTitle"] ?: "",
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        if (data.nodes.isEmpty()) {
            Box(Modifier.padding(horizontal = 16.dp)) {
                EmptySectionCard(
                    glyph = ComposeGlyphs.SERVER_2,
                    title = strings["noProbesTitle"] ?: "",
                    description = strings["noProbesBody"] ?: "",
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
            }
        } else {
            Box(Modifier.padding(horizontal = 16.dp)) {
                ComposeCardList(count = data.nodes.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    val item = data.nodes[index]
                    ComposeListRow(
                        title = item.title,
                        subtitle = item.subtitle,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        leadingGlyph = ComposeGlyphs.SERVER_2,
                        subtitleMaxLines = 2,
                        trailing = {
                            ComposeText(
                                text = item.trailing,
                                style = styles.body(textScale, colors.primary, strong = true),
                                maxLines = 1,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun SubscriptionStatsSections(
    state: LogSubpageUiState,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    val strings = state.strings
    val data = state.subStats
    if (state.status == "error") {
        ErrorRow(
            title = strings["overview"] ?: "",
            subtitle = state.errorText ?: "",
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        return
    }
    if (data == null) {
        LoadingSection(state.loadingLabel, colors, textScale, styles)
        return
    }
    if (data.missingColumn) {
        ComposeSectionHeader(
            title = strings["blockingSubs"] ?: "",
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        Box(Modifier.padding(horizontal = 16.dp)) {
            ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                ComposeListRow(
                    title = strings["missingColumn"] ?: "",
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    onPressedChange = onPressedChange,
                    leadingGlyph = ComposeGlyphs.ALERT_TRIANGLE,
                    leadingColor = colors.warning,
                )
            }
        }
        return
    }
    ComposeSectionHeader(
        title = strings["overview"] ?: "",
        colors = colors,
        textScale = textScale,
        styles = styles,
    )
    Box(Modifier.padding(horizontal = 16.dp)) {
        LogsOverviewCardView(
            tiles = data.tiles,
            ratio = data.ratio,
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
    }
    ComposeSectionHeader(
        title = strings["blockingSubs"] ?: "",
        colors = colors,
        textScale = textScale,
        styles = styles,
    )
    if (data.items.isEmpty()) {
        Box(Modifier.padding(horizontal = 16.dp)) {
            EmptySectionCard(
                glyph = ComposeGlyphs.LIST_DETAILS,
                title = strings["noBlockingTitle"] ?: "",
                description = strings["noBlockingBody"] ?: "",
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
        }
    } else {
        Box(Modifier.padding(horizontal = 16.dp)) {
            ComposeCardList(count = data.items.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                val item = data.items[index]
                val dimmed = item.deleted || !item.enabled
                ComposeListRow(
                    title = item.name,
                    subtitle = item.subtitle,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    onPressedChange = onPressedChange,
                    leadingContent = {
                        ComposeIconBadge(
                            glyph = if (item.deleted) ComposeGlyphs.ALERT_TRIANGLE else ComposeGlyphs.LIST_DETAILS,
                            color = colors.block,
                            foregroundColor = when {
                                item.deleted -> colors.onSurfaceVariant
                                item.enabled -> colors.primary
                                else -> colors.onSurfaceVariant
                            },
                            styles = styles,
                            size = 34f,
                            glyphSize = 17f,
                        )
                    },
                    trailing = {
                        ComposeText(
                            text = item.rate,
                            style = styles.body(
                                textScale,
                                if (dimmed) colors.onSurfaceVariant else colors.primary,
                                strong = true,
                            ),
                            maxLines = 1,
                        )
                    },
                )
            }
        }
    }
}

@Composable
internal fun HitRankingSections(
    state: LogSubpageUiState,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onAction: (String, Map<String, Any?>) -> Unit,
) {
    val strings = state.strings
    val data = state.hitRanking
    if (state.status == "error") {
        ErrorRow(
            title = state.title,
            subtitle = state.errorText ?: "",
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        return
    }
    if (data == null) {
        ComposePageLoading(
            label = state.loadingLabel,
            colors = colors,
            textScale = textScale,
            styles = styles,
            modifier = Modifier.padding(vertical = 32.dp),
        )
        return
    }
    if (data.empty) {
        ComposeSectionHeader(title = state.title, colors = colors, textScale = textScale, styles = styles)
        Box(Modifier.padding(horizontal = 16.dp)) {
            EmptySectionCard(
                glyph = ComposeGlyphs.BAN,
                title = strings["emptyTitle"] ?: "",
                description = strings["emptyBody"] ?: "",
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
        }
        return
    }
    ComposeSectionHeader(
        title = strings["domainsTitle"] ?: "",
        colors = colors,
        textScale = textScale,
        styles = styles,
    )
    Box(Modifier.padding(horizontal = 16.dp)) {
        ComposeCardList(count = data.domains.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
            val (label, count) = data.domains[index]
            ComposeListRow(
                title = label,
                colors = colors,
                textScale = textScale,
                styles = styles,
                topRadius = topRadius,
                bottomRadius = bottomRadius,
                separatorVisible = separatorVisible,
                leadingGlyph = ComposeGlyphs.BAN,
                onClick = { onAction("openHitRuleTest", mapOf("domain" to label)) },
                onPressedChange = onPressedChange,
                trailing = {
                    ComposeText(
                        text = count,
                        style = styles.body(textScale, colors.onSurface, strong = true),
                        maxLines = 1,
                    )
                },
            )
        }
    }
    if (data.reasons.isNotEmpty()) {
        ComposeSectionHeader(
            title = strings["reasonsTitle"] ?: "",
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        Box(Modifier.padding(horizontal = 16.dp)) {
            ComposeCardList(count = data.reasons.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                val (label, count) = data.reasons[index]
                ComposeListRow(
                    title = label,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    leadingGlyph = ComposeGlyphs.LIST_DETAILS,
                    onPressedChange = onPressedChange,
                    trailing = {
                        ComposeText(
                            text = count,
                            style = styles.body(textScale, colors.onSurface, strong = true),
                            maxLines = 1,
                        )
                    },
                )
            }
        }
    }
}

