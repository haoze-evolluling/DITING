package com.haoze.diting.dnspages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCheckbox
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeReorderableCardList
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale

@Composable
internal fun ProviderVisibilityScreen(
    state: ProviderVisibilityUiState,
    prefs: DnsPrefs,
    styles: ComposeTextStyles,
    onBack: () -> Unit,
) {
    ProvideFontScale(fontScale = 1f) {
        val colors = state.colors
        val textScale = state.textScale
        val strings = state.strings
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
        val visibleProtocols = remember(revision) { prefs.homeVisibleProtocols() }
        val hidden = remember(revision) { prefs.homeHiddenProviderIds() }
        val explicit = remember(revision) { prefs.homeVisibleProviderIds() }
        val order = remember(revision) { prefs.providerDisplayOrderIds() }

        fun isVisible(protocol: ProviderProtocol, provider: ProviderItem): Boolean =
            if (visibleProtocols.contains(protocol.storageValue)) {
                !hidden.contains(provider.id)
            } else {
                explicit.contains(provider.id)
            }

        fun write(
            protocols: Set<String>,
            hiddenIds: Set<String>,
            explicitIds: Set<String>,
        ) {
            prefs.setHomeProviderVisibility(protocols, hiddenIds, explicitIds)
            revision += 1
        }

        fun toggleProvider(protocol: ProviderProtocol, provider: ProviderItem) {
            val protocols = visibleProtocols.toMutableSet()
            val hiddenIds = hidden.toMutableSet()
            val explicitIds = explicit.toMutableSet()
            if (protocols.contains(protocol.storageValue)) {
                if (!hiddenIds.remove(provider.id)) hiddenIds.add(provider.id)
            } else {
                if (!explicitIds.remove(provider.id)) explicitIds.add(provider.id)
            }
            write(protocols, hiddenIds, explicitIds)
        }

        fun setProtocol(protocol: ProviderProtocol, visible: Boolean) {
            val protocols = visibleProtocols.toMutableSet()
            val hiddenIds = hidden.toMutableSet()
            val explicitIds = explicit.toMutableSet()
            val ids = catalog.filter { it.protocol == protocol }.map { it.id }
            if (visible) {
                protocols.add(protocol.storageValue)
                hiddenIds.removeAll(ids.toSet())
            } else {
                protocols.remove(protocol.storageValue)
                explicitIds.removeAll(ids.toSet())
            }
            write(protocols, hiddenIds, explicitIds)
        }

        fun reorder(protocol: ProviderProtocol, oldIndex: Int, newIndex: Int) {
            val ordered = orderedProviders(catalog, order)
            val group = ordered.filter { it.protocol == protocol }
            val next = reorderProviderIds(
                order = ordered.map { it.id },
                groupIds = group.map { it.id },
                oldIndex = oldIndex,
                newIndex = newIndex,
            )
            prefs.setProviderDisplayOrderIds(next)
            revision += 1
        }

        Box(Modifier.fillMaxSize().background(colors.page)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = state.listTopPadding.dp),
            ) {
                for (protocol in ProviderProtocol.entries) {
                    val providers = orderedProviders(catalog, order)
                        .filter { it.protocol == protocol }
                    val selectedCount = providers.count { isVisible(protocol, it) }
                    val protocolVisible = visibleProtocols.contains(protocol.storageValue)
                    val subtitle = when {
                        !protocolVisible -> strings.none
                        selectedCount == providers.size -> strings.allOn
                        else -> strings.count.replace("{count}", selectedCount.toString())
                    }
                    ComposeSectionHeader(
                        title = strings.protocol.replace("{protocol}", protocol.label),
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                    ComposeSectionCard {
                        ComposeReorderableCardList(
                            count = providers.size,
                            colors = colors,
                            styles = styles,
                            onReorder = { oldIndex, newIndex ->
                                reorder(protocol, oldIndex, newIndex)
                            },
                            header = {
                                ComposeListRow(
                                    title = strings.all.replace("{protocol}", protocol.label),
                                    subtitle = subtitle,
                                    leadingGlyph = if (protocolVisible) {
                                        ComposeGlyphs.CIRCLE_CHECK
                                    } else {
                                        ComposeGlyphs.CIRCLE_MINUS
                                    },
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                    topRadius = ComposeTokens.CORNER_STANDARD,
                                    bottomRadius = 0f,
                                    separatorVisible = true,
                                    onClick = { setProtocol(protocol, !protocolVisible) },
                                    trailing = {
                                        ComposeCheckbox(
                                            checked = protocolVisible,
                                            colors = colors,
                                            onChanged = { setProtocol(protocol, !protocolVisible) },
                                            isCircle = false,
                                        )
                                    },
                                )
                            },
                        ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange, dragHandle ->
                            val provider = providers[index]
                            val visible = isVisible(protocol, provider)
                            ComposeListRow(
                                title = provider.name,
                                subtitle = provider.address,
                                leadingGlyph = if (visible) {
                                    ComposeGlyphs.CIRCLE_CHECK
                                } else {
                                    ComposeGlyphs.CIRCLE_MINUS
                                },
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                                onClick = { toggleProvider(protocol, provider) },
                                contentPaddingEnd = 4f,
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ComposeCheckbox(
                                            checked = visible,
                                            colors = colors,
                                            onChanged = { toggleProvider(protocol, provider) },
                                            isCircle = false,
                                        )
                                        dragHandle()
                                    }
                                },
                            )
                        }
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
                onBack = onBack,
            )
        }
    }
}
