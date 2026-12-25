package com.haoze.diting.configtransfer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeIconBadge
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton

/** 备份分组（`BackupGroup`）的 key 与标题映射。 */
internal object ConfigTransferGroups {
    const val PROVIDERS = "providers"
    const val BOOTSTRAP = "bootstrap"
    const val CACHE = "cache"
    const val OUTBOUND = "outbound"
    const val SUBSCRIPTIONS = "subscriptions"
    const val DOMAIN_RULES = "domainRules"
    const val REWRITE_DOMAIN = "rewriteDomain"
    const val REWRITE_CNAME = "rewriteCname"
    const val ADDRESS_RULES = "addressRules"
    const val EXCLUDED = "excluded"
    const val BLOCKED = "blocked"
    const val ALLOWLIST = "allowlist"
    const val HTTP_INSPECTION = "httpInspection"
    const val APPEARANCE = "appearance"
    const val SYSTEM = "system"

    val allKeys: List<String> = listOf(
        PROVIDERS,
        BOOTSTRAP,
        CACHE,
        OUTBOUND,
        SUBSCRIPTIONS,
        DOMAIN_RULES,
        REWRITE_DOMAIN,
        REWRITE_CNAME,
        ADDRESS_RULES,
        EXCLUDED,
        BLOCKED,
        ALLOWLIST,
        HTTP_INSPECTION,
        APPEARANCE,
        SYSTEM,
    )

    fun title(key: String, strings: ConfigTransferStrings): String = when (key) {
        PROVIDERS -> strings.groupProviders
        BOOTSTRAP -> strings.groupBootstrap
        CACHE -> strings.groupCache
        OUTBOUND -> strings.groupOutbound
        SUBSCRIPTIONS -> strings.groupSubscriptions
        DOMAIN_RULES -> strings.groupDomainRules
        REWRITE_DOMAIN -> strings.groupRewriteDomain
        REWRITE_CNAME -> strings.groupRewriteCname
        ADDRESS_RULES -> strings.groupAddressRules
        EXCLUDED -> strings.groupExcluded
        BLOCKED -> strings.groupBlocked
        ALLOWLIST -> strings.groupAllowlist
        HTTP_INSPECTION -> strings.groupHttpInspection
        APPEARANCE -> strings.groupAppearance
        else -> strings.groupSystem
    }
}

internal data class ConfigTransferMainActions(
    val onBack: () -> Unit,
    val onOpenIo: () -> Unit,
    val onOpenAuto: () -> Unit,
    val onOpenHistory: () -> Unit,
    val onOpenWebdav: () -> Unit,
)

internal data class ConfigTransferIoActions(
    val onBack: () -> Unit,
    val onToggleGroup: (String) -> Unit,
    val onToggleAll: () -> Unit,
    val onExport: (Set<String>) -> Unit,
    val onImport: () -> Unit,
)

