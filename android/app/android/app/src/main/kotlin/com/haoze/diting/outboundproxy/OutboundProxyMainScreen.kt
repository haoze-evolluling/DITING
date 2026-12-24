package com.haoze.diting.outboundproxy

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeFormRow
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRowContainer
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeMinIconButton
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposePopupPlacement
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSectionNote
import com.haoze.diting.composeshared.ComposeSecretTextFieldRow
import com.haoze.diting.composeshared.ComposeSwitch
import com.haoze.diting.composeshared.ComposeTextFieldRow
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ComposeTonalButton
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.proxy.ProxyConfig
import com.haoze.diting.proxy.ProxyProtocol
import com.haoze.diting.proxy.ProxyScope
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType

internal data class OutboundProxyMainActions(
    val onBack: () -> Unit,
    val onHostChange: (String) -> Unit,
    val onPortChange: (String) -> Unit,
    val onUsernameChange: (String) -> Unit,
    val onPasswordChange: (String) -> Unit,
    val onToggle: (Boolean) -> Unit,
    val onPickApp: () -> Unit,
    val onScopeChange: (ProxyScope) -> Unit,
    val onProtocolChange: (ProxyProtocol) -> Unit,
    val onOpenTargets: () -> Unit,
    val onSave: () -> Unit,
    val onReset: () -> Unit,
    val onHostHelper: () -> Unit,
)

