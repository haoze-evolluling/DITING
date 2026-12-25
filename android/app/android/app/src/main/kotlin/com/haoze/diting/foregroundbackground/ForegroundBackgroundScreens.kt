package com.haoze.diting.foregroundbackground

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.vpn.Ipv6Mode

internal data class ForegroundMainActions(
    val onBack: () -> Unit,
    val onToggleAutoStartOnBoot: (Boolean) -> Unit,
    val onToggleAutoStartOnLaunch: (Boolean) -> Unit,
    val onToggleVpnWatchdog: (Boolean) -> Unit,
    val onToggleBypassLan: (Boolean) -> Unit,
    val onToggleHideFromRecents: (Boolean) -> Unit,
    val onOpenIpv6: () -> Unit,
    val onOpenRouteInclude: () -> Unit,
    val onOpenRouteExclude: () -> Unit,
    val onRequestIgnoreBattery: () -> Unit,
)

internal data class ForegroundIpv6Actions(
    val onBack: () -> Unit,
    val onSelect: (Ipv6Mode) -> Unit,
)

internal data class ForegroundRouteActions(
    val onBack: () -> Unit,
    val onAdd: () -> Unit,
    val onDelete: (String) -> Unit,
)

internal fun ipv6ModeLabel(strings: ForegroundBackgroundUiState.Strings, mode: Ipv6Mode): String =
    when (mode) {
        Ipv6Mode.IPV4 -> strings.ipv6ModeIpv4
        Ipv6Mode.AUTO -> strings.ipv6ModeAuto
        Ipv6Mode.IPV6 -> strings.ipv6ModeIpv6
    }

@Composable
internal fun ForegroundBackgroundMainScreen(
    state: ForegroundBackgroundUiState,
    settings: ForegroundBehaviorState,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ForegroundMainActions,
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
            ComposeSectionHeader(
                title = strings.startupSection,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                ComposeCardList(count = 3, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    when (index) {
                        0 -> ComposeSwitchRow(
                            title = strings.bootAutoStartTitle,
                            value = settings.autoStartOnBoot,
                            onChanged = actions.onToggleAutoStartOnBoot,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            leadingGlyph = ComposeGlyphs.POWER,
                            contentPaddingEnd = 8f,
                        )
                        1 -> ComposeSwitchRow(
                            title = strings.autoStartTitle,
                            value = settings.autoStartOnLaunch,
                            onChanged = actions.onToggleAutoStartOnLaunch,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            leadingGlyph = ComposeGlyphs.ROTATE_CLOCKWISE,
                            contentPaddingEnd = 8f,
                        )
                        else -> ComposeSwitchRow(
                            title = strings.vpnWatchdogTitle,
                            value = settings.vpnWatchdog,
                            onChanged = actions.onToggleVpnWatchdog,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            leadingGlyph = ComposeGlyphs.SHIELD_LOCK,
                            contentPaddingEnd = 8f,
                        )
                    }
                }
            }
            if (settings.tunnelMode) {
                ComposeSectionHeader(
                    title = strings.routingSection,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = 4, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        when (index) {
                            0 -> ComposeSwitchRow(
                                title = strings.bypassLan,
                                value = settings.bypassLan,
                                onChanged = actions.onToggleBypassLan,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                                leadingGlyph = ComposeGlyphs.DEVICES,
                                contentPaddingEnd = 8f,
                            )
                            1 -> MainNavRow(
                                title = strings.ipv6ModeTitle,
                                subtitle = ipv6ModeLabel(strings, settings.ipv6Mode),
                                glyph = ComposeGlyphs.LINK,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                                onClick = actions.onOpenIpv6,
                            )
                            2 -> MainNavRow(
                                title = strings.routeIncludeTitle,
                                subtitle = if (settings.routeAddress.isEmpty()) {
                                    strings.routeIncludeAll
                                } else {
                                    strings.routeCidrCount(settings.routeAddress.size)
                                },
                                glyph = ComposeGlyphs.ROUTE,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                                onClick = actions.onOpenRouteInclude,
                            )
                            else -> MainNavRow(
                                title = strings.routeExcludeTitle,
                                subtitle = if (settings.routeExcludeAddress.isEmpty()) {
                                    strings.routeIncludeAll
                                } else {
                                    strings.routeCidrCount(settings.routeExcludeAddress.size)
                                },
                                glyph = ComposeGlyphs.ROUTE_OFF,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                                onClick = actions.onOpenRouteExclude,
                            )
                        }
                    }
                }
            }
            ComposeSectionHeader(
                title = strings.backgroundPermissionsSection,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    if (index == 0) {
                        ComposeSwitchRow(
                            title = strings.hideFromRecents,
                            value = settings.hideFromRecents,
                            onChanged = actions.onToggleHideFromRecents,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            leadingGlyph = ComposeGlyphs.EYE_OFF,
                            contentPaddingEnd = 8f,
                        )
                    } else {
                        MainNavRow(
                            title = strings.ignoreBattery,
                            subtitle = null,
                            glyph = ComposeGlyphs.BATTERY,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            onClick = actions.onRequestIgnoreBattery,
                        )
                    }
                }
            }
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
        )
    }
}

