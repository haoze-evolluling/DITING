package com.haoze.diting.dnspages

import android.net.Uri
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeDialogAction
import com.haoze.diting.composeshared.ComposeDialogActionKind
import com.haoze.diting.composeshared.ComposeDialogShell
import com.haoze.diting.composeshared.ComposeDialogTextField
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeNoticeDialog
import com.haoze.diting.composeshared.ComposeOptionValueButton
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSegmentedControl
import com.haoze.diting.composeshared.ComposeSelectionCheck
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.net.DnsLatencyTester
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ProviderDraft(
    val name: String,
    val protocol: ProviderProtocol,
    val address: String,
)

private data class ProbeOutcome(val ok: Boolean, val text: String)

private sealed interface ProviderEditorTarget {
    data object Add : ProviderEditorTarget
    data class Edit(val provider: ProviderItem) : ProviderEditorTarget
}

@Composable
internal fun DnsProviderScreen(
    state: DnsProviderUiState,
    prefs: DnsPrefs,
    styles: ComposeTextStyles,
    onBack: () -> Unit,
    onOpenBootstrap: () -> Unit,
) {
    ProvideFontScale(fontScale = 1f) {
        val colors = state.colors
        val textScale = state.textScale
        val strings = state.strings
        val density = LocalDensity.current
        var revision by remember { mutableIntStateOf(0) }
        var protocol by remember { mutableStateOf(ProviderProtocol.DOH) }
        var editor by remember { mutableStateOf<ProviderEditorTarget?>(null) }
        var deleteTarget by remember { mutableStateOf<ProviderItem?>(null) }

        val presetEntries = remember(state.presetProviders) {
            state.presetProviders.mapNotNull { preset ->
                val proto = ProviderProtocol.fromStorage(preset.protocol) ?: return@mapNotNull null
                ProviderEntry(preset.id, preset.name, proto, preset.url, preset.host, preset.port)
            }
        }
        val catalog = remember(revision, presetEntries) {
            buildProviderCatalog(presetEntries, prefs.userProvidersRaw())
        }
        val selectedId = remember(revision, catalog) {
            val stored = prefs.selectedProviderId()
            if (catalog.any { it.id == stored }) stored else catalog.firstOrNull()?.id ?: stored
        }
        val selected = catalog.firstOrNull { it.id == selectedId }
        val list = catalog.filter { it.protocol == protocol }
        val presets = list.filter { it.isPreset }
        val customs = list.filter { !it.isPreset }

        fun select(item: ProviderItem) {
            if (catalog.none { it.id == item.id }) return
            prefs.setSelectedProviderId(item.id)
            revision += 1
        }

        fun addCustom(draft: ProviderDraft) {
            val id = "user_${System.currentTimeMillis() * 1000}"
            val next = upsertUserProvider(
                parseUserProviders(prefs.userProvidersRaw()),
                id = id,
                name = draft.name,
                protocol = draft.protocol,
                address = draft.address,
            )
            prefs.setUserProvidersRaw(encodeUserProviders(next))
            prefs.setSelectedProviderId(id)
            protocol = draft.protocol
            revision += 1
        }

        fun updateCustom(id: String, draft: ProviderDraft) {
            val next = upsertUserProvider(
                parseUserProviders(prefs.userProvidersRaw()),
                id = id,
                name = draft.name,
                protocol = draft.protocol,
                address = draft.address,
            )
            prefs.setUserProvidersRaw(encodeUserProviders(next))
            protocol = draft.protocol
            revision += 1
        }

        fun deleteCustom(item: ProviderItem) {
            val next = parseUserProviders(prefs.userProvidersRaw()).filter { it.id != item.id }
            prefs.setUserProvidersRaw(encodeUserProviders(next))
            if (prefs.selectedProviderId() == item.id) {
                prefs.setSelectedProviderId("preset_alidns_dns")
            }
            for (mode in listOf(
                ResolutionMode.SMART,
                ResolutionMode.PARALLEL,
                ResolutionMode.PRIMARY_BACKUP,
            )) {
                val ids = prefs.providerIdsOf(mode)
                if (ids.contains(item.id)) {
                    prefs.setProviderIdsOf(mode, ids.filter { it != item.id })
                }
            }
            revision += 1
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
                                glyph = ComposeGlyphs.CLOUD_UPLOAD,
                                size = 22f,
                                color = colors.primary,
                                styles = styles,
                            )
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                ComposeText(
                                    text = strings.current,
                                    style = styles.rowTitle(textScale, colors.onSurface),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                ComposeText(
                                    text = if (selected == null) {
                                        strings.notConfigured
                                    } else {
                                        "(${selected.protocol.label}) ${selected.name}"
                                    },
                                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 4.dp),
                ) {
                    ComposeSegmentedControl(
                        segments = ProviderProtocol.entries.map { it to it.label },
                        value = protocol,
                        onChanged = { protocol = it },
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                }

                ComposeSectionHeader(
                    title = strings.custom,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    if (customs.isEmpty()) {
                        ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            ComposeListRow(
                                title = strings.emptyCustom,
                                subtitle = strings.emptyCustomSubtitle,
                                leadingGlyph = ComposeGlyphs.CIRCLE_PLUS,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                            )
                        }
                    } else {
                        ComposeCardList(count = customs.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            val item = customs[index]
                            ProviderRow(
                                item = item,
                                selected = item.id == selectedId,
                                editable = true,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                strings = strings,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                                onTap = { select(item) },
                                onEdit = { editor = ProviderEditorTarget.Edit(item) },
                                onDelete = { deleteTarget = item },
                            )
                        }
                    }
                }

                if (presets.isNotEmpty()) {
                    ComposeSectionHeader(
                        title = strings.builtin,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                    ComposeSectionCard {
                        ComposeCardList(count = presets.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            val item = presets[index]
                            ProviderRow(
                                item = item,
                                selected = item.id == selectedId,
                                editable = false,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                strings = strings,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                                onTap = { select(item) },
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
                            title = strings.bootstrap,
                            leadingGlyph = ComposeGlyphs.LANGUAGE,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            onClick = onOpenBootstrap,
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
                onBack = onBack,
                actions = {
                    TonalIconButton(
                        glyph = ComposeGlyphs.PLUS,
                        iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        tooltip = strings.addTooltip,
                        onClick = { editor = ProviderEditorTarget.Add },
                    )
                },
            )

            editor?.let { target ->
                val isAdd = target is ProviderEditorTarget.Add
                val provider = (target as? ProviderEditorTarget.Edit)?.provider
                ProviderEditorDialog(
                    state = state,
                    styles = styles,
                    title = if (isAdd) strings.addTitle else strings.editTitle,
                    initialProtocol = provider?.protocol ?: protocol,
                    initial = provider,
                    domain = prefs.raceTestDomain(),
                    onDismiss = { editor = null },
                    onSave = { draft ->
                        editor = null
                        if (provider == null) addCustom(draft) else updateCustom(provider.id, draft)
                    },
                )
            }

            deleteTarget?.let { target ->
                ComposeAlertDialog(
                    dialog = ComposeNoticeDialog(
                        title = strings.deleteTitle,
                        body = strings.deleteBody.replace("{name}", target.name),
                        confirmLabel = strings.delete,
                        cancelLabel = strings.cancel,
                        destructive = true,
                        onConfirm = { deleteCustom(target) },
                        onDismiss = { deleteTarget = null },
                    ),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onDismiss = { deleteTarget = null },
                )
            }
        }
    }
}

@Composable
private fun ProviderRow(
    item: ProviderItem,
    selected: Boolean,
    editable: Boolean,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    strings: DnsProviderUiState.Strings,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onTap: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    ComposeListRow(
        title = item.name,
        subtitle = item.address,
        leadingGlyph = if (item.protocol == ProviderProtocol.DOH) {
            ComposeGlyphs.LOCK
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
        onClick = onTap,
        trailing = if (selected || editable) {
            {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selected) {
                        ComposeSelectionCheck(colors = colors, styles = styles)
                    }
                    if (editable && onEdit != null) {
                        ComposePlainIconButton(
                            glyph = ComposeGlyphs.PENCIL,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            tooltip = strings.edit,
                            onClick = onEdit,
                            iconSize = 20f,
                        )
                    }
                    if (editable && onDelete != null) {
                        ComposePlainIconButton(
                            glyph = ComposeGlyphs.TRASH,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            tooltip = strings.delete,
                            onClick = onDelete,
                            iconSize = 20f,
                        )
                    }
                }
            }
        } else {
            null
        },
    )
}

@Composable
private fun ProviderEditorDialog(
    state: DnsProviderUiState,
    styles: ComposeTextStyles,
    title: String,
    initialProtocol: ProviderProtocol,
    initial: ProviderItem?,
    domain: String,
    onDismiss: () -> Unit,
    onSave: (ProviderDraft) -> Unit,
) {
    val colors = state.colors
    val textScale = state.textScale
    val strings = state.strings
    val scope = rememberCoroutineScope()

    val initialDoh = initial?.protocol == ProviderProtocol.DOH
    var protocol by remember { mutableStateOf(initialProtocol) }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var address by remember { mutableStateOf(if (initialDoh) initial?.address ?: "" else "") }
    val initialHostPort = remember {
        splitHostPort(if (initialDoh) null else initial?.address, initialProtocol)
    }
    var host by remember { mutableStateOf(initialHostPort.first) }
    var port by remember { mutableStateOf(initialHostPort.second.toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var probe by remember { mutableStateOf<ProbeOutcome?>(null) }

    fun clearProbe() {
        if (probe == null && error == null) return
        probe = null
        error = null
    }

    fun setProbeError(text: String) {
        testing = false
        probe = ProbeOutcome(false, text)
    }

    fun readHostPort(): Triple<String, Int, String?> {
        val hostValue = stripBrackets(host.trim())
        val portValue = port.trim().toIntOrNull() ?: 0
        if (hostValue.isEmpty()) return Triple(hostValue, portValue, strings.addressRequired)
        if (portValue < 1 || portValue > 65535) return Triple(hostValue, portValue, strings.portRange)
        return Triple(hostValue, portValue, null)
    }

    fun probeSpec(): DnsLatencyTester.Spec? {
        val trimmedName = name.trim()
        val specName = if (trimmedName.isEmpty()) "draft" else trimmedName
        if (protocol == ProviderProtocol.DOH) {
            val url = address.trim()
            val hostValue = runCatching { Uri.parse(url).host ?: "" }.getOrDefault("")
            if (!url.startsWith("https://") || hostValue.isEmpty()) {
                setProbeError(strings.dohRequired)
                return null
            }
            return DnsLatencyTester.Spec(
                id = "draft",
                name = specName,
                host = hostValue,
                port = 443,
                protocol = DnsLatencyTester.Protocol.DOH,
                url = url,
            )
        }
        val (hostValue, portValue, portError) = readHostPort()
        if (portError != null) {
            setProbeError(portError)
            return null
        }
        return DnsLatencyTester.Spec(
            id = "draft",
            name = specName,
            host = hostValue,
            port = portValue,
            protocol = if (protocol == ProviderProtocol.DOT) {
                DnsLatencyTester.Protocol.DOT
            } else {
                DnsLatencyTester.Protocol.DNS
            },
        )
    }

    fun startProbe() {
        if (testing) return
        val spec = probeSpec() ?: return
        testing = true
        probe = null
        error = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { DnsLatencyTester.probeAverage(spec, domain, 1) }
            }
            testing = false
            probe = result.fold(
                onSuccess = { sample ->
                    if (sample.success) {
                        ProbeOutcome(true, strings.probeOk.replace("{ms}", sample.elapsedMs.toString()))
                    } else {
                        ProbeOutcome(
                            false,
                            strings.probeFailed.replace(
                                "{message}",
                                sample.message ?: strings.probeNoResponse,
                            ),
                        )
                    }
                },
                onFailure = { failure ->
                    ProbeOutcome(
                        false,
                        strings.probeFailed.replace(
                            "{message}",
                            failure.message ?: strings.probeNoResponse,
                        ),
                    )
                },
            )
        }
    }

    fun save() {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            error = strings.nameRequired
            return
        }
        val addressValue: String
        if (protocol == ProviderProtocol.DOH) {
            addressValue = address.trim()
            if (!addressValue.startsWith("https://")) {
                error = strings.dohRequired
                return
            }
        } else {
            val (hostValue, portValue, portError) = readHostPort()
            if (portError != null) {
                error = portError
                return
            }
            addressValue = joinHostPort(hostValue, portValue)
        }
        onSave(ProviderDraft(trimmedName, protocol, addressValue))
    }

    ComposeDialogShell(
        title = title,
        hasFields = true,
        colors = colors,
        textScale = textScale,
        styles = styles,
        onDismiss = onDismiss,
        actions = listOf(
            ComposeDialogAction(
                label = strings.cancel,
                kind = ComposeDialogActionKind.NEUTRAL,
                onClick = onDismiss,
            ),
            ComposeDialogAction(
                label = strings.save,
                kind = ComposeDialogActionKind.DEFAULT,
                onClick = { save() },
            ),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ListItem.options：Material ListTile（透明底、56dp、左 16 右 8）
            ComposePopupMenuBox(
                items = ProviderProtocol.entries.map { option ->
                    ComposeMenuItem(
                        label = option.label,
                        checked = option == protocol,
                        onPressed = {
                            val previousDefault = defaultEditorPort(protocol).toString()
                            val trimmedPort = port.trim()
                            if (trimmedPort.isEmpty() || trimmedPort == previousDefault) {
                                port = defaultEditorPort(option).toString()
                            }
                            protocol = option
                            error = null
                            probe = null
                        },
                    )
                },
                colors = colors,
                textScale = textScale,
                styles = styles,
            ) { open ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = open,
                        )
                        .padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TablerIcon(
                        glyph = ComposeGlyphs.SERVER_2,
                        size = 24f,
                        color = colors.onSurfaceVariant,
                        styles = styles,
                    )
                    Spacer(Modifier.width(16.dp))
                    ComposeText(
                        text = strings.protocol,
                        modifier = Modifier.weight(1f),
                        style = styles.rowTitle(textScale, colors.onSurface),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(16.dp))
                    ComposeOptionValueButton(
                        label = protocol.label,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        onClick = open,
                    )
                }
            }

            ComposeDialogTextField(
                value = name,
                onValueChange = { name = it },
                label = strings.name,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )

            if (protocol == ProviderProtocol.DOH) {
                ComposeDialogTextField(
                    value = address,
                    onValueChange = {
                        address = it
                        clearProbe()
                    },
                    label = strings.dohAddressLabel,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    sensitive = true,
                    suffix = {
                        ProbeButton(
                            testing = testing,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            tooltip = strings.probeTooltip,
                            onClick = { startProbe() },
                        )
                    },
                )
                probe?.let { ProbeLine(it, colors, textScale, styles) }
            } else {
                ComposeDialogTextField(
                    value = host,
                    onValueChange = {
                        host = it
                        clearProbe()
                    },
                    label = strings.addressLabel,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    sensitive = true,
                    suffix = {
                        ProbeButton(
                            testing = testing,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            tooltip = strings.probeTooltip,
                            onClick = { startProbe() },
                        )
                    },
                )
                ComposeDialogTextField(
                    value = port,
                    onValueChange = {
                        port = it
                        clearProbe()
                    },
                    label = strings.portLabel,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    keyboardType = KeyboardType.Number,
                    sensitive = true,
                )
                probe?.let { ProbeLine(it, colors, textScale, styles) }
            }

            error?.let { message ->
                ComposeText(
                    text = message,
                    style = styles.supporting(textScale, colors.error),
                )
            }
        }
    }
}

