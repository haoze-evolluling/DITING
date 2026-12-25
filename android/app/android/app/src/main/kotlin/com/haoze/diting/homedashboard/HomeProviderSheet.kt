package com.haoze.diting.homedashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCheckbox
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeSearchField
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSectionNote
import com.haoze.diting.composeshared.ComposeSelectionCheck
import com.haoze.diting.composeshared.ComposeSheet
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTonalButton
import com.haoze.diting.composeshared.ComposeTonalChip
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon

/** 解析服务商选择弹层（`ProviderSheet`）。 */
@Composable
internal fun HomeProviderSheet(
    state: HomeDashboardUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onToggle: (String) -> Unit,
    onMinProviders: () -> Unit,
    onOpenRoute: (String) -> Unit,
) {
    val sheet = state.providerSheet
    val strings = sheet.strings
    var query by remember { mutableStateOf("") }
    ComposeSheet(
        onDismiss = onDismiss,
        colors = colors,
        textScale = state.textScale,
        styles = styles,
        title = sheet.title,
        topInset = state.chrome.topInset,
        content = {
            val needle = query.trim().lowercase()
            val visible = if (needle.isEmpty()) {
                sheet.providers
            } else {
                sheet.providers.filter { provider ->
                    provider.name.lowercase().contains(needle) ||
                        provider.address.lowercase().contains(needle) ||
                        provider.protocol.lowercase().contains(needle)
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp),
            ) {
                if (!sheet.single) {
                    RaceSummary(
                        count = sheet.raceIds.size,
                        sheet = sheet,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                    )
                }
                Box(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) {
                    ComposeSearchField(
                        value = query,
                        hint = strings.searchHint,
                        clearTooltip = strings.searchHint,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        onValueChange = { query = it },
                    )
                }
                if (visible.isEmpty()) {
                    Box(Modifier.padding(top = 12.dp)) {
                        ComposeSectionNote(
                            text = if (query.trim().isEmpty()) {
                                strings.noProviders
                            } else {
                                strings.noResults
                            },
                            colors = colors,
                            textScale = state.textScale,
                            styles = styles,
                            glyph = if (query.trim().isEmpty()) {
                                ComposeGlyphs.INFO_CIRCLE
                            } else {
                                ComposeGlyphs.SEARCH
                            },
                        )
                    }
                } else {
                    val protocols = if (sheet.protocols.isEmpty()) {
                        visible.map { it.protocol }.distinct()
                    } else {
                        sheet.protocols
                    }
                    for (protocol in protocols) {
                        val group = visible.filter { it.protocol == protocol }
                        if (group.isEmpty()) continue
                        ProviderSection(
                            title = protocol,
                            providers = group,
                            sheet = sheet,
                            colors = colors,
                            textScale = state.textScale,
                            styles = styles,
                            onSelect = onSelect,
                            onToggle = onToggle,
                            onMinProviders = onMinProviders,
                        )
                    }
                }
                Spacer(Modifier.height(ComposeTokens.PAGE_BOTTOM_GAP.dp))
                ProviderSection(
                    title = strings.actions,
                    providers = emptyList(),
                    sheet = sheet,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    onSelect = onSelect,
                    onToggle = onToggle,
                    onMinProviders = onMinProviders,
                    extraRows = {
                        ComposeListRow(
                            title = strings.manage,
                            colors = colors,
                            textScale = state.textScale,
                            styles = styles,
                            topRadius = ComposeTokens.CORNER_STANDARD,
                            bottomRadius = 0f,
                            separatorVisible = true,
                            leadingGlyph = ComposeGlyphs.SETTINGS,
                            trailing = { ChevronRight(colors, styles) },
                            onClick = {
                                onDismiss()
                                onOpenRoute(sheet.manageRoute)
                            },
                        )
                        ComposeListRow(
                            title = strings.visibility,
                            colors = colors,
                            textScale = state.textScale,
                            styles = styles,
                            topRadius = 0f,
                            bottomRadius = ComposeTokens.CORNER_STANDARD,
                            separatorVisible = false,
                            leadingGlyph = ComposeGlyphs.EYE,
                            trailing = { ChevronRight(colors, styles) },
                            onClick = {
                                onDismiss()
                                onOpenRoute(sheet.visibilityRoute)
                            },
                        )
                    },
                )
                Box(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp)) {
                    ComposeTonalButton(
                        label = strings.done,
                        colors = colors,
                        textScale = state.textScale,
                        styles = styles,
                        glyph = ComposeGlyphs.CHECK,
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    )
}

@Composable
private fun ChevronRight(colors: ComposeColors, styles: ComposeTextStyles) {
    TablerIcon(
        glyph = ComposeGlyphs.CHEVRON_RIGHT,
        size = 18f,
        color = colors.onSurfaceVariant,
        styles = styles,
    )
}

@Composable
private fun RaceSummary(
    count: Int,
    sheet: HomeProviderSheetData,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    val strings = sheet.strings
    val ready = count >= MIN_RACE_PROVIDERS
    Box(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) {
        ComposeCard(
            colors = colors,
            padding = PaddingValues(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TablerIcon(ComposeGlyphs.GAUGE, 22f, colors.primary, styles)
                ComposeText(
                    text = strings.raceHint,
                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                    modifier = Modifier.weight(1f),
                )
                ComposeTonalChip(
                    label = if (ready) strings.ready else strings.pending,
                    color = if (ready) colors.primary else colors.block,
                    foregroundColor = if (ready) colors.onPrimary else colors.onSurfaceVariant,
                    textScale = textScale,
                    styles = styles,
                )
            }
        }
    }
}

private const val MIN_RACE_PROVIDERS = 2

@Composable
private fun ProviderSection(
    title: String,
    providers: List<HomeProviderOption>,
    sheet: HomeProviderSheetData,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onSelect: (String) -> Unit,
    onToggle: (String) -> Unit,
    onMinProviders: () -> Unit,
    extraRows: (@Composable () -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth()) {
        ComposeSectionHeader(
            title = title,
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        Box(Modifier.padding(horizontal = 16.dp)) {
            Column(Modifier.fillMaxWidth()) {
                for ((index, provider) in providers.withIndex()) {
                    val selected = if (sheet.single) {
                        sheet.selectedId == provider.id
                    } else {
                        sheet.raceIds.contains(provider.id)
                    }
                    ComposeListRow(
                        title = provider.name,
                        subtitle = provider.address,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = if (index == 0) ComposeTokens.CORNER_STANDARD else 0f,
                        bottomRadius = if (index == providers.lastIndex) {
                            ComposeTokens.CORNER_STANDARD
                        } else {
                            0f
                        },
                        separatorVisible = index != providers.lastIndex,
                        leadingContent = {
                            ProviderMark(colors = colors, styles = styles)
                        },
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val latency = provider.latency
                                if (!sheet.single && latency != null) {
                                    ComposeText(
                                        text = latency,
                                        style = styles.caption(textScale, colors.onSurfaceVariant),
                                        maxLines = 1,
                                    )
                                }
                                if (sheet.single) {
                                    if (selected) {
                                        ComposeSelectionCheck(
                                            colors = colors,
                                            styles = styles,
                                        )
                                    } else if (latency != null) {
                                        ComposeText(
                                            text = latency,
                                            style = styles.caption(
                                                textScale,
                                                colors.onSurfaceVariant,
                                            ),
                                            maxLines = 1,
                                        )
                                    }
                                } else {
                                    ComposeCheckbox(
                                        checked = selected,
                                        colors = colors,
                                        onChanged = { _ ->
                                            if (!toggleRace(sheet, provider.id, onToggle)) {
                                                onMinProviders()
                                            }
                                        },
                                        isCircle = true,
                                    )
                                }
                            }
                        },
                        onClick = {
                            if (sheet.single) {
                                onSelect(provider.id)
                            } else if (!toggleRace(sheet, provider.id, onToggle)) {
                                onMinProviders()
                            }
                        },
                    )
                }
                extraRows?.invoke()
            }
        }
    }
}

/**
 * 竞速模式勾选：移除时若已选数量将低于下限，交由调用方提示
 * （与 Flutter 侧 `raceProvidersProvider.notifier.toggle` 的返回值一致）。
 */
private fun toggleRace(
    sheet: HomeProviderSheetData,
    id: String,
    onToggle: (String) -> Unit,
): Boolean {
    val removing = sheet.raceIds.contains(id)
    if (removing && sheet.raceIds.size - 1 < MIN_RACE_PROVIDERS) return false
    onToggle(id)
    return true
}

@Composable
private fun ProviderMark(colors: ComposeColors, styles: ComposeTextStyles) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        Modifier
            .size(36.dp)
            .clip(shape)
            .background(colors.block),
        contentAlignment = Alignment.Center,
    ) {
        TablerIcon(
            glyph = ComposeGlyphs.CLOUD_UPLOAD,
            size = 18f,
            color = colors.onSurfaceVariant,
            styles = styles,
        )
    }
}
