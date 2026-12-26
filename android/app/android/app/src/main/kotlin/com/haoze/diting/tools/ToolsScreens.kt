package com.haoze.diting.tools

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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeChipRow
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeListRowContainer
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTonalButton
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.rootpages.RootPageScaffold
import com.haoze.diting.rootpages.RootScrollColumn
import com.haoze.diting.rootpages.arrObj
import com.haoze.diting.rootpages.bool
import com.haoze.diting.rootpages.float
import com.haoze.diting.rootpages.int
import com.haoze.diting.rootpages.obj
import com.haoze.diting.rootpages.optStr
import com.haoze.diting.rootpages.str
import com.haoze.diting.rootpages.strings

@Composable
internal fun ToolsScreen(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: ToolsActions,
    modifier: Modifier = Modifier,
) {
    val screen = payload.str("screen", "main")
    val title = payload.str("title", payload.strings()["titleMain"] ?: "")
    RootPageScaffold(
        chrome = chrome,
        title = title,
        styles = styles,
        modifier = modifier,
        onBack = actions.onBack,
        actions = {
            if (screen == "main") {
                TonalIconButton(
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.REFRESH,
                    iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                    colors = chrome.colors,
                    textScale = chrome.textScale,
                    styles = styles,
                    tooltip = null,
                    onClick = { actions.onAction("refreshInfo", emptyMap()) },
                )
            }
        },
    ) {
        when (screen) {
            "speedTest" -> SpeedTestContent(chrome, payload, styles, actions)
            "ping" -> PingContent(chrome, payload, styles, actions)
            "dnsLookup" -> DnsLookupContent(chrome, payload, styles, actions)
            "traceroute" -> TracerouteContent(chrome, payload, styles, actions)
            "dnsLeak" -> DnsLeakContent(chrome, payload, styles, actions)
            "captivePortal" -> CaptiveContent(chrome, payload, styles, actions)
            else -> ToolsMainContent(chrome, payload, styles, actions)
        }
    }
}

