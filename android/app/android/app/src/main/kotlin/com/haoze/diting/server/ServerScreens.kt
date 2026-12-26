package com.haoze.diting.server

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.rootpages.RootErrorCard
import com.haoze.diting.rootpages.RootPageScaffold
import com.haoze.diting.rootpages.RootScrollColumn
import com.haoze.diting.rootpages.arrObj
import com.haoze.diting.rootpages.asMapOf
import com.haoze.diting.rootpages.bool
import com.haoze.diting.rootpages.float
import com.haoze.diting.rootpages.int
import com.haoze.diting.rootpages.obj
import com.haoze.diting.rootpages.optStr
import com.haoze.diting.rootpages.str
import com.haoze.diting.rootpages.strings

internal data class ServerActions(
    val onBack: () -> Unit,
    val onAction: (String, Map<String, Any?>) -> Unit,
    val onOpenSettings: () -> Unit,
    val onRoute: (String) -> Unit,
)

@Composable
internal fun ServerScreen(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: ServerActions,
    modifier: Modifier = Modifier,
) {
    val screen = payload.str("screen", "home")
    val title = payload.str("title")
    RootPageScaffold(
        chrome = chrome,
        title = title,
        styles = styles,
        modifier = modifier,
        onBack = actions.onBack,
        actions = {
            if (screen == "home") {
                TonalIconButton(
                    glyph = ComposeGlyphs.ARROWS_EXCHANGE,
                    iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                    colors = chrome.colors,
                    textScale = chrome.textScale,
                    styles = styles,
                    tooltip = null,
                    onClick = { actions.onRoute("/mode/select") },
                )
            }
        },
    ) {
        if (screen == "settings") {
            ServerSettingsContent(chrome, payload, styles, actions)
        } else {
            ServerHomeContent(chrome, payload, styles, actions)
        }
    }
}

@Composable
internal fun rememberCardShape(): Shape {
    val density = LocalDensity.current.density
    return remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
}

@Composable
internal fun ServerCard(
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    onClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable () -> Unit,
) {
    val colors = chrome.colors
    val shape = rememberCardShape()
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 10.dp, end = 16.dp)
            .shadow(elevation = 2.dp, shape = shape, clip = false)
            .clip(shape)
            .background(colors.card)
            .then(
                if (onClick == null) Modifier else Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = androidx.compose.material3.ripple(color = colors.onSurface, bounded = true),
                    onClick = onClick,
                ),
            )
            .padding(padding),
    ) {
        content()
    }
}

internal fun toneColor(token: String, colors: ComposeColors): Color = when (token) {
    "primary" -> colors.primary
    "success" -> colors.success
    "warning" -> colors.warning
    "error" -> colors.error
    "muted", "onSurfaceVariant" -> colors.onSurfaceVariant
    else -> colors.onSurfaceVariant
}

@Composable
internal fun ServerCardHeader(
    glyph: Int,
    title: String,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = chrome.colors
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TablerIcon(glyph = glyph, size = 18f, color = colors.onSurfaceVariant, styles = styles)
        ComposeText(
            text = title,
            modifier = Modifier.weight(1f),
            style = styles.rowTitle(chrome.textScale, colors.onSurface),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailing?.invoke()
    }
}

