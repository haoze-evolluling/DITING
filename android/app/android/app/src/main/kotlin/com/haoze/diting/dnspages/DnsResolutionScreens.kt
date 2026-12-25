package com.haoze.diting.dnspages

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeOptionValueButton
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTonalChip
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.networkpages.NativeRateLimitApplier
import com.haoze.diting.networkpages.NotificationStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class DnsResolutionActions(
    val onBack: () -> Unit,
    val onOpenMode: (String) -> Unit,
    val onOpenDns64: () -> Unit,
    val onError: (String) -> Unit,
)

private fun glyphOf(mode: ResolutionMode): Int = when (mode) {
    ResolutionMode.SINGLE -> ComposeGlyphs.CLOUD_UPLOAD
    ResolutionMode.SMART -> ComposeGlyphs.SPARKLES
    ResolutionMode.PARALLEL -> ComposeGlyphs.GAUGE
    ResolutionMode.PRIMARY_BACKUP -> ComposeGlyphs.ARROWS_EXCHANGE
}

private fun modeIdOf(mode: ResolutionMode): String = when (mode) {
    ResolutionMode.SINGLE -> "single"
    ResolutionMode.SMART -> "smart"
    ResolutionMode.PARALLEL -> "parallel"
    ResolutionMode.PRIMARY_BACKUP -> "backup"
}

internal fun modeOfId(modeId: String?): ResolutionMode = when (modeId) {
    "smart" -> ResolutionMode.SMART
    "parallel" -> ResolutionMode.PARALLEL
    "backup" -> ResolutionMode.PRIMARY_BACKUP
    else -> ResolutionMode.SINGLE
}

