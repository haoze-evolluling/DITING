package com.haoze.diting.logpages

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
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

internal data class LogSubpageActions(
    val onBack: () -> Unit,
    val onRefresh: () -> Unit,
    val onSelectRange: (String) -> Unit,
    val onAction: (String, Map<String, Any?>) -> Unit,
    val onCopy: (String, String) -> Unit,
)

@Composable
internal fun LogSubpageScreen(
    state: LogSubpageUiState,
    styles: ComposeTextStyles,
    actions: LogSubpageActions,
    modifier: Modifier = Modifier,
) {
    ProvideFontScale(fontScale = 1f) {
        val colors = state.colors
        val textScale = state.textScale
        val strings = state.strings
        var query by remember(state.screen) { mutableStateOf("") }
        var selectedId by remember(state.screen) { mutableStateOf<String?>(null) }
        val selected = state.entries.firstOrNull { it.id == selectedId }
        BackHandler(enabled = selected != null) { selectedId = null }
        val target = rangeTargetOf(state.screen)

        Box(modifier.fillMaxSize().background(colors.page)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = state.chrome.listTopPadding.dp),
            ) {
                if (target != null) {
                    RangeSection(
                        state = state,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        onSelect = actions.onSelectRange,
                    )
                }
                when (state.screen) {
                    "cache" -> CacheSections(
                        state = state,
                        entries = filterCacheEntries(state.entries, query),
                        query = query,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        onSelect = { selectedId = it },
                    )
                    "race" -> RaceSections(
                        state = state,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                    "bootstrap" -> BootstrapSections(
                        state = state,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                    "subscriptionStats" -> SubscriptionStatsSections(
                        state = state,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                    "hitRanking" -> HitRankingSections(
                        state = state,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        onAction = actions.onAction,
                    )
                }
                Spacer(Modifier.height((state.chrome.bottomInset + if (state.screen == "cache") 64f else 0f).dp))
            }

            ComposeTopBar(
                title = state.title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                topInset = state.chrome.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = true,
                onBack = actions.onBack,
                actions = {
                    TonalIconButton(
                        glyph = ComposeGlyphs.REFRESH,
                        iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        tooltip = state.refreshTooltip,
                        onClick = actions.onRefresh,
                    )
                },
            )

            if (state.screen == "cache") {
                CacheDockedSearch(
                    state = state,
                    query = query,
                    onQueryChange = { query = it },
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            if (selected != null) {
                CacheDetailSheet(
                    state = state,
                    entry = selected,
                    strings = strings,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    bottomInset = state.chrome.bottomInset - ComposeTokens.PAGE_BOTTOM_GAP,
                    onDismiss = { selectedId = null },
                    onAction = actions.onAction,
                    onCopy = actions.onCopy,
                )
            }
        }
    }
}

private fun rangeTargetOf(screen: String): String? = when (screen) {
    "race" -> "race"
    "bootstrap" -> "bootstrap"
    "subscriptionStats" -> "subscriptionStats"
    "hitRanking" -> "hitRanking"
    else -> null
}

private val RANGE_ORDER = listOf("today", "sevenDays", "all")

@Composable
private fun RangeSection(
    state: LogSubpageUiState,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onSelect: (String) -> Unit,
) {
    ComposeSectionHeader(
        title = state.strings["timeRange"] ?: "",
        colors = colors,
        textScale = textScale,
        styles = styles,
    )
    Box(Modifier.padding(horizontal = 16.dp)) {
        ComposeChipRow(colors = colors) {
            for (id in RANGE_ORDER) {
                ComposeFilterPill(
                    label = state.rangeLabels[id] ?: id,
                    selected = state.selectedRange == id,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onClick = { onSelect(id) },
                    raisedColor = colors.card,
                )
            }
        }
    }
}

@Composable
private fun SectionWithOneRow(
    title: String,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    content: @Composable () -> Unit,
) {
    ComposeSectionHeader(title = title, colors = colors, textScale = textScale, styles = styles)
    Box(Modifier.padding(horizontal = 16.dp)) {
        ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
            ComposeListRow(
                title = "",
                colors = colors,
                textScale = textScale,
                styles = styles,
                topRadius = topRadius,
                bottomRadius = bottomRadius,
                separatorVisible = separatorVisible,
                onPressedChange = onPressedChange,
                titleContent = { content() },
            )
        }
    }
}

@Composable
internal fun ErrorRow(
    title: String,
    subtitle: String,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    SectionWithOneRow(title = title, colors = colors, textScale = textScale, styles = styles) {
        Column(Modifier.fillMaxWidth()) {
            ComposeText(
                text = subtitle,
                style = styles.body(textScale, colors.onSurfaceVariant),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun LoadingSection(
    label: String,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    ComposePageLoading(
        label = label,
        colors = colors,
        textScale = textScale,
        styles = styles,
        modifier = Modifier.padding(vertical = 32.dp),
    )
}

@Composable
private fun CacheSections(
    state: LogSubpageUiState,
    entries: List<CacheEntryData>,
    query: String,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onSelect: (String) -> Unit,
) {
    val strings = state.strings
    if (state.status == "error") {
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            ComposeText(
                text = state.errorText ?: "",
                style = styles.supporting(textScale, colors.onSurfaceVariant).copy(textAlign = TextAlign.Center),
            )
        }
        return
    }
    val hasQuery = query.trim().isNotEmpty()
    if (entries.isEmpty()) {
        CacheEmptyState(
            label = strings[if (hasQuery) "noMatchLabel" else "emptyLabel"] ?: "",
            description = if (hasQuery) {
                (strings["noMatchDescription"] ?: "").replace("{query}", query.trim().lowercase())
            } else {
                strings["emptyDescription"] ?: ""
            },
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        return
    }
    ComposeSectionHeader(
        title = strings["liveCache"] ?: "",
        colors = colors,
        textScale = textScale,
        styles = styles,
        actions = {
            val count = strings["entryCount"] ?: "{count}"
            ComposeText(
                text = count.replace("{count}", entries.size.toString()),
                style = styles.supporting(textScale, colors.onSurfaceVariant),
                maxLines = 1,
            )
        },
    )
    Box(Modifier.padding(horizontal = 16.dp)) {
        ComposeCardList(count = entries.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
            val entry = entries[index]
            val ttlColor = if (entry.expiring) colors.warning else colors.success
            ComposeListRow(
                title = entry.domain,
                colors = colors,
                textScale = textScale,
                styles = styles,
                topRadius = topRadius,
                bottomRadius = bottomRadius,
                separatorVisible = separatorVisible,
                leadingGlyph = ComposeGlyphs.DATABASE,
                onClick = { onSelect(entry.id) },
                onPressedChange = onPressedChange,
                titleMaxLines = 1,
                titleContent = {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ComposeText(
                            text = entry.domain,
                            modifier = Modifier.weight(1f),
                            style = styles.rowTitle(textScale, colors.onSurface),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        ComposeTonalChip(
                            label = entry.typeName,
                            color = colors.card,
                            foregroundColor = colors.onSurfaceVariant,
                            textScale = textScale,
                            styles = styles,
                        )
                    }
                },
                subtitleContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        ComposeText(
                            text = entry.rowSubtitle,
                            style = styles.supporting(textScale, colors.onSurfaceVariant),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        ComposeText(
                            text = entry.rowLastHit,
                            style = styles.supporting(textScale, colors.onSurfaceVariant),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ComposeText(
                            text = entry.trailingTtl,
                            style = styles.caption(textScale, ttlColor),
                            maxLines = 1,
                        )
                        TablerIcon(
                            glyph = ComposeGlyphs.CHEVRON_RIGHT,
                            size = 18f,
                            color = colors.onSurfaceVariant,
                            styles = styles,
                        )
                    }
                },
            )
        }
    }
    val footer = strings["footerCount"] ?: ""
    ComposeSectionNote(
        text = footer.replace("{count}", entries.size.toString()),
        colors = colors,
        textScale = textScale,
        styles = styles,
        glyph = ComposeGlyphs.INFO_CIRCLE,
        accent = colors.primary,
    )
}

@Composable
private fun CacheEmptyState(
    label: String,
    description: String,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    ComposeNullStatus(
        label = label,
        description = description,
        colors = colors,
        textScale = textScale,
        styles = styles,
        illustration = ComposeEmptyIllustration.DNS,
    )
}

@Composable
private fun CacheDockedSearch(
    state: LogSubpageUiState,
    query: String,
    onQueryChange: (String) -> Unit,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
) {
    val systemBottom = (state.chrome.bottomInset - ComposeTokens.PAGE_BOTTOM_GAP).coerceAtLeast(0f)
    Box(
        modifier
            .fillMaxWidth()
            .padding(
                start = 16.dp,
                end = 16.dp,
                bottom = (systemBottom + 16f).dp,
            ),
    ) {
        ComposeFloatingBarSurface(colors = colors, modifier = Modifier.fillMaxWidth()) {
            ComposeSearchField(
                value = query,
                hint = state.searchHint,
                clearTooltip = state.clearSearchTooltip,
                colors = colors,
                textScale = textScale,
                styles = styles,
                onValueChange = onQueryChange,
                height = 48f,
            )
        }
    }
}

@Composable
private fun CacheDetailSheet(
    state: LogSubpageUiState,
    entry: CacheEntryData,
    strings: Map<String, String>,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    bottomInset: Float,
    onDismiss: () -> Unit,
    onAction: (String, Map<String, Any?>) -> Unit,
    onCopy: (String, String) -> Unit,
) {
    val statusColor = if (entry.expiring) colors.warning else colors.success
    ComposeSheet(
        onDismiss = onDismiss,
        colors = colors,
        textScale = textScale,
        styles = styles,
        title = strings["detailTitle"] ?: "",
        topInset = state.chrome.topInset,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = (bottomInset.coerceAtLeast(0f) + 16f).dp),
        ) {
            Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 0.dp)) {
                ComposeCard(
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                    padding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ComposeIconBadge(
                                glyph = ComposeGlyphs.DATABASE,
                                color = statusColor.copy(alpha = 0.14f),
                                foregroundColor = statusColor,
                                styles = styles,
                            )
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val title = if (entry.host.isEmpty()) "—" else entry.host
                                ComposeText(
                                    text = title,
                                    style = styles.cardTitle(textScale, colors.onSurface),
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            ComposeTonalChip(
                                label = entry.statusLabel,
                                color = statusColor.copy(alpha = 0.14f),
                                foregroundColor = statusColor,
                                textScale = textScale,
                                styles = styles,
                            )
                            ComposeTonalChip(
                                label = entry.typeName,
                                color = colors.block,
                                foregroundColor = colors.onSurfaceVariant,
                                textScale = textScale,
                                styles = styles,
                            )
                            ComposeTonalChip(
                                label = entry.hitTimes,
                                color = colors.block,
                                foregroundColor = colors.onSurfaceVariant,
                                textScale = textScale,
                                styles = styles,
                            )
                        }
                    }
                }
            }

            Box(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 0.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickAction(
                        glyph = ComposeGlyphs.COPY,
                        label = entry.copyLabel,
                        color = colors.primary,
                        enabled = entry.copyEnabled,
                        onClick = { onCopy(entry.host, entry.copyLabel) },
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        modifier = Modifier.weight(1f),
                    )
                    QuickAction(
                        glyph = ComposeGlyphs.BAN,
                        label = entry.blockLabel,
                        color = colors.error,
                        enabled = entry.blockEnabled,
                        onClick = { onAction("addLogRule", mapOf("host" to entry.host, "kind" to "block")) },
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        modifier = Modifier.weight(1f),
                    )
                    QuickAction(
                        glyph = ComposeGlyphs.CIRCLE_CHECK,
                        label = entry.allowLabel,
                        color = colors.success,
                        enabled = entry.allowEnabled,
                        onClick = { onAction("addLogRule", mapOf("host" to entry.host, "kind" to "allow")) },
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            ComposeSectionBlock(
                title = strings["infoTitle"],
                colors = colors,
                textScale = textScale,
                styles = styles,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                ComposeCard(
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                    padding = PaddingValues(vertical = 6.dp),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        InfoRow(strings["recordType"] ?: "", entry.typeName, colors, textScale, styles, true)
                        InfoRow(strings["remainingTtl"] ?: "", entry.remainingTtlText, colors, textScale, styles, false)
                        InfoRow(strings["originalTtl"] ?: "", entry.originalTtlText, colors, textScale, styles, false)
                        InfoRow(strings["expiry"] ?: "", entry.expiryText, colors, textScale, styles, true)
                        InfoRow(strings["hitCount"] ?: "", entry.hitCountText, colors, textScale, styles, true)
                        InfoRow(strings["lastHit"] ?: "", entry.lastHitText, colors, textScale, styles, !entry.lastHitText.isEmpty())
                        InfoRow(strings["responseSize"] ?: "", entry.responseSizeText, colors, textScale, styles, true)
                    }
                }
            }

            if (state.showAgent && entry.host.isNotEmpty()) {
                ComposeSectionBlock(
                    title = strings["aiAnalysis"],
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    ComposeCard(
                        colors = colors,
                        modifier = Modifier.fillMaxWidth(),
                        padding = PaddingValues(start = 14.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
                        onClick = { onAction("openAgentAnalysis", mapOf("targetKind" to "domain", "domain" to entry.host)) },
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ComposeIconBadge(
                                glyph = ComposeGlyphs.SPARKLES,
                                color = colors.primaryContainer,
                                foregroundColor = colors.onPrimaryContainer,
                                styles = styles,
                                size = 38f,
                                glyphSize = 20f,
                            )
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                ComposeText(
                                    text = strings["analyzeDomain"] ?: "",
                                    style = styles.rowTitle(textScale, colors.onSurface),
                                )
                                ComposeText(
                                    text = strings["analyzeBody"] ?: "",
                                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                                )
                            }
                            TablerIcon(
                                glyph = ComposeGlyphs.CHEVRON_RIGHT,
                                size = 18f,
                                color = colors.onSurfaceVariant,
                                styles = styles,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    tabular: Boolean,
) {
    ComposeKeyValueRow(
        label = label,
        value = value,
        colors = colors,
        textScale = textScale,
        styles = styles,
        tabular = tabular,
    )
}

@Composable
private fun QuickAction(
    glyph: Int,
    label: String,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    colors: com.haoze.diting.composeshared.ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
) {
    val tint = if (enabled) color else colors.onSurfaceVariant
    Box(modifier.graphicsLayer { alpha = if (enabled) 1f else 0.55f }) {
        ComposeCard(
            colors = colors,
            modifier = Modifier.fillMaxWidth(),
            padding = PaddingValues(horizontal = 6.dp, vertical = 14.dp),
            onClick = if (enabled) onClick else null,
        ) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ComposeIconBadge(
                    glyph = glyph,
                    color = tint.copy(alpha = 0.14f),
                    foregroundColor = tint,
                    styles = styles,
                    size = 40f,
                    glyphSize = 20f,
                )
                ComposeText(
                    text = label,
                    style = styles.body(textScale, colors.onSurface, strong = true),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun filterCacheEntries(entries: List<CacheEntryData>, query: String): List<CacheEntryData> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return entries
    return entries.filter { it.domain.lowercase().contains(q) }
}