@Composable
internal fun OutboundProxyMainScreen(
    state: OutboundProxyUiState,
    config: ProxyConfig,
    appLabel: String,
    host: String,
    port: String,
    username: String,
    password: String,
    saving: Boolean,
    validation: String?,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: OutboundProxyMainActions,
) {
    val strings = state.strings
    val textScale = state.textScale
    val scrollState = rememberScrollState()
    val statusLabel = statusLabel(strings, config)
    val statusColor = statusColor(colors, config)
    val footer = statusNote(strings, colors, config)
    val targetCount = config.effectiveTargets().size

    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = state.listTopPadding.dp),
        ) {
            ComposeSectionHeader(
                title = strings.sectionProxy,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            Box(Modifier.padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
                val rows = if (config.scope == ProxyScope.APPS) 4 else 3
                ComposeCardList(count = rows, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    when (index) {
                        0 -> ToggleRow(
                            state = state,
                            config = config,
                            statusLabel = statusLabel,
                            statusColor = statusColor,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            colors = colors,
                            styles = styles,
                            saving = saving,
                            onPressedChange = onPressedChange,
                            onToggle = actions.onToggle,
                        )
                        1 -> NavRow(
                            glyph = ComposeGlyphs.APPS,
                            title = strings.app,
                            subtitle = if (config.proxyAppPackage.isEmpty()) strings.noApp else appLabel,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            colors = colors,
                            styles = styles,
                            textScale = textScale,
                            onPressedChange = onPressedChange,
                            onClick = actions.onPickApp,
                        )
                        2 -> OptionsRow(
                            glyph = ComposeGlyphs.FILTER,
                            title = strings.scopeTitle,
                            valueLabel = if (config.scope == ProxyScope.APPS) strings.scopeApps else strings.scopeAll,
                            options = listOf(
                                ProxyScope.APPS to strings.scopeApps,
                                ProxyScope.ALL to strings.scopeAll,
                            ),
                            current = config.scope,
                            enabled = !saving,
                            onSelected = actions.onScopeChange,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            colors = colors,
                            styles = styles,
                            textScale = textScale,
                            onPressedChange = onPressedChange,
                        )
                        else -> NavRow(
                            glyph = ComposeGlyphs.LIST_DETAILS,
                            title = strings.targets,
                            subtitle = if (targetCount == 0) {
                                strings.targetsEmpty
                            } else {
                                strings.targetsCount.replace("{count}", targetCount.toString())
                            },
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            colors = colors,
                            styles = styles,
                            textScale = textScale,
                            onPressedChange = onPressedChange,
                            onClick = actions.onOpenTargets,
                        )
                    }
                }
            }
            if (footer != null) {
                ComposeSectionNote(
                    text = footer.first,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    glyph = footer.second,
                    accent = footer.third,
                )
            }

            ComposeSectionHeader(
                title = strings.proxyServerSection,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            Box(Modifier.padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
                ComposeCardList(count = 5, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    when (index) {
                        0 -> OptionsRow(
                            glyph = null,
                            title = strings.protocol,
                            valueLabel = config.protocol.label,
                            options = ProxyProtocol.entries.map { it to it.label },
                            current = config.protocol,
                            enabled = !saving,
                            onSelected = actions.onProtocolChange,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            colors = colors,
                            styles = styles,
                            textScale = textScale,
                            onPressedChange = onPressedChange,
                        )
                        1 -> FieldRow(
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            colors = colors,
                            onPressedChange = onPressedChange,
                        ) {
                            ComposeTextFieldRow(
                                title = strings.hostLabel,
                                value = host,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                onValueChange = actions.onHostChange,
                                hint = "127.0.0.1",
                                titleTrailing = {
                                    ComposeMinIconButton(
                                        glyph = ComposeGlyphs.ALERT_CIRCLE,
                                        tooltip = strings.hostHelper,
                                        colors = colors,
                                        styles = styles,
                                        textScale = textScale,
                                        onClick = actions.onHostHelper,
                                    )
                                },
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Next,
                                machineText = true,
                            )
                        }
                        2 -> FieldRow(
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            colors = colors,
                            onPressedChange = onPressedChange,
                        ) {
                            ComposeTextFieldRow(
                                title = strings.port,
                                value = port,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                onValueChange = actions.onPortChange,
                                hint = "7890",
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next,
                                machineText = true,
                                maxLength = 5,
                                digitsOnly = true,
                            )
                        }
                        3 -> FieldRow(
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            colors = colors,
                            onPressedChange = onPressedChange,
                        ) {
                            ComposeTextFieldRow(
                                title = strings.username,
                                value = username,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                onValueChange = actions.onUsernameChange,
                                imeAction = ImeAction.Next,
                                machineText = true,
                            )
                        }
                        else -> FieldRow(
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            colors = colors,
                            onPressedChange = onPressedChange,
                        ) {
                            ComposeSecretTextFieldRow(
                                title = strings.password,
                                value = password,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                onValueChange = actions.onPasswordChange,
                                showTooltip = strings.showPassword,
                                hideTooltip = strings.hidePassword,
                                imeAction = ImeAction.Done,
                                onDone = actions.onSave,
                            )
                        }
                    }
                }
            }
            if (validation != null) {
                ComposeSectionNote(
                    text = validation,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    glyph = ComposeGlyphs.ALERT_CIRCLE,
                    accent = colors.error,
                )
            }
            Box(
                Modifier.padding(
                    start = ComposeTokens.LIST_CONTENT_PADDING_H.dp,
                    top = 16.dp,
                    end = ComposeTokens.LIST_CONTENT_PADDING_H.dp,
                ),
            ) {
                ComposeTonalButton(
                    label = strings.save,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onClick = if (saving) null else actions.onSave,
                    modifier = Modifier.fillMaxWidth(),
                )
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
            showBack = state.showBack,
            onBack = actions.onBack,
            actions = {
                ComposePopupMenuBox(
                    items = listOf(
                        ComposeMenuItem(
                            label = strings.resetMenu,
                            glyph = ComposeGlyphs.RESTORE,
                            danger = true,
                            onPressed = if (saving) null else actions.onReset,
                        ),
                    ),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                ) { open ->
                    TonalIconButton(
                        glyph = ComposeGlyphs.DOTS,
                        iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        tooltip = null,
                        onClick = open,
                        enabled = !saving,
                    )
                }
            },
        )
    }
}

@Composable
private fun ToggleRow(
    state: OutboundProxyUiState,
    config: ProxyConfig,
    statusLabel: String,
    statusColor: androidx.compose.ui.graphics.Color,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    saving: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val textScale = state.textScale
    val rowHeight = ComposeTokens.twoLineRowHeight(textScale)
    ComposeListRowContainer(
        colors = colors,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        density = density.density,
        onPressedChange = onPressedChange,
        onClick = if (saving) null else { { onToggle(!config.enabled) } },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = rowHeight.dp)
                .padding(
                    start = ComposeTokens.LIST_CONTENT_PADDING_H.dp,
                    end = 8.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(ComposeTokens.LIST_LEADING_SLOT_WIDTH.dp),
                contentAlignment = Alignment.Center,
            ) {
                TablerIcon(
                    glyph = ComposeGlyphs.ROUTE,
                    size = ComposeTokens.LIST_ROW_ICON_SIZE,
                    color = colors.onSurfaceVariant,
                    styles = styles,
                )
            }
            Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            Column(Modifier.weight(1f)) {
                ComposeText(
                    text = state.strings.enable,
                    style = styles.rowTitle(textScale, colors.onSurface),
                    maxLines = 1,
                    lineHeight = ComposeTokens.ROW_TITLE_LEADING * textScale,
                )
                ComposeText(
                    text = statusLabel,
                    style = styles.supporting(textScale, statusColor),
                    maxLines = 1,
                    lineHeight = ComposeTokens.SUPPORTING_LEADING * textScale,
                )
            }
            Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            ComposeSwitch(
                value = config.enabled,
                colors = colors,
                onChanged = if (saving) null else onToggle,
            )
        }
    }
}