@Composable
private fun ToolsMainContent(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: ToolsActions,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    val strings = payload.strings()
    val overview = payload.obj("overview")
    val sections = payload.arrObj("sections")
    RootScrollColumn(chrome) {
        ComposeSectionHeader(
            title = strings["toolOverviewTitle"] ?: "",
            colors = colors,
            textScale = textScale,
            styles = styles,
        )
        Box(Modifier.padding(horizontal = 16.dp)) {
            ComposeCard(
                colors = colors,
                modifier = Modifier.fillMaxWidth(),
                padding = PaddingValues(start = 0.dp, top = 6.dp, end = 0.dp, bottom = 10.dp),
            ) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToolStatStrip(
                        stats = listOf(
                            ToolStat(
                                label = strings["toolActiveInterface"] ?: "",
                                value = overview.str("interfaceValue"),
                                color = if (overview.bool("interfaceWarning")) colors.warning else colors.success,
                            ),
                            ToolStat(
                                label = strings["toolLocalAddress"] ?: "",
                                value = overview.str("addressValue"),
                            ),
                            ToolStat(
                                label = strings["toolDnsServers"] ?: "",
                                value = overview.str("dnsValue"),
                                unit = overview.optStr("dnsUnit"),
                            ),
                        ),
                        chrome = chrome,
                        styles = styles,
                    )
                    Box(Modifier.padding(horizontal = 12.dp)) {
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
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            TablerIcon(
                                glyph = com.haoze.diting.composeshared.ComposeGlyphs.INFO_CIRCLE,
                                size = 14f,
                                color = colors.onSurfaceVariant,
                                styles = styles,
                            )
                            ComposeText(
                                text = overview.str("probeText"),
                                style = styles.supporting(textScale, colors.onSurfaceVariant),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
        for (section in sections) {
            ComposeSectionHeader(
                title = section.str("title"),
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            val items = section.arrObj("items")
            ToolListItems(count = items.size, chrome = chrome, styles = styles) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                val item = items[index]
                val targetScreen = item.optStr("screen")
                val route = item.optStr("route")
                ToolEntryRow(
                    glyph = item.int("glyph"),
                    title = item.str("title"),
                    subtitle = item.optStr("subtitle"),
                    chrome = chrome,
                    styles = styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    onPressedChange = onPressedChange,
                    onClick = {
                        if (targetScreen != null) actions.onOpenScreen(targetScreen)
                        else if (route != null) actions.onRoute(route)
                    },
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ToolEntryRow(
    glyph: Int,
    title: String,
    subtitle: String?,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val colors = chrome.colors
    val density = LocalDensity.current.density
    val badgeShape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    ComposeListRow(
        title = title,
        subtitle = subtitle,
        colors = colors,
        textScale = chrome.textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        onPressedChange = onPressedChange,
        onClick = onClick,
        leadingSlotWidth = 36f,
        leadingContent = {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(badgeShape)
                    .background(colors.block),
                contentAlignment = Alignment.Center,
            ) {
                TablerIcon(glyph = glyph, size = 20f, color = colors.primary, styles = styles)
            }
        },
        trailing = {
            TablerIcon(
                glyph = com.haoze.diting.composeshared.ComposeGlyphs.CHEVRON_RIGHT,
                size = 20f,
                color = colors.onSurfaceVariant,
                styles = styles,
            )
        },
    )
}

@Composable
internal fun ToolInputRow(
    value: String,
    hint: String,
    glyph: Int,
    enabled: Boolean,
    chrome: ComposePageChrome,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onValueChange: (String) -> Unit,
    onSubmit: (() -> Unit)?,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    ComposeListRowContainer(
        density = LocalDensity.current.density,
        colors = chrome.colors,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        onPressedChange = onPressedChange,
    ) {
        ToolInputField(
            value = value,
            hint = hint,
            glyph = glyph,
            enabled = enabled,
            chrome = chrome,
            styles = styles,
            onValueChange = onValueChange,
            onSubmit = onSubmit,
            keyboardType = keyboardType,
        )
    }
}

@Composable
private fun PingContent(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: ToolsActions,
) {
    val colors = chrome.colors
    val strings = payload.strings()
    var target by remember { mutableStateOf("") }
    var count by remember { mutableStateOf(4) }
    var localBusy by remember { mutableStateOf(false) }
    val busy = localBusy || payload.bool("busy")
    LaunchedEffect(payload) { if (!payload.bool("busy")) localBusy = false }
    val result = payload["result"] as? Map<*, *>
    val hostError = payload.optStr("hostError")
    val showEmpty = result == null && !busy && hostError == null
    fun run() {
        localBusy = true
        actions.onAction("runPing", mapOf("target" to target, "count" to count))
    }
    RootScrollColumn(chrome) {
        ComposeSectionHeader(strings["toolPingSettings"] ?: "", colors, chrome.textScale, styles)
        ToolListItems(count = 3, chrome = chrome, styles = styles) { index, top, bottom, sep, onPressed ->
            when (index) {
                0 -> ToolInputRow(
                    value = target,
                    hint = strings["toolInputHostOrIp"] ?: "",
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.TARGET,
                    enabled = !busy,
                    chrome = chrome,
                    styles = styles,
                    topRadius = top,
                    bottomRadius = bottom,
                    separatorVisible = sep,
                    onPressedChange = onPressed,
                    onValueChange = { target = it },
                    onSubmit = { run() },
                )
                1 -> ToolOptionsRow(
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.SEND,
                    title = strings["toolPingCount"] ?: "",
                    currentLabel = if (count == 10) strings["toolPingCount10"] ?: "" else strings["toolPingCount4"] ?: "",
                    options = listOf("4" to (strings["toolPingCount4"] ?: ""), "10" to (strings["toolPingCount10"] ?: "")),
                    enabled = !busy,
                    chrome = chrome,
                    styles = styles,
                    topRadius = top,
                    bottomRadius = bottom,
                    separatorVisible = sep,
                    onPressedChange = onPressed,
                    onSelect = { count = it.toIntOrNull() ?: 4 },
                )
                else -> ToolViaTunnelRow(
                    title = strings["toolViaTunnel"] ?: "",
                    value = payload.bool("viaTunnel"),
                    enabled = !busy,
                    chrome = chrome,
                    styles = styles,
                    topRadius = top,
                    bottomRadius = bottom,
                    separatorVisible = sep,
                    onPressedChange = onPressed,
                    onChanged = { next ->
                        actions.onAction("setFlag", mapOf("key" to payload.str("viaTunnelKey"), "value" to next))
                    },
                )
            }
        }
        ToolRunButton(
            glyph = com.haoze.diting.composeshared.ComposeGlyphs.SEND,
            label = strings["toolStartPing"] ?: "",
            runningLabel = strings["toolPinging"] ?: "",
            running = busy,
            enabled = true,
            chrome = chrome,
            styles = styles,
            onPressed = { run() },
        )
        ToolNote(hostError, colors.error, com.haoze.diting.composeshared.ComposeGlyphs.ALERT_CIRCLE, chrome, styles)
        if (showEmpty) {
            ToolFormSection(strings["toolPingResults"] ?: "", chrome, styles) {
                ToolEmptyBody(
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.TOPOLOGY_STAR,
                    title = strings["toolNotRunTitle"] ?: "",
                    body = strings["toolPingEmpty"] ?: "",
                    chrome = chrome,
                    styles = styles,
                )
            }
        }
        if (result != null) {
            val r = com.haoze.diting.rootpages.asMapOf(result)
            ToolFormSection(strings["toolPingResults"] ?: "", chrome, styles) {
                Column(Modifier.fillMaxWidth()) {
                    ToolStatStrip(
                        stats = listOf(
                            ToolStat(
                                label = strings["toolPacketLoss"] ?: "",
                                value = r.str("lossText"),
                                unit = "%",
                                color = if (r.bool("lossZero")) colors.success else colors.warning,
                            ),
                            ToolStat(
                                label = strings["toolAvgLatency"] ?: "",
                                value = r.str("avgText"),
                                unit = r.optStr("avgUnit"),
                            ),
                            ToolStat(
                                label = strings["toolJitter"] ?: "",
                                value = r.str("jitterText"),
                                unit = r.optStr("jitterUnit"),
                            ),
                        ),
                        chrome = chrome,
                        styles = styles,
                    )
                    ToolKeyValue(strings["toolTarget"] ?: "", r.str("target"), chrome, styles, true)
                    ToolKeyValue(strings["toolResolvedAddress"] ?: "", r.str("resolvedAddress"), chrome, styles, true)
                    ToolKeyValue(strings["toolAddressFamily"] ?: "", r.str("addressFamily"), chrome, styles)
                    ToolKeyValue(strings["toolSentReceived"] ?: "", r.str("sentReceived"), chrome, styles, true)
                    ToolKeyValue(strings["toolMinAvgMax"] ?: "", r.str("minAvgMax"), chrome, styles, true)
                }
            }
            if (!r.bool("success")) {
                ToolNote(r.optStr("message") ?: strings["toolPingFailed"], colors.error, com.haoze.diting.composeshared.ComposeGlyphs.ALERT_CIRCLE, chrome, styles)
            }
            if (r.bool("measuredWithFallback")) {
                ToolNote(strings["toolTcpFallback"], colors.warning, com.haoze.diting.composeshared.ComposeGlyphs.ALERT_TRIANGLE, chrome, styles)
            }
            val replies = r.arrObj("replies")
            if (replies.isNotEmpty()) {
                ComposeSectionHeader(strings["toolPingReplies"] ?: "", colors, chrome.textScale, styles)
                ToolListItems(count = replies.size, chrome = chrome, styles = styles) { index, top, bottom, sep, onPressed ->
                    val reply = replies[index]
                    val ok = reply.bool("ok")
                    ComposeListRow(
                        title = reply.str("title"),
                        colors = colors,
                        textScale = chrome.textScale,
                        styles = styles,
                        topRadius = top,
                        bottomRadius = bottom,
                        separatorVisible = sep,
                        onPressedChange = onPressed,
                        leadingGlyph = if (ok) com.haoze.diting.composeshared.ComposeGlyphs.CIRCLE_CHECK else com.haoze.diting.composeshared.ComposeGlyphs.ALERT_CIRCLE,
                        leadingColor = if (ok) colors.success else colors.error,
                        trailing = {
                            ComposeText(
                                text = reply.str("trailing"),
                                style = styles.body(chrome.textScale, if (ok) colors.onSurface else colors.error).copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                maxLines = 1,
                            )
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DnsLookupContent(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: ToolsActions,
) {
    val colors = chrome.colors
    val strings = payload.strings()
    var domain by remember { mutableStateOf("") }
    var ipv4 by remember { mutableStateOf(true) }
    var serverMode by remember { mutableStateOf("system") }
    var server by remember { mutableStateOf("") }
    var localBusy by remember { mutableStateOf(false) }
    val busy = localBusy || payload.bool("busy")
    val viaTunnel = payload.bool("viaTunnel")
    LaunchedEffect(payload) { if (!payload.bool("busy")) localBusy = false }
    val result = payload["result"] as? Map<*, *>
    val hostError = payload.optStr("hostError")
    val showEmpty = result == null && !busy && hostError == null
    fun run() {
        localBusy = true
        actions.onAction(
            "runDnsLookup",
            mapOf("domain" to domain, "ipv4" to ipv4, "serverMode" to serverMode, "server" to server),
        )
    }
    val serverLabel = if (viaTunnel) strings["toolTunnelEngine"] ?: "" else if (serverMode == "custom") server.trim() else strings["toolDnsSystem"] ?: ""
    RootScrollColumn(chrome) {
        ComposeSectionHeader(strings["toolDnsSettings"] ?: "", colors, chrome.textScale, styles)
        val rowCount = if (viaTunnel) 3 else if (serverMode == "custom") 5 else 4
        ToolListItems(count = rowCount, chrome = chrome, styles = styles) { index, top, bottom, sep, onPressed ->
            var i = index
            if (i == 0) {
                ToolInputRow(
                    value = domain,
                    hint = strings["toolInputDomain"] ?: "",
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.LANGUAGE,
                    enabled = !busy,
                    chrome = chrome,
                    styles = styles,
                    topRadius = top,
                    bottomRadius = bottom,
                    separatorVisible = sep,
                    onPressedChange = onPressed,
                    onValueChange = { domain = it },
                    onSubmit = { run() },
                )
            } else if (i == 1) {
                ToolOptionsRow(
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.SERVER_2,
                    title = strings["toolRecordType"] ?: "",
                    currentLabel = if (ipv4) "A (IPv4)" else "AAAA (IPv6)",
                    options = listOf("true" to "A (IPv4)", "false" to "AAAA (IPv6)"),
                    enabled = !busy,
                    chrome = chrome,
                    styles = styles,
                    topRadius = top,
                    bottomRadius = bottom,
                    separatorVisible = sep,
                    onPressedChange = onPressed,
                    onSelect = { ipv4 = it == "true" },
                )
            } else if (!viaTunnel && i == 2) {
                ToolOptionsRow(
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.SERVER_2,
                    title = strings["toolDnsServers"] ?: "",
                    currentLabel = if (serverMode == "custom") strings["toolDnsCustom"] ?: "" else strings["toolDnsSystem"] ?: "",
                    options = listOf("system" to (strings["toolDnsSystem"] ?: ""), "custom" to (strings["toolDnsCustom"] ?: "")),
                    enabled = !busy,
                    chrome = chrome,
                    styles = styles,
                    topRadius = top,
                    bottomRadius = bottom,
                    separatorVisible = sep,
                    onPressedChange = onPressed,
                    onSelect = { serverMode = it },
                )
            } else if (!viaTunnel && serverMode == "custom" && i == 3) {
                ToolInputRow(
                    value = server,
                    hint = strings["toolCustomDnsHint"] ?: "",
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.SERVER_2,
                    enabled = !busy,
                    chrome = chrome,
                    styles = styles,
                    topRadius = top,
                    bottomRadius = bottom,
                    separatorVisible = sep,
                    onPressedChange = onPressed,
                    onValueChange = { server = it },
                    onSubmit = { run() },
                )
            } else {
                ToolViaTunnelRow(
                    title = strings["toolViaTunnel"] ?: "",
                    value = viaTunnel,
                    enabled = !busy,
                    chrome = chrome,
                    styles = styles,
                    topRadius = top,
                    bottomRadius = bottom,
                    separatorVisible = sep,
                    onPressedChange = onPressed,
                    onChanged = { next ->
                        actions.onAction("setFlag", mapOf("key" to payload.str("viaTunnelKey"), "value" to next))
                    },
                )
            }
        }
        ToolRunButton(
            glyph = com.haoze.diting.composeshared.ComposeGlyphs.SEARCH,
            label = strings["toolStartQuery"] ?: "",
            runningLabel = strings["toolQuerying"] ?: "",
            running = busy,
            enabled = true,
            chrome = chrome,
            styles = styles,
            onPressed = { run() },
        )
        ToolNote(hostError, colors.error, com.haoze.diting.composeshared.ComposeGlyphs.ALERT_CIRCLE, chrome, styles)
        if (showEmpty) {
            ToolFormSection(strings["toolDnsResults"] ?: "", chrome, styles) {
                ToolEmptyBody(
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.SERVER_2,
                    title = strings["toolNotRunTitle"] ?: "",
                    body = strings["toolDnsEmpty"] ?: "",
                    chrome = chrome,
                    styles = styles,
                )
            }
        }
        if (result != null) {
            val r = com.haoze.diting.rootpages.asMapOf(result)
            ToolFormSection(strings["toolDnsResults"] ?: "", chrome, styles) {
                Column(Modifier.fillMaxWidth()) {
                    ToolStatStrip(
                        stats = listOf(
                            ToolStat(strings["toolElapsed"] ?: "", r.str("elapsedText"), "ms"),
                            ToolStat(strings["toolAnswerCount"] ?: "", r.str("answerCount")),
                            ToolStat(
                                strings["toolAnswerSource"] ?: "",
                                r.str("source"),
                                color = if (r.bool("sourceFailed")) colors.error else null,
                            ),
                        ),
                        chrome = chrome,
                        styles = styles,
                    )
                    ToolKeyValue(strings["toolQueryDomain"] ?: "", r.str("domain"), chrome, styles, true)
                    ToolKeyValue(strings["toolRecordType"] ?: "", r.str("recordTypeLabel"), chrome, styles)
                    ToolKeyValue(strings["toolDnsServers"] ?: "", serverLabel, chrome, styles, true)
                }
            }
            val error = r.optStr("error")
            ToolNote(error, colors.error, com.haoze.diting.composeshared.ComposeGlyphs.ALERT_CIRCLE, chrome, styles)
            val answers = r.arrObj("answers")
            if (answers.isNotEmpty()) {
                ComposeSectionHeader(strings["toolDnsAnswers"] ?: "", colors, chrome.textScale, styles)
                ToolListItems(count = answers.size, chrome = chrome, styles = styles) { index, top, bottom, sep, onPressed ->
                    val answer = answers[index]
                    ComposeListRow(
                        title = answer.str("value"),
                        subtitle = answer.str("meta"),
                        colors = colors,
                        textScale = chrome.textScale,
                        styles = styles,
                        topRadius = top,
                        bottomRadius = bottom,
                        separatorVisible = sep,
                        onPressedChange = onPressed,
                        leadingGlyph = com.haoze.diting.composeshared.ComposeGlyphs.SERVER_2,
                        leadingIconSize = 20f,
                        titleColor = colors.onSurface,
                    )
                }
            } else if (error == null) {
                ToolNote(strings["toolDnsNoAnswers"], colors.warning, com.haoze.diting.composeshared.ComposeGlyphs.ALERT_TRIANGLE, chrome, styles)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