@Composable
internal fun DnsResolutionScreen(
    state: DnsResolutionUiState,
    prefs: DnsPrefs,
    styles: ComposeTextStyles,
    applier: NativeRateLimitApplier?,
    actions: DnsResolutionActions,
) {
    ProvideFontScale(fontScale = 1f) {
        val colors = state.colors
        val textScale = state.textScale
        val strings = state.strings
        val scope = rememberCoroutineScope()
        var revision by remember { mutableIntStateOf(0) }
        val presetEntries = remember(state.presetProviders) {
            state.presetProviders.mapNotNull { preset ->
                val proto = ProviderProtocol.fromStorage(preset.protocol) ?: return@mapNotNull null
                ProviderEntry(preset.id, preset.name, proto, preset.url, preset.host, preset.port)
            }
        }
        val catalog = remember(revision, presetEntries) {
            buildProviderCatalog(presetEntries, prefs.userProvidersRaw())
        }
        val mode = remember(revision) { ResolutionMode.fromStorage(prefs.resolutionModeRaw()) }
        val presetProtocol = remember(revision) { presetProtocolOf(prefs) }
        val selectedId = remember(revision, catalog) { effectiveSelectedId(prefs, catalog) }
        val singleProvider = catalog.firstOrNull { it.id == selectedId }
        val raceCount = remember(revision, catalog, mode) {
            raceProviderIds(prefs, catalog, mode).size
        }

        fun selectPresetProtocol(protocol: ProviderProtocol) {
            if (protocol == presetProtocol) return
            val switchable = presetEntries
                .filter { it.id.startsWith("preset_alidns") || it.id.startsWith("preset_dnspod") }
                .map { it.name }
                .toSet()
            fun remap(id: String) = presetIdForProtocol(id, protocol, presetEntries, switchable)
            fun remapAll(ids: List<String>) = ids.map(::remap).distinct()
            prefs.setSelectedProviderId(remap(prefs.selectedProviderId()))
            prefs.setSmartPredictionProviderIds(remapAll(prefs.smartPredictionProviderIds()))
            prefs.setParallelRaceProviderIds(remapAll(prefs.parallelRaceProviderIds()))
            prefs.setPrimaryBackupProviderIds(remapAll(prefs.primaryBackupProviderIds()))
            prefs.setPresetDnsServiceRaw(protocol.storageValue)
            revision += 1
            if (applier == null) return
            scope.launch {
                val error = withContext(Dispatchers.IO) { applier.applyIfRunning() }
                if (!error.isNullOrEmpty()) actions.onError(error)
            }
        }

        Box(Modifier.fillMaxSize().background(colors.page)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = state.listTopPadding.dp),
            ) {
                ComposeSectionHeader(
                    title = strings.currentSection,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        ComposeListRow(
                            title = strings.modeTitle,
                            leadingGlyph = ComposeGlyphs.ARROWS_SHUFFLE,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            contentPaddingEnd = 8f,
                            trailing = {
                                OptionsValue(
                                    value = mode,
                                    label = state.modeLabel(mode),
                                    options = ResolutionMode.entries.map { option ->
                                        option to state.modeLabel(option)
                                    },
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                    onSelected = { option ->
                                        prefs.setResolutionModeRaw(option.storageValue)
                                        revision += 1
                                    },
                                )
                            },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                ComposeSectionHeader(
                    title = strings.builtinSection,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        ComposeListRow(
                            title = strings.builtinProtocol,
                            leadingGlyph = ComposeGlyphs.SERVER_2,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            contentPaddingEnd = 8f,
                            trailing = {
                                OptionsValue(
                                    value = presetProtocol,
                                    label = presetProtocol.label,
                                    options = ProviderProtocol.entries.map { it to it.label },
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                    onSelected = { option -> selectPresetProtocol(option) },
                                )
                            },
                        )
                    }
                }

                ComposeSectionHeader(
                    title = strings.configSection,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = ResolutionMode.entries.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        val option = ResolutionMode.entries[index]
                        ComposeListRow(
                            title = state.modeLabel(option),
                            leadingGlyph = glyphOf(option),
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            onClick = { actions.onOpenMode(modeIdOf(option)) },
                            trailing = {
                                ComposeText(
                                    text = if (option.isSingle) {
                                        singleProvider?.name ?: strings.notConfigured
                                    } else {
                                        strings.providerCount.replace("{count}", raceCount.toString())
                                    },
                                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
                Spacer(Modifier.height(state.bottomInset.dp))
            }

            ComposeTopBar(
                title = strings.title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = true,
                onBack = actions.onBack,
            )
        }
    }
}

@Composable
private fun <T> OptionsValue(
    value: T,
    label: String,
    options: List<Pair<T, String>>,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onSelected: (T) -> Unit,
) {
    ComposePopupMenuBox(
        items = options.map { (optionValue, text) ->
            ComposeMenuItem(
                label = text,
                checked = optionValue == value,
                onPressed = { onSelected(optionValue) },
            )
        },
        colors = colors,
        textScale = textScale,
        styles = styles,
    ) { open ->
        ComposeOptionValueButton(
            label = label,
            colors = colors,
            textScale = textScale,
            styles = styles,
            onClick = open,
        )
    }
}

@Composable
internal fun DnsResolutionConfigScreen(
    state: DnsResolutionUiState,
    prefs: DnsPrefs,
    styles: ComposeTextStyles,
    modeId: String?,
    applier: NativeRateLimitApplier?,
    actions: DnsResolutionActions,
) {
    ProvideFontScale(fontScale = 1f) {
        val colors = state.colors
        val textScale = state.textScale
        val strings = state.strings
        val scope = rememberCoroutineScope()
        val mode = modeOfId(modeId)
        val single = mode.isSingle
        var revision by remember { mutableIntStateOf(0) }
        var protocolOverride by remember { mutableStateOf<ProviderProtocol?>(null) }
        val presetEntries = remember(state.presetProviders) {
            state.presetProviders.mapNotNull { preset ->
                val proto = ProviderProtocol.fromStorage(preset.protocol) ?: return@mapNotNull null
                ProviderEntry(preset.id, preset.name, proto, preset.url, preset.host, preset.port)
            }
        }
        val catalog = remember(revision, presetEntries) {
            buildProviderCatalog(presetEntries, prefs.userProvidersRaw())
        }
        val presetProtocol = remember(revision) { presetProtocolOf(prefs) }
        val protocol = protocolOverride ?: presetProtocol
        val selectedId = remember(revision, catalog) { effectiveSelectedId(prefs, catalog) }
        val raceIds = remember(revision, catalog, mode) { raceProviderIds(prefs, catalog, mode) }
        val providers = catalog.filter { it.protocol == protocol }
        val selectedCount = if (single) 1 else raceIds.size
        val valid = if (single) {
            providers.any { it.id == selectedId }
        } else {
            selectedCount >= MIN_RACE_PROVIDERS
        }
        val ordered = raceIds.mapNotNull { id ->
            catalog.firstOrNull { it.id == id && it.protocol == protocol }
        }
        val rest = providers.filter { !raceIds.contains(it.id) }
        val orderedIds = ordered.map { it.id }

        fun persistRace(ids: List<String>) {
            if (mode.isSingle) {
                prefs.setParallelRaceProviderIds(ids)
                return
            }
            if (mode == ResolutionMode.PRIMARY_BACKUP) {
                val current = prefs.providerIdsOf(mode)
                val next = current.filter { ids.contains(it) } + ids.filter { !current.contains(it) }
                prefs.setProviderIdsOf(mode, next)
                return
            }
            prefs.setProviderIdsOf(mode, ids)
        }

        fun toggleProvider(provider: ProviderItem) {
            if (single) {
                prefs.setSelectedProviderId(provider.id)
                revision += 1
                return
            }
            val before = raceProviderIds(prefs, catalog, mode)
            if (before.contains(provider.id) && before.size <= MIN_RACE_PROVIDERS) {
                actions.onError(strings.minProviders)
                return
            }
            val next = LinkedHashSet(before)
            if (!next.remove(provider.id)) next.add(provider.id)
            persistRace(next.toList())
            revision += 1
        }

        fun move(visibleIds: List<String>, id: String, delta: Int) {
            val index = visibleIds.indexOf(id)
            val targetIndex = index + delta
            if (index < 0 || targetIndex < 0 || targetIndex >= visibleIds.size) return
            val other = visibleIds[targetIndex]
            val next = raceProviderIds(prefs, catalog, mode).toMutableList()
            val from = next.indexOf(id)
            val to = next.indexOf(other)
            if (from < 0 || to < 0) return
            next[from] = other
            next[to] = id
            persistRace(next)
            revision += 1
        }

        fun selectPresetProtocol(value: ProviderProtocol) {
            if (value == presetProtocolOf(prefs)) return
            val switchable = presetEntries
                .filter { it.id.startsWith("preset_alidns") || it.id.startsWith("preset_dnspod") }
                .map { it.name }
                .toSet()
            fun remap(id: String) = presetIdForProtocol(id, value, presetEntries, switchable)
            fun remapAll(ids: List<String>) = ids.map(::remap).distinct()
            prefs.setSelectedProviderId(remap(prefs.selectedProviderId()))
            prefs.setSmartPredictionProviderIds(remapAll(prefs.smartPredictionProviderIds()))
            prefs.setParallelRaceProviderIds(remapAll(prefs.parallelRaceProviderIds()))
            prefs.setPrimaryBackupProviderIds(remapAll(prefs.primaryBackupProviderIds()))
            prefs.setPresetDnsServiceRaw(value.storageValue)
            revision += 1
            if (applier == null) return
            scope.launch {
                val error = withContext(Dispatchers.IO) { applier.applyIfRunning() }
                if (!error.isNullOrEmpty()) actions.onError(error)
            }
        }

        Box(Modifier.fillMaxSize().background(colors.page)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = state.listTopPadding.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, top = 12.dp, end = 16.dp),
                ) {
                    ComposeCard(
                        colors = colors,
                        padding = PaddingValues(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TablerIcon(
                                glyph = if (single) ComposeGlyphs.CLOUD_UPLOAD else ComposeGlyphs.GAUGE,
                                size = 22f,
                                color = colors.primary,
                                styles = styles,
                            )
                            ComposeText(
                                text = if (single) {
                                    strings.singleHint
                                } else {
                                    strings.raceHint.replace("{count}", selectedCount.toString())
                                },
                                modifier = Modifier.weight(1f),
                                style = styles.supporting(textScale, colors.onSurfaceVariant),
                            )
                            ComposeTonalChip(
                                label = if (valid) strings.ready else strings.pending,
                                color = if (valid) colors.primary else colors.block,
                                foregroundColor = if (valid) {
                                    colors.onPrimary
                                } else {
                                    colors.onSurfaceVariant
                                },
                                textScale = textScale,
                                styles = styles,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                ComposeSectionHeader(
                    title = strings.builtinSection,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        ComposeListRow(
                            title = strings.builtinProtocol,
                            leadingGlyph = ComposeGlyphs.SERVER_2,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            contentPaddingEnd = 8f,
                            trailing = {
                                OptionsValue(
                                    value = protocol,
                                    label = protocol.label,
                                    options = ProviderProtocol.entries.map { it to it.label },
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                    onSelected = { option ->
                                        protocolOverride = option
                                        selectPresetProtocol(option)
                                    },
                                )
                            },
                        )
                    }
                }

                ComposeSectionHeader(
                    title = state.sectionTitle(mode),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    val rows = if (providers.isEmpty()) 1 else providers.size
                    ComposeCardList(count = rows, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        if (providers.isEmpty()) {
                            ComposeListRow(
                                title = strings.noProviders,
                                leadingGlyph = ComposeGlyphs.INFO_CIRCLE,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                            )
                        } else {
                            val provider = (ordered + rest)[index]
                            val checked = if (single) {
                                provider.id == selectedId
                            } else {
                                raceIds.contains(provider.id)
                            }
                            ComposeListRow(
                                title = provider.name,
                                subtitle = provider.address,
                                leadingGlyph = if (checked) {
                                    ComposeGlyphs.CIRCLE_CHECK
                                } else {
                                    ComposeGlyphs.CLOUD_UPLOAD
                                },
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                                onClick = { toggleProvider(provider) },
                                trailing = if (mode == ResolutionMode.PRIMARY_BACKUP &&
                                    raceIds.contains(provider.id)
                                ) {
                                    {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            ComposePlainIconButton(
                                                glyph = ComposeGlyphs.ARROW_UP,
                                                colors = colors,
                                                textScale = textScale,
                                                styles = styles,
                                                tooltip = strings.moveUp,
                                                onClick = { move(orderedIds, provider.id, -1) },
                                                iconSize = 18f,
                                            )
                                            ComposePlainIconButton(
                                                glyph = ComposeGlyphs.ARROW_DOWN,
                                                colors = colors,
                                                textScale = textScale,
                                                styles = styles,
                                                tooltip = strings.moveDown,
                                                onClick = { move(orderedIds, provider.id, 1) },
                                                iconSize = 18f,
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }

                ComposeSectionHeader(
                    title = strings.moduleMore,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        ComposeListRow(
                            title = strings.dns64Title,
                            leadingGlyph = ComposeGlyphs.LINK,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            onClick = actions.onOpenDns64,
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
                Spacer(Modifier.height(state.bottomInset.dp))
            }

            ComposeTopBar(
                title = state.modeLabel(mode),
                colors = colors,
                textScale = textScale,
                styles = styles,
                topInset = state.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = true,
                onBack = actions.onBack,
            )
        }
    }
}

internal const val MIN_RACE_PROVIDERS = 2

internal fun presetProtocolOf(prefs: DnsPrefs): ProviderProtocol =
    when (prefs.presetDnsServiceRaw().uppercase()) {
        "DOT" -> ProviderProtocol.DOT
        "DOH" -> ProviderProtocol.DOH
        else -> ProviderProtocol.DNS
    }

internal fun effectiveSelectedId(prefs: DnsPrefs, catalog: List<ProviderItem>): String {
    val stored = prefs.selectedProviderId()
    if (catalog.any { it.id == stored }) return stored
    return catalog.firstOrNull()?.id ?: stored
}

internal fun raceProviderIds(
    prefs: DnsPrefs,
    catalog: List<ProviderItem>,
    mode: ResolutionMode,
): Set<String> {
    val stored = if (mode.isSingle) {
        prefs.parallelRaceProviderIds()
    } else {
        prefs.providerIdsOf(mode)
    }
    val storedOrDefault = if (stored.isEmpty() && mode.isSingle) {
        listOf("preset_alidns_dns", "preset_dnspod_dns")
    } else {
        stored
    }
    val catalogIds = catalog.map { it.id }.toSet()
    return storedOrDefault.filter { catalogIds.contains(it) }.toSet()
}

/** 供 Activity 构造运行中热应用器（与 Flutter `applyDnsConfigIfRunning` 一致）。 */
internal fun buildApplier(
    context: android.content.Context,
    state: DnsResolutionUiState,
): NativeRateLimitApplier {
    val strings = state.strings
    return NativeRateLimitApplier(
        context = context,
        presetProviders = state.presetProviders,
        presetBootstrap = state.presetBootstrap,
        notificationStrings = NotificationStrings(
            modeSingle = strings.notifModeSingle,
            modeSmart = strings.notifModeSmart,
            modeParallel = strings.notifModeParallel,
            modeBackup = strings.notifModeBackup,
            runningModeTemplate = strings.notifRunningMode,
            runningProviderTemplate = strings.notifRunningProvider,
            stateRunning = strings.stateRunning,
        ),
    )
}