@Composable
private fun MainNavRow(
    title: String,
    subtitle: String?,
    glyph: Int,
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
        leadingGlyph = glyph,
        onPressedChange = onPressedChange,
        onClick = onClick,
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

@Composable
internal fun ForegroundBackgroundIpv6Screen(
    state: ForegroundBackgroundUiState,
    selected: Ipv6Mode,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ForegroundIpv6Actions,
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
            ComposeSectionHeader(
                title = strings.ipv6ModeSection,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    var openMenu by remember { mutableStateOf<(() -> Unit)?>(null) }
                    val items = Ipv6Mode.entries.map { mode ->
                        ComposeMenuItem(
                            label = ipv6ModeLabel(strings, mode),
                            checked = mode == selected,
                            onPressed = { actions.onSelect(mode) },
                        )
                    }
                    ComposeListRow(
                        title = strings.ipv6ModeTitle,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = ComposeGlyphs.LINK,
                        trailing = {
                            ComposePopupMenuBox(
                                items = items,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                            ) { open ->
                                openMenu = open
                                ComposeOptionValueButton(
                                    label = ipv6ModeLabel(strings, selected),
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                    onClick = open,
                                )
                            }
                        },
                        onClick = { openMenu?.invoke() },
                        onPressedChange = onPressedChange,
                        contentPaddingEnd = 8f,
                    )
                }
            }
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = strings.ipv6ModeTitle,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = state.showBack,
            onBack = actions.onBack,
        )
    }
}

@Composable
internal fun ForegroundBackgroundRouteScreen(
    state: ForegroundBackgroundUiState,
    kind: ForegroundRouteKind,
    routes: List<String>,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ForegroundRouteActions,
) {
    val strings = state.strings
    val textScale = state.textScale
    val title = when (kind) {
        ForegroundRouteKind.INCLUDE -> strings.routeIncludeTitle
        ForegroundRouteKind.EXCLUDE -> strings.routeExcludeTitle
    }
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(top = state.listTopPadding.dp),
        ) {
            ComposeSectionHeader(
                title = title,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                if (routes.isEmpty()) {
                    ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        ComposeListRow(
                            title = strings.routeCidrEmpty,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = ComposeGlyphs.LINK,
                            onClick = actions.onAdd,
                            onPressedChange = onPressedChange,
                        )
                    }
                } else {
                    ComposeCardList(count = routes.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        val route = routes[index]
                        ComposeListRow(
                            title = route,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            titleMaxLines = 1,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = ComposeGlyphs.LINK,
                            trailing = {
                                ComposePlainIconButton(
                                    glyph = ComposeGlyphs.CIRCLE_MINUS,
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                    tooltip = strings.commonDelete,
                                    onClick = { actions.onDelete(route) },
                                    iconSize = 18f,
                                    buttonSize = 32f,
                                    tint = colors.error,
                                )
                            },
                            onPressedChange = onPressedChange,
                        )
                    }
                }
            }
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = title,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = state.showBack,
            onBack = actions.onBack,
            actions = {
                ComposePlainIconButton(
                    glyph = ComposeGlyphs.PLUS,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    tooltip = strings.routeCidrAddTitle,
                    onClick = actions.onAdd,
                    iconSize = 24f,
                    buttonSize = 44f,
                    tint = colors.onSurface,
                )
            },
        )
    }
}

internal enum class ForegroundRouteKind { INCLUDE, EXCLUDE }