@Composable
private fun ProbeButton(
    testing: Boolean,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    tooltip: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .width(48.dp)
            .height(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (testing) {
            ComposeCircleLoading(
                color = colors.onSurfaceVariant,
                size = 18f,
            )
        } else {
            ComposePlainIconButton(
                glyph = ComposeGlyphs.TARGET,
                colors = colors,
                textScale = textScale,
                styles = styles,
                tooltip = tooltip,
                onClick = onClick,
                iconSize = 20f,
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProbeLine(
    outcome: ProbeOutcome,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    val color: Color = if (outcome.ok) colors.success else colors.error
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TablerIcon(
            glyph = if (outcome.ok) ComposeGlyphs.CIRCLE_CHECK else ComposeGlyphs.ALERT_CIRCLE,
            size = 16f,
            color = color,
            styles = styles,
        )
        ComposeText(
            text = outcome.text,
            modifier = Modifier.weight(1f),
            style = styles.supporting(textScale, color),
        )
    }
}

private fun defaultEditorPort(protocol: ProviderProtocol): Int = when (protocol) {
    ProviderProtocol.DOT -> 853
    ProviderProtocol.DNS -> 53
    ProviderProtocol.DOH -> 443
}

private fun splitHostPort(address: String?, protocol: ProviderProtocol): Pair<String, Int> {
    val fallback = defaultEditorPort(protocol)
    val trimmed = address?.trim().orEmpty()
    if (trimmed.isEmpty()) return "" to fallback
    val separator = trimmed.lastIndexOf(':')
    if (separator <= 0) return trimmed to fallback
    return stripBrackets(trimmed.substring(0, separator)) to
        (trimmed.substring(separator + 1).toIntOrNull() ?: fallback)
}
