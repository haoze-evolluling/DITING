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
internal fun TracerouteContent(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: ToolsActions,
) {
    val colors = chrome.colors
    val strings = payload.strings()
    var target by remember { mutableStateOf("") }
    var maxHops by remember { mutableStateOf(15) }
    var localBusy by remember { mutableStateOf(false) }
    val busy = localBusy || payload.bool("busy")
    LaunchedEffect(payload) { if (!payload.bool("busy")) localBusy = false }
    val result = payload["result"] as? Map<*, *>
    val hostError = payload.optStr("hostError")
    val showEmpty = result == null && !busy && hostError == null
    fun run() {
        localBusy = true
        actions.onAction("runTraceroute", mapOf("target" to target, "maxHops" to maxHops))
    }
    RootScrollColumn(chrome) {
        ComposeSectionHeader(strings["toolTraceSettings"] ?: "", colors, chrome.textScale, styles)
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
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.TOPOLOGY_STAR,
                    title = strings["toolTraceHops"] ?: "",
                    currentLabel = if (maxHops == 30) strings["toolTraceHops30"] ?: "" else strings["toolTraceHops15"] ?: "",
                    options = listOf("15" to (strings["toolTraceHops15"] ?: ""), "30" to (strings["toolTraceHops30"] ?: "")),
                    enabled = !busy,
                    chrome = chrome,
                    styles = styles,
                    topRadius = top,
                    bottomRadius = bottom,
                    separatorVisible = sep,
                    onPressedChange = onPressed,
                    onSelect = { maxHops = it.toIntOrNull() ?: 15 },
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
            glyph = com.haoze.diting.composeshared.ComposeGlyphs.ARROWS_SPLIT,
            label = strings["toolStartTrace"] ?: "",
            runningLabel = strings["toolTracing"] ?: "",
            running = busy,
            enabled = true,
            chrome = chrome,
            styles = styles,
            onPressed = { run() },
        )
        ToolNote(hostError, colors.error, com.haoze.diting.composeshared.ComposeGlyphs.ALERT_CIRCLE, chrome, styles)
        if (showEmpty) {
            ToolFormSection(strings["toolTraceResults"] ?: "", chrome, styles) {
                ToolEmptyBody(
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.ARROWS_SPLIT,
                    title = strings["toolNotRunTitle"] ?: "",
                    body = strings["toolTraceEmpty"] ?: "",
                    chrome = chrome,
                    styles = styles,
                )
            }
        }
        if (result != null) {
            val r = com.haoze.diting.rootpages.asMapOf(result)
            ToolFormSection(strings["toolTraceResults"] ?: "", chrome, styles) {
                Column(Modifier.fillMaxWidth()) {
                    ToolStatStrip(
                        stats = listOf(
                            ToolStat(strings["toolHopCount"] ?: "", r.str("hopCount")),
                            ToolStat(strings["toolResponded"] ?: "", r.str("responded")),
                            ToolStat(
                                strings["toolLastHopLatency"] ?: "",
                                r.str("lastHopText"),
                                r.optStr("lastHopUnit"),
                            ),
                        ),
                        chrome = chrome,
                        styles = styles,
                    )
                    ToolKeyValue(strings["toolTarget"] ?: "", r.str("target"), chrome, styles, true)
                    ToolKeyValue(strings["toolResolvedAddress"] ?: "", r.str("resolvedAddress"), chrome, styles, true)
                }
            }
            ToolNote(r.optStr("error"), colors.error, com.haoze.diting.composeshared.ComposeGlyphs.ALERT_CIRCLE, chrome, styles)
            if (r.bool("cancelled")) {
                ToolNote(strings["toolTraceCancelled"], colors.primary, com.haoze.diting.composeshared.ComposeGlyphs.INFO_CIRCLE, chrome, styles)
            }
            val hops = r.arrObj("hops")
            if (hops.isNotEmpty()) {
                ComposeSectionHeader(strings["toolTraceHops"] ?: "", colors, chrome.textScale, styles)
                ToolListItems(count = hops.size, chrome = chrome, styles = styles) { index, top, bottom, sep, onPressed ->
                    val hop = hops[index]
                    val responded = hop.bool("responded")
                    val reached = hop.bool("reachedTarget")
                    ComposeListRow(
                        title = hop.str("address"),
                        colors = colors,
                        textScale = chrome.textScale,
                        styles = styles,
                        topRadius = top,
                        bottomRadius = bottom,
                        separatorVisible = sep,
                        onPressedChange = onPressed,
                        titleColor = if (responded) { if (reached) colors.success else colors.onSurface } else colors.onSurfaceVariant,
                        leadingSlotWidth = 24f,
                        leadingContent = {
                            ComposeText(
                                text = hop.str("rank"),
                                style = styles.caption(chrome.textScale, colors.onSurfaceVariant).copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                            )
                        },
                        trailing = {
                            ComposeText(
                                text = hop.str("trailing"),
                                style = styles.caption(
                                    chrome.textScale,
                                    if (responded) colors.onSurfaceVariant else colors.warning,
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
internal fun SpeedTestContent(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: ToolsActions,
) {
    val colors = chrome.colors
    val strings = payload.strings()
    var domain by remember(payload.str("screen")) { mutableStateOf(payload.str("domain")) }
    val protocol = payload.str("protocol")
    val protocols = payload.arrObj("protocols")
    val providers = payload.arrObj("providers")
    val running = payload.bool("running")
    val unavailable = payload.bool("unavailable")
    val availableLoading = payload.bool("availableLoading")
    val canRun = payload.bool("canRun")
    val error = payload.optStr("error")
    val showEmpty = payload.bool("showEmpty")
    val results = payload.arrObj("results")
    val protocolLabel = protocols.firstOrNull { it.str("value") == protocol }?.str("label") ?: protocol
    RootScrollColumn(chrome) {
        if (availableLoading) {
            ToolNote(strings["toolSpeedChecking"], colors.primary, com.haoze.diting.composeshared.ComposeGlyphs.INFO_CIRCLE, chrome, styles)
        }
        if (unavailable) {
            ToolNote(strings["toolSpeedUnsupported"], colors.error, com.haoze.diting.composeshared.ComposeGlyphs.ALERT_TRIANGLE, chrome, styles)
        }
        ComposeSectionHeader(strings["toolSpeedSettings"] ?: "", colors, chrome.textScale, styles)
        val providerRows = if (providers.isEmpty()) 1 else providers.size
        ToolListItems(count = 2 + providerRows, chrome = chrome, styles = styles) { index, top, bottom, sep, onPressed ->
            when {
                index == 0 -> ToolInputRow(
                    value = domain,
                    hint = strings["toolSpeedDomainHint"] ?: "",
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.LANGUAGE,
                    enabled = !running && !unavailable,
                    chrome = chrome,
                    styles = styles,
                    topRadius = top,
                    bottomRadius = bottom,
                    separatorVisible = sep,
                    onPressedChange = onPressed,
                    onValueChange = {
                        domain = it
                        actions.onAction("setSpeedDomain", mapOf("value" to it))
                    },
                    onSubmit = { if (canRun) actions.onAction("runSpeedTest", emptyMap()) },
                )
                index == 1 -> ToolOptionsRow(
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.GAUGE,
                    title = strings["obsProtocol"] ?: "",
                    currentLabel = protocolLabel,
                    options = protocols.map { it.str("value") to it.str("label") },
                    enabled = !running,
                    chrome = chrome,
                    styles = styles,
                    topRadius = top,
                    bottomRadius = bottom,
                    separatorVisible = sep,
                    onPressedChange = onPressed,
                    onSelect = { actions.onAction("setSpeedProtocol", mapOf("value" to it)) },
                )
                providers.isEmpty() -> ComposeListRow(
                    title = strings["toolNoProviders"]?.replace("%s", protocolLabel) ?: "",
                    subtitle = strings["toolNoProvidersBody"],
                    colors = colors,
                    textScale = chrome.textScale,
                    styles = styles,
                    topRadius = top,
                    bottomRadius = bottom,
                    separatorVisible = sep,
                    onPressedChange = onPressed,
                    leadingGlyph = com.haoze.diting.composeshared.ComposeGlyphs.INFO_CIRCLE,
                    leadingIconSize = 20f,
                    subtitleMaxLines = 2,
                )
                else -> {
                    val spec = providers[index - 2]
                    ToolCheckboxRow(
                        glyph = com.haoze.diting.composeshared.ComposeGlyphs.CLOUD_UPLOAD,
                        title = spec.str("name"),
                        subtitle = spec.str("endpoint"),
                        checked = spec.bool("checked"),
                        enabled = !running,
                        chrome = chrome,
                        styles = styles,
                        topRadius = top,
                        bottomRadius = bottom,
                        separatorVisible = sep,
                        onPressedChange = onPressed,
                        onToggle = { actions.onAction("toggleProvider", mapOf("id" to spec.str("id"))) },
                    )
                }
            }
        }
        ToolRunButton(
            glyph = com.haoze.diting.composeshared.ComposeGlyphs.GAUGE,
            label = strings["toolTestQueryTime"] ?: "",
            runningLabel = strings["toolSpeedRunning"] ?: "",
            running = running,
            enabled = canRun,
            chrome = chrome,
            styles = styles,
            onPressed = { actions.onAction("runSpeedTest", emptyMap()) },
        )
        ToolNote(error, colors.error, com.haoze.diting.composeshared.ComposeGlyphs.ALERT_CIRCLE, chrome, styles)
        if (showEmpty) {
            ToolFormSection(strings["toolSpeedResults"] ?: "", chrome, styles) {
                ToolEmptyBody(
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.GAUGE,
                    title = strings["toolSpeedEmptyTitle"] ?: "",
                    body = strings["toolSpeedEmpty"] ?: "",
                    chrome = chrome,
                    styles = styles,
                )
            }
        }
        if (results.isNotEmpty()) {
            ToolFormSection(strings["toolSpeedResults"] ?: "", chrome, styles) {
                val fastestHighlight = payload.bool("fastestHighlight")
                val successColor = when (payload.str("successColor")) {
                    "success" -> colors.success
                    "warning" -> colors.warning
                    else -> colors.error
                }
                ToolStatStrip(
                    stats = listOf(
                        ToolStat(
                            label = strings["toolFastest"] ?: "",
                            value = payload.str("fastestText"),
                            unit = payload.optStr("fastestUnit"),
                            color = if (fastestHighlight) colors.primary else null,
                        ),
                        ToolStat(strings["toolSpeedAvgElapsed"] ?: "", payload.str("avgText"), payload.optStr("avgUnit")),
                        ToolStat(strings["toolSpeedSucceeded"] ?: "", payload.str("succeededText"), color = successColor),
                    ),
                    chrome = chrome,
                    styles = styles,
                )
            }
            ComposeSectionHeader(strings["toolSpeedProviderResults"] ?: "", colors, chrome.textScale, styles)
            ToolListItems(count = results.size, chrome = chrome, styles = styles) { index, top, bottom, sep, onPressed ->
                val sample = results[index]
                val success = sample.bool("success")
                val isFastest = sample.bool("isFastest")
                ComposeListRowContainer(
                    density = LocalDensity.current.density,
                    colors = colors,
                    topRadius = top,
                    bottomRadius = bottom,
                    separatorVisible = sep,
                    onPressedChange = onPressed,
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ComposeText(
                                text = sample.str("rank"),
                                modifier = Modifier.width(20.dp),
                                style = styles.body(chrome.textScale, if (isFastest) colors.primary else colors.onSurfaceVariant, strong = true).copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                maxLines = 1,
                            )
                            ComposeText(
                                text = sample.str("providerName"),
                                modifier = Modifier.weight(1f),
                                style = styles.rowTitle(chrome.textScale, colors.onSurface),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            ToolChip(
                                label = sample.str("protocolLabel"),
                                background = colors.block,
                                foreground = colors.onSurfaceVariant,
                                styles = styles,
                                textScale = chrome.textScale,
                            )
                            if (isFastest) {
                                ToolChip(
                                    label = strings["toolFastest"] ?: "",
                                    background = colors.primaryContainer,
                                    foreground = colors.onPrimaryContainer,
                                    styles = styles,
                                    textScale = chrome.textScale,
                                )
                            }
                        }
                        if (success) {
                            ComposeText(
                                text = sample.str("elapsedText"),
                                style = styles.sectionTitle(chrome.textScale, colors.primary).copy(
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(colors.onSurface.copy(alpha = 0.08f)),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(sample.float("share").coerceIn(0f, 1f))
                                        .height(6.dp)
                                        .background(if (isFastest) colors.primary else colors.primary.copy(alpha = 0.55f)),
                                )
                            }
                            ComposeText(
                                text = sample.str("detail"),
                                style = styles.supporting(chrome.textScale, colors.onSurfaceVariant),
                            )
                        } else {
                            ComposeText(
                                text = sample.str("failureText"),
                                style = styles.supporting(chrome.textScale, colors.error),
                            )
                            val message = sample.optStr("message")
                            if (!message.isNullOrEmpty()) {
                                ComposeText(
                                    text = message,
                                    style = styles.supporting(chrome.textScale, colors.error),
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun DnsLeakContent(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: ToolsActions,
) {
    val colors = chrome.colors
    val strings = payload.strings()
    val hasResult = payload.bool("hasResult")
    val busy = payload.bool("busy")
    val isLeak = payload.bool("isLeak")
    RootScrollColumn(chrome) {
        ToolFormSection(strings["toolCheckResults"] ?: "", chrome, styles) {
            if (!hasResult) {
                ToolEmptyBody(
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.SHIELD_LOCK,
                    title = strings["toolNotRunTitle"] ?: "",
                    body = strings["dnsLeakEmptyBody"] ?: "",
                    chrome = chrome,
                    styles = styles,
                )
            } else {
                ToolVerdict(
                    glyph = if (isLeak) com.haoze.diting.composeshared.ComposeGlyphs.BAN else com.haoze.diting.composeshared.ComposeGlyphs.CIRCLE_CHECK,
                    error = isLeak,
                    title = payload.str("title"),
                    detail = payload.str("detail"),
                    chrome = chrome,
                    styles = styles,
                )
            }
        }
        ToolRunButton(
            glyph = com.haoze.diting.composeshared.ComposeGlyphs.GAUGE,
            label = strings["dnsLeakRun"] ?: "",
            runningLabel = strings["dnsLeakRun"] ?: "",
            running = busy,
            enabled = true,
            chrome = chrome,
            styles = styles,
            onPressed = { actions.onAction("runLeakCheck", emptyMap()) },
        )
        if (payload.bool("error")) {
            ToolNote(strings["networkDiagnosticsFailed"], colors.error, com.haoze.diting.composeshared.ComposeGlyphs.ALERT_CIRCLE, chrome, styles)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
internal fun CaptiveContent(
    chrome: ComposePageChrome,
    payload: Map<String, Any?>,
    styles: ComposeTextStyles,
    actions: ToolsActions,
) {
    val colors = chrome.colors
    val strings = payload.strings()
    val hasResult = payload.bool("hasResult")
    val busy = payload.bool("busy")
    val isPortal = payload.bool("isPortal")
    val portalUrl = payload.optStr("portalUrl")
    RootScrollColumn(chrome) {
        ToolFormSection(strings["toolCheckResults"] ?: "", chrome, styles) {
            if (!hasResult) {
                ToolEmptyBody(
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.WIFI,
                    title = strings["toolNotRunTitle"] ?: "",
                    body = strings["captiveEmptyBody"] ?: "",
                    chrome = chrome,
                    styles = styles,
                )
            } else {
                ToolVerdict(
                    glyph = if (isPortal) com.haoze.diting.composeshared.ComposeGlyphs.WIFI_OFF else com.haoze.diting.composeshared.ComposeGlyphs.CIRCLE_CHECK,
                    error = isPortal,
                    title = payload.str("title"),
                    detail = payload.str("detail"),
                    chrome = chrome,
                    styles = styles,
                )
            }
        }
        ToolRunButton(
            glyph = com.haoze.diting.composeshared.ComposeGlyphs.WIFI,
            label = strings["captiveRun"] ?: "",
            runningLabel = strings["captiveRun"] ?: "",
            running = busy,
            enabled = true,
            chrome = chrome,
            styles = styles,
            onPressed = { actions.onAction("runCaptiveCheck", emptyMap()) },
        )
        if (!portalUrl.isNullOrEmpty()) {
            Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
                ComposeTonalButton(
                    label = strings["captiveOpenPortal"] ?: "",
                    colors = colors,
                    textScale = chrome.textScale,
                    styles = styles,
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.EXTERNAL_LINK,
                    onClick = { actions.onOpenUrl(portalUrl) },
                    modifier = Modifier.fillMaxWidth(),
                    height = ComposeTokens.TONAL_BUTTON_SECTION,
                    background = colors.card,
                )
            }
        }
        if (payload.bool("error")) {
            ToolNote(strings["networkDiagnosticsFailed"], colors.error, com.haoze.diting.composeshared.ComposeGlyphs.ALERT_CIRCLE, chrome, styles)
        }
        Spacer(Modifier.height(24.dp))
    }
}