@Composable
internal fun ConfigTransferMainScreen(
    state: ConfigTransferUiState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ConfigTransferMainActions,
) {
    val strings = state.strings
    val textScale = state.textScale
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(top = state.listTopPadding.dp),
        ) {
            Box(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) {
                ComposeCardList(count = 4, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    when (index) {
                        0 -> MainEntryRow(
                            glyph = ComposeGlyphs.FILE_IMPORT,
                            title = strings.titleIo,
                            subtitle = null,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            onClick = actions.onOpenIo,
                        )
                        1 -> MainEntryRow(
                            glyph = ComposeGlyphs.CLOUD_UPLOAD,
                            title = strings.titleAuto,
                            subtitle = state.state.mainAutoSubtitle,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            onClick = actions.onOpenAuto,
                        )
                        2 -> MainEntryRow(
                            glyph = ComposeGlyphs.HISTORY,
                            title = strings.titleHistory,
                            subtitle = state.state.mainHistorySubtitle,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            onClick = actions.onOpenHistory,
                        )
                        else -> MainEntryRow(
                            glyph = ComposeGlyphs.CLOUD_NETWORK,
                            title = strings.titleWebdav,
                            subtitle = null,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            onClick = actions.onOpenWebdav,
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = strings.titleMain,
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

@Composable
private fun MainEntryRow(
    glyph: Int,
    title: String,
    subtitle: String?,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    ComposeListRow(
        title = title,
        subtitle = subtitle,
        colors = colors,
        textScale = textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        onPressedChange = onPressedChange,
        onClick = onClick,
        leadingContent = {
            ComposeIconBadge(
                glyph = glyph,
                color = colors.card,
                foregroundColor = colors.primary,
                styles = styles,
                size = 36f,
                glyphSize = 20f,
            )
        },
        leadingSlotWidth = 36f,
        trailing = {
            TablerIcon(
                glyph = ComposeGlyphs.CHEVRON_RIGHT,
                size = 20f,
                color = colors.onSurfaceVariant,
                styles = styles,
            )
        },
    )
}

private data class IoSection(
    val title: String,
    val keys: List<String>,
    val selectable: Boolean,
)

@Composable
internal fun ConfigTransferIoScreen(
    state: ConfigTransferUiState,
    selectedGroups: Set<String>,
    busy: String?,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ConfigTransferIoActions,
) {
    val strings = state.strings
    val textScale = state.textScale
    val scroll = rememberScrollState()
    val allSelected = selectedGroups.size == ConfigTransferGroups.allKeys.size
    val noneSelected = selectedGroups.isEmpty()
    val sections = listOf(
        IoSection(
            title = strings.ioSectionAppConfig,
            keys = listOf(
                ConfigTransferGroups.PROVIDERS,
                ConfigTransferGroups.BOOTSTRAP,
                ConfigTransferGroups.CACHE,
                ConfigTransferGroups.OUTBOUND,
            ),
            selectable = true,
        ),
        IoSection(
            title = strings.ioSectionRules,
            keys = listOf(
                ConfigTransferGroups.SUBSCRIPTIONS,
                ConfigTransferGroups.DOMAIN_RULES,
                ConfigTransferGroups.REWRITE_DOMAIN,
                ConfigTransferGroups.REWRITE_CNAME,
                ConfigTransferGroups.ADDRESS_RULES,
            ),
            selectable = false,
        ),
        IoSection(
            title = strings.ioSectionAppControl,
            keys = listOf(
                ConfigTransferGroups.EXCLUDED,
                ConfigTransferGroups.BLOCKED,
                ConfigTransferGroups.ALLOWLIST,
                ConfigTransferGroups.HTTP_INSPECTION,
            ),
            selectable = false,
        ),
        IoSection(
            title = strings.ioSectionPersonal,
            keys = listOf(
                ConfigTransferGroups.APPEARANCE,
                ConfigTransferGroups.SYSTEM,
            ),
            selectable = false,
        ),
    )
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(top = state.listTopPadding.dp),
        ) {
            for (section in sections) {
                ComposeSectionHeader(
                    title = section.title,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    actions = {
                        if (section.selectable) {
                            TonalIconButton(
                                glyph = if (allSelected) {
                                    ComposeGlyphs.DESELECT
                                } else {
                                    ComposeGlyphs.SELECT_ALL
                                },
                                iconSize = ComposeTokens.TONAL_BUTTON_SECTION_ICON,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                tooltip = if (allSelected) {
                                    strings.ioDeselectAll
                                } else {
                                    strings.ioSelectAll
                                },
                                onClick = actions.onToggleAll,
                                buttonSize = ComposeTokens.TONAL_BUTTON_SECTION,
                            )
                        }
                    },
                )
                ComposeSectionCard {
                    ComposeCardList(count = section.keys.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        val key = section.keys[index]
                        val selected = key in selectedGroups
                        ComposeListRow(
                            title = ConfigTransferGroups.title(key, strings),
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            leadingGlyph = if (selected) {
                                ComposeGlyphs.CIRCLE_CHECK
                            } else {
                                ComposeGlyphs.LIST_DETAILS
                            },
                            onClick = { actions.onToggleGroup(key) },
                            trailing = if (selected) {
                                {
                                    TablerIcon(
                                        glyph = ComposeGlyphs.CHECK,
                                        size = 24f,
                                        color = colors.primary,
                                        styles = styles,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
            ComposeSectionHeader(
                title = strings.ioSectionImportExport,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    if (index == 0) {
                        ComposeListRow(
                            title = strings.ioExport,
                            subtitle = if (noneSelected) {
                                strings.ioExportHintNone
                            } else {
                                strings.ioExportHintTemplate.replace(
                                    "{count}",
                                    selectedGroups.size.toString(),
                                )
                            },
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            leadingGlyph = ComposeGlyphs.FILE_EXPORT,
                            onClick = if (noneSelected || busy != null) {
                                null
                            } else {
                                { actions.onExport(selectedGroups) }
                            },
                        )
                    } else {
                        ComposeListRow(
                            title = strings.ioImport,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            leadingGlyph = ComposeGlyphs.FILE_IMPORT,
                            onClick = if (busy != null) null else actions.onImport,
                        )
                    }
                }
            }
            if (busy != null) {
                BusyRow(label = busy, colors = colors, textScale = textScale, styles = styles)
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = strings.titleIo,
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

/** 页面底部「加载中 + 进行中文案」提示行（IO 与自动备份共用）。 */
@Composable
internal fun BusyRow(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 12.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ComposeCircleLoading(color = colors.primary, size = 16f)
        ComposeText(
            text = label,
            modifier = Modifier.weight(1f),
            style = styles.supporting(textScale, colors.onSurfaceVariant),
        )
    }
}