@Composable
internal fun MetaChip(label: String, chrome: ComposePageChrome, styles: ComposeTextStyles) {
    val colors = chrome.colors
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    Box(
        Modifier
            .clip(shape)
            .background(colors.block)
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        ComposeText(
            text = label,
            style = styles.badge(chrome.textScale, colors.onSurfaceVariant),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun StatusPill(
    label: String,
    color: Color,
    alpha: Float,
    foreground: Color,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    glyph: Int? = null,
    glyphSize: Float = 13f,
    horizontal: Float = 8f,
    vertical: Float = 5f,
    tabular: Boolean = false,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    Row(
        Modifier
            .clip(shape)
            .background(color.copy(alpha = alpha))
            .padding(horizontal = horizontal.dp, vertical = vertical.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (glyph != null) {
            TablerIcon(glyph = glyph, size = glyphSize, color = foreground, styles = styles)
        }
        ComposeText(
            text = label,
            style = styles.badge(chrome.textScale, foreground).let {
                if (tabular) it.copy(fontFeatureSettings = "tnum") else it
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerHomeContent(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: ServerActions,
) {
    val colors = chrome.colors
    val strings = payload.strings()
    val loading = payload.bool("loading")
    RootScrollColumn(chrome) {
        if (loading) {
            val error = payload.optStr("error")
            if (error != null) {
                RootErrorCard(
                    message = error,
                    colors = colors,
                    styles = styles,
                    textScale = chrome.textScale,
                    onRetry = { actions.onAction("refresh", emptyMap()) },
                )
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ComposeCircleLoading(color = colors.primary)
                }
            }
        } else {
            val statusError = payload.optStr("statusError")
            val canFallback = payload.bool("canFallback1053")
            val power = payload.obj("power")
            val status = payload.obj("status")
            if (!statusError.isNullOrEmpty()) {
                RootErrorCard(
                    message = statusError,
                    colors = colors,
                    styles = styles,
                    textScale = chrome.textScale,
                    onRetry = {
                        if (canFallback) {
                            actions.onAction("startServer", mapOf("preferRoot" to false))
                        } else if (power.bool("running")) {
                            actions.onAction("stopServer", emptyMap())
                        } else {
                            actions.onAction("startServer", mapOf("preferRoot" to status.bool("root")))
                        }
                    },
                    retryLabel = if (canFallback) strings["serverRetryPort1053"] else null,
                )
            }
            PowerButton(
                power = power,
                chrome = chrome,
                styles = styles,
                onPressed = {
                    if (power.bool("running")) {
                        actions.onAction("stopServer", emptyMap())
                    } else {
                        actions.onAction("startServer", mapOf("preferRoot" to status.bool("root")))
                    }
                },
            )
            ServerStatusOverview(status, strings, chrome, styles, actions)
            ServerQuickActions(payload.arrObj("quickActions"), strings, chrome, styles, actions)
            ServerRequestOverview(payload.arrObj("requestStats"), strings, chrome, styles)
            ServerCacheOverview(payload.obj("cache"), chrome, styles, strings)
            ServerRankingCard(
                glyph = ComposeGlyphs.TARGET,
                title = strings["serverTopDomainsTitle"] ?: "",
                items = payload.obj("topDomains").arrObj("items"),
                emptyText = strings["serverNoRanking"] ?: "",
                emptyBody = strings["serverLast24Hours"] ?: "",
                chrome = chrome,
                styles = styles,
            )
            ServerRankingCard(
                glyph = ComposeGlyphs.DEVICES,
                title = strings["serverTopClientsTitle"] ?: "",
                items = payload.obj("topClients").arrObj("items"),
                emptyText = strings["serverNoRanking"] ?: "",
                emptyBody = strings["serverLast24Hours"] ?: "",
                chrome = chrome,
                styles = styles,
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PowerButton(
    power: Map<String, Any?>,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    onPressed: () -> Unit,
) {
    val colors = chrome.colors
    val running = power.bool("running")
    val busy = power.bool("busy")
    val shape = rememberCardShape()
    val foreground = if (running) colors.onPrimary else colors.primary
    Box(
        Modifier
            .fillMaxWidth()
            .height(176.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size((if (running) 172f else 148f).dp)
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = if (running) 0.10f else 0f)),
            )
            Box(
                Modifier
                    .size((if (running) 148f else 124f).dp)
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = if (running) 0.16f else 0.06f)),
            )
            Box(
                Modifier
                    .size((if (running) 100f else 92f).dp)
                    .shadow(elevation = if (running) 10.dp else 5.dp, shape = CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(if (running) colors.primary else colors.surfaceContainerHigh)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = androidx.compose.material3.ripple(color = foreground, bounded = true),
                        enabled = !busy,
                        onClick = onPressed,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (busy) {
                    ComposeCircleLoading(color = foreground, size = 42f)
                } else {
                    TablerIcon(
                        glyph = if (running) ComposeGlyphs.BOLT_FILLED else ComposeGlyphs.PLAYER_PLAY_FILLED,
                        size = 42f,
                        color = foreground,
                        styles = styles,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerStatusOverview(
    status: Map<String, Any?>,
    strings: Map<String, String>,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    actions: ServerActions,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    ServerCard(chrome, styles, onClick = actions.onOpenSettings) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TablerIcon(glyph = ComposeGlyphs.ACTIVITY, size = 18f, color = colors.onSurfaceVariant, styles = styles)
                ComposeText(
                    text = strings["serverStatusTitle"] ?: "",
                    modifier = Modifier.weight(1f),
                    style = styles.rowTitle(textScale, colors.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                MetaChip(status.str("rootModeText"), chrome, styles)
                if (status.bool("localTakeover")) {
                    MetaChip(status.str("localTakeoverText"), chrome, styles)
                }
                if (status.bool("hasPid")) {
                    MetaChip("PID ${status.str("pid")}", chrome, styles)
                }
                TablerIcon(glyph = ComposeGlyphs.CHEVRON_RIGHT, size = 17f, color = colors.onSurfaceVariant, styles = styles)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        val dot = toneColor(status.str("dotColor"), colors)
                        Box(
                            Modifier
                                .size(9.dp)
                                .clip(RoundedCornerShape(50))
                                .background(dot),
                        )
                        ComposeText(
                            text = status.str("stateText"),
                            style = styles.sectionLabel(
                                textScale,
                                if (status.bool("running")) colors.onSurface else colors.onSurfaceVariant,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    ComposeText(
                        text = status.str("address"),
                        style = styles.supporting(textScale, colors.onSurfaceVariant).copy(
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ComposeText(
                        text = status.optStr("uptimeText") ?: "—",
                        style = styles.metricSmall(textScale, colors.onSurface).copy(
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                    )
                    ComposeText(
                        text = strings["serverUptime"] ?: "",
                        style = styles.caption(textScale, colors.onSurfaceVariant),
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val pills = status.arrObj("pills")
                for (pill in pills) {
                    val tone = pill.str("tone")
                    val color = toneColor(tone, colors)
                    val foreground = if (tone == "muted") colors.onSurfaceVariant else if (tone == "warning") colors.warning else colors.primary
                    StatusPill(
                        label = pill.str("label"),
                        color = color,
                        alpha = if (tone == "primary") 0.11f else if (tone == "warning") 0.12f else 0.08f,
                        foreground = foreground,
                        chrome = chrome,
                        styles = styles,
                        glyph = pill.int("glyph"),
                    )
                }
            }
            ComposeText(
                text = status.str("hint"),
                style = styles.supporting(textScale, colors.onSurfaceVariant),
            )
        }
    }
}

@Composable
private fun ServerQuickActions(
    actionsList: List<Map<String, Any?>>,
    strings: Map<String, String>,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    actions: ServerActions,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    val stacked = textScale >= 1.3f
    ServerCard(chrome, styles) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TablerIcon(glyph = ComposeGlyphs.PUZZLE, size = 18f, color = colors.onSurface, styles = styles)
                ComposeText(
                    text = strings["serverQuickActions"] ?: "",
                    modifier = Modifier.weight(1f),
                    style = styles.rowTitle(textScale, colors.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (item in actionsList) {
                        QuickActionTile(item, false, chrome, styles, actions)
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    for (item in actionsList) {
                        Box(Modifier.weight(1f)) {
                            QuickActionTile(item, true, chrome, styles, actions)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    item: Map<String, Any?>,
    stacked: Boolean,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    actions: ServerActions,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    val shape = rememberCardShape()
    val density = LocalDensity.current.density
    val badgeShape = remember(density) {
        val r = 24f * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    val click = Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = androidx.compose.material3.ripple(color = colors.primary, bounded = true),
        onClick = { actions.onRoute(item.str("route")) },
    )
    if (stacked) {
        Column(
            Modifier
                .clip(shape)
                .then(click)
                .padding(start = 2.dp, top = 6.dp, end = 2.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(badgeShape)
                    .background(colors.primary.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                TablerIcon(glyph = item.int("glyph"), size = 19f, color = colors.primary, styles = styles)
            }
            Spacer(Modifier.height(7.dp))
            ComposeText(
                text = item.str("title"),
                style = styles.sectionLabel(textScale, colors.onSurface),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(1.dp))
            ComposeText(
                text = item.str("subtitle"),
                style = styles.micro(textScale, colors.onSurfaceVariant),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    } else {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .then(click)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(badgeShape)
                    .background(colors.primary.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                TablerIcon(glyph = item.int("glyph"), size = 18f, color = colors.primary, styles = styles)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ComposeText(
                    text = item.str("title"),
                    style = styles.sectionLabel(textScale, colors.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                ComposeText(
                    text = item.str("subtitle"),
                    style = styles.micro(textScale, colors.onSurfaceVariant),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TablerIcon(glyph = ComposeGlyphs.CHEVRON_RIGHT, size = 16f, color = colors.onSurface, styles = styles)
        }
    }
}

