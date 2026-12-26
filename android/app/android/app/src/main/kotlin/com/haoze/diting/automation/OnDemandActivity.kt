package com.haoze.diting.automation

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeBarIconAction
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeSheet
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.composeshared.composeBundlePayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 「按需连接」配置页面（含 SSID 表单底部弹层）。 */
class OnDemandActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = AutomationUiState.fromPayload(composeBundlePayload(intent.extras))
        val store = AutomationStore(applicationContext)
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(base.chrome.colors.page.toArgb()))
        setContent {
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            var configState by remember { mutableStateOf(store.loadConfig()) }
            var ssidState by remember { mutableStateOf<String?>(null) }
            var ssidLoadedState by remember { mutableStateOf(false) }
            var batteryState by remember { mutableStateOf(store.batteryIgnoring()) }
            var revision by remember { mutableStateOf(0) }
            var formOpen by remember { mutableStateOf(false) }
            var formExisting by remember { mutableStateOf<String?>(null) }

            fun refreshAll() {
                scope.launch {
                    val loaded = withContext(Dispatchers.IO) {
                        Triple(store.loadConfig(), store.currentSsid(), store.batteryIgnoring())
                    }
                    configState = loaded.first
                    ssidState = loaded.second
                    batteryState = loaded.third
                    ssidLoadedState = true
                    revision += 1
                }
            }

            fun applyNow(env: AutomationEnv) {
                val bridge = AutomationPagesBridge.relay
                if (bridge == null) {
                    env.hint(env.text("onDemandBusy"))
                    return
                }
                bridge.requestOnDemandApply { outcome ->
                    scope.launch {
                        val loaded = withContext(Dispatchers.IO) {
                            Triple(store.loadConfig(), store.currentSsid(), store.batteryIgnoring())
                        }
                        configState = loaded.first
                        ssidState = loaded.second
                        batteryState = loaded.third
                        ssidLoadedState = true
                        revision += 1
                        val message = outcomeMessage(outcome, env)
                        if (message.isNotEmpty()) env.hint(message)
                    }
                }
            }

            fun openForm(existing: String?) {
                formExisting = existing
                formOpen = true
            }

            rememberOnResume { refreshAll() }
            BackHandler(enabled = true) {
                when {
                    formOpen -> formOpen = false
                    notice.dialog != null -> notice.dialog = null
                    else -> finish()
                }
            }

            val current = revision
            val currentConfig = remember(current) { configState }
            val currentSsid = remember(current) { ssidState }
            val loadedSsid = remember(current) { ssidLoadedState }
            val currentBattery = remember(current) { batteryState }
            val decision = remember(current) {
                decideSsid(currentConfig.onDemand, currentConfig.ssidRules, currentSsid)
            }

            AutomationPageShell(
                ui = base,
                title = base.text("odTitle"),
                notice = notice,
                onBack = { finish() },
                actions = { env ->
                    AutomationIconActionGroup(
                        actions = listOf(
                            ComposeBarIconAction(
                                glyph = ComposeGlyphs.REFRESH,
                                tooltip = env.text("odApplyNow"),
                                onClick = { applyNow(env) },
                            ),
                            ComposeBarIconAction(
                                glyph = ComposeGlyphs.PLUS,
                                tooltip = env.text("ssidAdd"),
                                onClick = { openForm(null) },
                            ),
                        ),
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                    )
                },
                overlay = { env ->
                    if (formOpen) {
                        val existing = formExisting
                        val initialRule = currentConfig.ssidRules.firstOrNull { it.ssid == existing }
                        SsidFormSheet(
                            env = env,
                            existing = existing,
                            initialRule = initialRule,
                            onClose = {
                                formOpen = false
                                formExisting = null
                            },
                            onSave = { ssid, cellular, wifi, delayMs ->
                                val ok = store.putSsid(
                                    existing,
                                    SsidRule(ssid = ssid, cellular = cellular, wifi = wifi, delayMs = delayMs),
                                )
                                if (ok) {
                                    configState = store.loadConfig()
                                    revision += 1
                                }
                                ok
                            },
                        )
                    }
                },
            ) { env ->
                AutomationRowsSection(
                    title = env.text("odTitle"),
                    count = 1,
                    env = env,
                ) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    ComposeSwitchRow(
                        title = env.text("odEnable"),
                        subtitle = if (currentConfig.onDemand) {
                            decisionSummary(decision, env)
                        } else {
                            env.text("odDisableBody")
                        },
                        value = currentConfig.onDemand,
                        onChanged = { value ->
                            scope.launch {
                                val next = withContext(Dispatchers.IO) { store.setOnDemand(value) }
                                configState = next
                                revision += 1
                                if (!value) {
                                    env.hint(env.text("odDisabledHint"))
                                } else {
                                    applyNow(env)
                                }
                            }
                        },
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = ComposeGlyphs.WIFI,
                        contentPaddingEnd = 8f,
                        onPressedChange = onPressedChange,
                    )
                }
                if (currentConfig.onDemand) {
                    val (pillGlyph, pillTitle, pillTone) = when (decision.state) {
                        SsidMatchState.DISABLED -> Triple(
                            ComposeGlyphs.WIFI_OFF,
                            env.text("odPillDisabled"),
                            env.colors.onSurfaceVariant,
                        )
                        SsidMatchState.UNKNOWN -> Triple(
                            ComposeGlyphs.CROSSHAIR,
                            env.text("odPillUnknown"),
                            env.colors.warning,
                        )
                        SsidMatchState.NO_WIFI -> Triple(
                            ComposeGlyphs.WIFI_OFF,
                            env.text("odPillNoWifi"),
                            env.colors.onSurfaceVariant,
                        )
                        SsidMatchState.MATCHED -> Triple(
                            ComposeGlyphs.CHECK,
                            env.text("odPillWillStart"),
                            env.colors.primary,
                        )
                        SsidMatchState.UNMATCHED -> Triple(
                            ComposeGlyphs.WIFI,
                            env.text("odPillWillNotStart"),
                            env.colors.warning,
                        )
                    }
                    val rule = decision.rule
                    AutomationRowsSection(
                        title = env.text("odDecision"),
                        count = 1,
                        env = env,
                    ) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        ComposeListRow(
                            title = pillTitle,
                            subtitle = if (rule == null) decisionSummary(decision, env) else ruleSummary(rule, env),
                            colors = env.colors,
                            textScale = env.textScale,
                            styles = env.styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = pillGlyph,
                            leadingColor = pillTone,
                            titleColor = pillTone,
                            onPressedChange = onPressedChange,
                        )
                    }
                    val rules = currentConfig.ssidRules
                    AutomationRowsSection(
                        title = env.text("odAllowlist"),
                        count = if (rules.isEmpty()) 1 else rules.size,
                        env = env,
                        actions = {
                            TonalIconButton(
                                glyph = ComposeGlyphs.PLUS,
                                iconSize = com.haoze.diting.composeshared.ComposeTokens.TONAL_BUTTON_SECTION_ICON,
                                colors = env.colors,
                                textScale = env.textScale,
                                styles = env.styles,
                                tooltip = env.text("ssidAdd"),
                                onClick = { openForm(null) },
                                buttonSize = com.haoze.diting.composeshared.ComposeTokens.TONAL_BUTTON_SECTION,
                            )
                        },
                    ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        if (rules.isEmpty()) {
                            ComposeListRow(
                                title = env.text("odNoSsid"),
                                colors = env.colors,
                                textScale = env.textScale,
                                styles = env.styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingGlyph = ComposeGlyphs.WIFI_OFF,
                                onPressedChange = onPressedChange,
                                onClick = { openForm(null) },
                            )
                        } else {
                            val rule = rules[index]
                            ComposeListRow(
                                title = rule.ssid,
                                subtitle = ruleSummary(rule, env),
                                colors = env.colors,
                                textScale = env.textScale,
                                styles = env.styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingGlyph = if (rule.enabled) ComposeGlyphs.WIFI else ComposeGlyphs.WIFI_OFF,
                                onPressedChange = onPressedChange,
                                onClick = { openForm(rule.ssid) },
                                trailing = {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AutomationConfigRemoveButton(
                                            glyph = ComposeGlyphs.PENCIL,
                                            tooltip = env.template("odEditSsidTooltip", mapOf("ssid" to rule.ssid)),
                                            env = env,
                                        ) { openForm(rule.ssid) }
                                        AutomationConfigRemoveButton(
                                            glyph = ComposeGlyphs.CIRCLE_MINUS,
                                            tooltip = env.template("odDeleteSsidTooltip", mapOf("ssid" to rule.ssid)),
                                            env = env,
                                        ) {
                                            scope.launch {
                                                withContext(Dispatchers.IO) { store.removeSsid(rule.ssid) }
                                                val next = withContext(Dispatchers.IO) { store.loadConfig() }
                                                configState = next
                                                revision += 1
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
                val unknown = loadedSsid && currentSsid == null
                AutomationRowsSection(
                    title = env.text("odCurrentNetwork"),
                    count = if (unknown) 2 else 1,
                    env = env,
                ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    if (index == 0) {
                        ComposeListRow(
                            title = env.text("odWifiName"),
                            subtitle = describeSsid(currentSsid, env),
                            colors = env.colors,
                            textScale = env.textScale,
                            styles = env.styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = ComposeGlyphs.WIFI,
                            onPressedChange = onPressedChange,
                            onClick = { refreshAll() },
                            trailing = {
                                AutomationConfigRemoveButton(
                                    glyph = ComposeGlyphs.REFRESH,
                                    tooltip = env.text("odReadAgain"),
                                    env = env,
                                ) { refreshAll() }
                            },
                        )
                    } else {
                        ComposeListRow(
                            title = env.text("odPermission"),
                            colors = env.colors,
                            textScale = env.textScale,
                            styles = env.styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = ComposeGlyphs.CROSSHAIR,
                            onPressedChange = onPressedChange,
                            trailing = {
                                AutomationTrailingText(
                                    text = env.text("odNotGranted"),
                                    color = env.colors.warning,
                                    env = env,
                                )
                            },
                        )
                    }
                }
                val batteryLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartActivityForResult(),
                ) {
                    store.awaitBatterySettled { granted ->
                        batteryState = granted
                        revision += 1
                        env.hint(env.text(if (granted) "odBatteryJoinedHint" else "odBatteryStillOff"))
                    }
                }
                AutomationRowsSection(
                    title = env.text("odPrerequisites"),
                    count = 1,
                    env = env,
                ) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    val label = if (currentBattery) env.text("odBatteryJoined") else env.text("odBatteryNotJoined")
                    val tone = if (currentBattery) env.colors.primary else env.colors.warning
                    ComposeListRow(
                        title = env.text("odIgnoreBattery"),
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = ComposeGlyphs.BATTERY,
                        onPressedChange = onPressedChange,
                        onClick = if (!currentBattery) {
                            {
                                runCatching { batteryLauncher.launch(store.requestBatteryIntent()) }
                                    .onFailure { env.hint(env.text("odBatteryUnsupportedHint")) }
                            }
                        } else {
                            null
                        },
                        trailing = {
                            AutomationTrailingText(text = label, color = tone, env = env)
                        },
                    )
                }
            }
        }
    }

    private fun outcomeMessage(outcome: String, env: AutomationEnv): String = when (outcome) {
        "disabled" -> env.text("onDemandDisabled")
        "unknownSsid" -> env.text("onDemandUnknownSsid")
        "sameNetwork" -> env.text("onDemandSameNetwork")
        "noWifi" -> env.text("onDemandNoWifi")
        "started" -> env.text("onDemandStarted")
        "alreadyRunning" -> env.text("onDemandAlreadyRunning")
        "stopped" -> env.text("onDemandStopped")
        "alreadyStopped" -> env.text("onDemandAlreadyStopped")
        "busy" -> env.text("onDemandBusy")
        "needsConsent" -> env.text("onDemandNeedsConsent")
        else -> ""
    }

    private fun ruleSummary(rule: SsidRule, env: AutomationEnv): String {
        val parts = ArrayList<String>()
        if (rule.cellular) parts.add(env.text("odCellular"))
        if (rule.wifi) parts.add("Wi-Fi")
        val kinds = if (parts.isEmpty()) env.text("odKindsNone") else parts.joinToString(" / ")
        val delay = if (rule.delayMs == 0) {
            env.text("ssidImmediate")
        } else {
            env.template("odDelayValue", mapOf("ms" to rule.delayMs))
        }
        return "$kinds · $delay"
    }

    private fun decisionSummary(decision: SsidDecision, env: AutomationEnv): String = when (decision.state) {
        SsidMatchState.DISABLED -> env.text("odStateDisabled")
        SsidMatchState.UNKNOWN -> env.text("odStateUnknown")
        SsidMatchState.NO_WIFI -> env.text("odStateNoWifi")
        SsidMatchState.MATCHED -> env.template("odStateMatched", mapOf("ssid" to (decision.rule?.ssid ?: "")))
        SsidMatchState.UNMATCHED -> env.text("odStateUnmatched")
    }

    private fun describeSsid(ssid: String?, env: AutomationEnv): String = when (ssid) {
        null -> env.text("odCapNoPermission")
        "" -> env.text("odPillNoWifi")
        else -> env.template("odCapCurrent", mapOf("name" to ssid))
    }
}

private val ssidDelayOptions = listOf(0, 500, 800, 1500, 3000)

@Composable
private fun SsidFormSheet(
    env: AutomationEnv,
    existing: String?,
    initialRule: SsidRule?,
    onClose: () -> Unit,
    onSave: (String, Boolean, Boolean, Int) -> Boolean,
) {
    var ssid by remember(existing) { mutableStateOf(existing ?: "") }
    var cellular by remember(existing) { mutableStateOf(initialRule?.cellular ?: true) }
    var wifi by remember(existing) { mutableStateOf(initialRule?.wifi ?: true) }
    var delay by remember(existing) { mutableStateOf(initialRule?.delayMs ?: 0) }
    var error by remember(existing) { mutableStateOf<String?>(null) }
    val displayDelay = if (delay in ssidDelayOptions) delay else 0

    fun submit() {
        if (ssid.trim().isEmpty()) {
            error = env.text("ssidEmptyError")
            return
        }
        error = null
        val ok = onSave(ssid, cellular, wifi, delay)
        if (ok) {
            onClose()
        } else {
            env.hint(env.text("ssidInvalid"))
        }
    }

    ComposeSheet(
        onDismiss = onClose,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        title = env.text(if (existing == null) "ssidAdd" else "ssidEdit"),
        topInset = env.topInset,
        onClose = onClose,
        actions = {
            TonalIconButton(
                glyph = ComposeGlyphs.CHECK,
                iconSize = com.haoze.diting.composeshared.ComposeTokens.TONAL_BUTTON_BAR_ICON,
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
                tooltip = env.text("ssidSave"),
                onClick = { submit() },
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp),
        ) {
            AutomationContentSection(title = env.text("commonName"), env = env) {
                AutomationConfigFieldRow(
                    label = "SSID",
                    env = env,
                    hint = env.text("ssidHint"),
                ) {
                    AutomationOutlinedField(
                        value = ssid,
                        onValueChange = {
                            ssid = it
                            if (error != null) error = null
                        },
                        env = env,
                        hint = env.text("ssidExample"),
                        errorText = error,
                        autofocus = existing == null,
                        imeAction = ImeAction.Done,
                        onDone = { submit() },
                    )
                }
            }
            AutomationRowsSection(
                title = env.text("ssidConnection"),
                count = 2,
                env = env,
            ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                if (index == 0) {
                    ComposeSwitchRow(
                        title = env.text("ssidCellular"),
                        value = cellular,
                        onChanged = { cellular = it },
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        contentPaddingEnd = 8f,
                        onPressedChange = onPressedChange,
                    )
                } else {
                    ComposeSwitchRow(
                        title = "Wi-Fi",
                        value = wifi,
                        onChanged = { wifi = it },
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        contentPaddingEnd = 8f,
                        onPressedChange = onPressedChange,
                    )
                }
            }
            AutomationRowsSection(
                title = env.text("ssidDelay"),
                count = 1,
                env = env,
            ) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                AutomationOptionsRow(
                    title = env.text("ssidStartDelay"),
                    value = displayDelay,
                    options = ssidDelayOptions,
                    optionLabel = { option ->
                        if (option == 0) env.text("ssidImmediate") else "$option ms"
                    },
                    onSelected = { delay = it },
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    env = env,
                    onPressedChange = onPressedChange,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