@Composable
private fun NavRow(
    glyph: Int,
    title: String,
    subtitle: String,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    onPressedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val density = LocalDensity.current
    val rowHeight = ComposeTokens.twoLineRowHeight(textScale)
    ComposeListRowContainer(
        colors = colors,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        density = density.density,
        onPressedChange = onPressedChange,
        onClick = onClick,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = rowHeight.dp)
                .padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(ComposeTokens.LIST_LEADING_SLOT_WIDTH.dp),
                contentAlignment = Alignment.Center,
            ) {
                TablerIcon(
                    glyph = glyph,
                    size = ComposeTokens.LIST_ROW_ICON_SIZE,
                    color = colors.onSurfaceVariant,
                    styles = styles,
                )
            }
            Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            Column(Modifier.weight(1f)) {
                ComposeText(
                    text = title,
                    style = styles.rowTitle(textScale, colors.onSurface),
                    maxLines = 1,
                    lineHeight = ComposeTokens.ROW_TITLE_LEADING * textScale,
                )
                ComposeText(
                    text = subtitle,
                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                    maxLines = 1,
                    lineHeight = ComposeTokens.SUPPORTING_LEADING * textScale,
                )
            }
        }
    }
}

@Composable
private fun <T> OptionsRow(
    glyph: Int?,
    title: String,
    valueLabel: String,
    options: List<Pair<T, String>>,
    current: T,
    enabled: Boolean,
    onSelected: (T) -> Unit,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    onPressedChange: (Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val rowHeight = ComposeTokens.rowHeight(textScale)
    val menuItems = options.map { (value, label) ->
        ComposeMenuItem(
            label = label,
            checked = value == current,
            onPressed = { onSelected(value) },
        )
    }
    ComposeListRowContainer(
        colors = colors,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        density = density.density,
        onPressedChange = onPressedChange,
        onClick = null,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = rowHeight.dp)
                .padding(
                    start = ComposeTokens.LIST_CONTENT_PADDING_H.dp,
                    end = 8.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (glyph != null) {
                Box(
                    Modifier.width(ComposeTokens.LIST_LEADING_SLOT_WIDTH.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    TablerIcon(
                        glyph = glyph,
                        size = ComposeTokens.LIST_ROW_ICON_SIZE,
                        color = colors.onSurfaceVariant,
                        styles = styles,
                    )
                }
                Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            }
            ComposeText(
                text = title,
                modifier = Modifier.weight(1f),
                style = styles.rowTitle(textScale, colors.onSurface),
                maxLines = 2,
            )
            Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            ComposePopupMenuBox(
                items = menuItems,
                colors = colors,
                textScale = textScale,
                styles = styles,
                placement = ComposePopupPlacement.OVER_ANCHOR_END,
            ) { open ->
                OptionValueButton(
                    label = valueLabel,
                    enabled = enabled,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onClick = open,
                )
            }
        }
    }
}

@Composable
private fun OptionValueButton(
    label: String,
    enabled: Boolean,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onClick: () -> Unit,
) {
    val density = LocalDensity.current
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val foreground = colors.onSurfaceVariant
    Row(
        Modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = foreground, bounded = true),
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ComposeText(
            text = label,
            modifier = Modifier.widthIn(max = 160.dp),
            style = styles.rowTitle(textScale, foreground).copy(textAlign = TextAlign.End),
            maxLines = 1,
        )
        TablerIcon(
            glyph = ComposeGlyphs.SELECTOR,
            size = 18f,
            color = foreground,
            styles = styles,
        )
    }
}

@Composable
private fun FieldRow(
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    colors: ComposeColors,
    onPressedChange: (Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    ComposeFormRow(
        colors = colors,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        onPressedChange = onPressedChange,
    ) {
        content()
    }
}

internal fun statusLabel(strings: OutboundProxyUiState.Strings, config: ProxyConfig): String {
    if (!config.enabled) return strings.statusOff
    return when (config.status) {
        "connecting" -> strings.statusConnecting
        "ready" -> strings.statusReady
        "error" -> if (config.statusMessage.isEmpty()) strings.statusFailed else config.statusMessage
        else -> strings.statusOff
    }
}

internal fun statusColor(colors: ComposeColors, config: ProxyConfig): androidx.compose.ui.graphics.Color {
    if (!config.enabled) return colors.onSurfaceVariant
    return when (config.status) {
        "ready" -> colors.success
        "error" -> colors.error
        "connecting" -> colors.primary
        else -> colors.onSurfaceVariant
    }
}

private fun statusNote(
    strings: OutboundProxyUiState.Strings,
    colors: ComposeColors,
    config: ProxyConfig,
): Triple<String, Int, androidx.compose.ui.graphics.Color>? {
    if (!config.enabled) return null
    return when (config.status) {
        "error" -> Triple(strings.footerError, ComposeGlyphs.ALERT_CIRCLE, colors.error)
        "ready" -> Triple(strings.footerReady, ComposeGlyphs.CIRCLE_CHECK, colors.success)
        "connecting" -> Triple(strings.footerConnecting, ComposeGlyphs.CLOCK, colors.primary)
        else -> null
    }
}
