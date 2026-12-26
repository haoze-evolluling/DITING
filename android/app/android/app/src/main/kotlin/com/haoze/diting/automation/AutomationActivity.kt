package com.haoze.diting.automation

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.haoze.diting.MainActivity
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeIconBadge
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeSwitch
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.rootpages.openFlutterRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 「场景自动化」主页面。 */
class AutomationActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = AutomationUiState.fromPayload(composeBundlePayload(intent.extras))
        val store = AutomationStore(applicationContext)
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(base.chrome.colors.page.toArgb()))
        setContent {
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            var rules by remember { mutableStateOf<List<AutomationRuleRecord>?>(null) }
            var events by remember { mutableStateOf<List<AutomationEventRecord>?>(null) }
            var config by remember { mutableStateOf(store.loadConfig()) }
            var externalEnabled by remember { mutableStateOf(externalAutomationEnabled(applicationContext)) }
            var revision by remember { mutableStateOf(0) }

            fun reload() {
                scope.launch {
                    val loaded = withContext(Dispatchers.IO) {
                        Triple(store.rules(), store.events(), store.loadConfig())
                    }
                    rules = loaded.first
                    events = loaded.second
                    config = loaded.third
                    externalEnabled = externalAutomationEnabled(applicationContext)
                    revision += 1
                }
            }

            rememberOnResume { reload() }
            BackHandler(enabled = true) { finish() }
            val currentRevision = revision
            val currentRules = remember(currentRevision) { rules }
            val currentEvents = remember(currentRevision) { events }
            val currentConfig = remember(currentRevision) { config }
            val currentExternal = remember(currentRevision) { externalEnabled }

            AutomationPageShell(
                ui = base,
                title = base.text("automationTitle"),
                notice = notice,
                onBack = { finish() },
                actions = { env ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val list = currentRules
                        if (list != null && list.any { it.enabled && it.triggerType == "manual" }) {
                            AutomationIconButton(
                                glyph = ComposeGlyphs.PLAYER_PLAY,
                                tooltip = env.text("automationRunNow"),
                                colors = env.colors,
                                textScale = env.textScale,
                                styles = env.styles,
                            ) {
                                scope.launch {
                                    val count = withContext(Dispatchers.IO) {
                                        runCatching {
                                            AutomationEngine.evaluate(applicationContext, "manual").size
                                        }.getOrDefault(0)
                                    }
                                    val fresh = withContext(Dispatchers.IO) {
                                        Triple(store.rules(), store.events(), store.loadConfig())
                                    }
                                    rules = fresh.first
                                    events = fresh.second
                                    config = fresh.third
                                    revision += 1
                                    env.showSnack(
                                        env.template("automationRunResult", mapOf("count" to count)),
                                        ComposeBannerLevel.INFO,
                                        4000L,
                                    )
                                }
                            }
                        }
                        AutomationIconButton(
                            glyph = ComposeGlyphs.PLUS,
                            tooltip = env.text("automationAdd"),
                            colors = env.colors,
                            textScale = env.textScale,
                            styles = env.styles,
                        ) { launchAutomationPage("automationEdit", "new") }
                    }
                },
            ) { env ->
                val list = currentRules
                if (list != null) {
                    AutomationOverview(
                        total = list.size,
                        enabled = list.count { it.enabled },
                        env = env,
                        onCreate = { launchAutomationPage("automationEdit", "new") },
                    )
                    if (list.isNotEmpty()) {
                        AutomationRowsSection(
                            title = env.text("automationRulesSection"),
                            count = list.size,
                            env = env,
                        ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            val rule = list[index]
                            val triggerLabel = when (rule.triggerType) {
                                "schedule" -> env.text("automationTriggerSchedule")
                                "network" -> env.text("automationTriggerNetwork")
                                "state" -> env.text("automationTriggerState")
                                else -> env.text("automationTriggerManual")
                            }
                            ComposeListRow(
                                title = rule.name.ifEmpty { env.text("automationRuleFallbackName") },
                                subtitle = "$triggerLabel · " +
                                    env.template("automationPriorityShort", mapOf("value" to rule.priority)) +
                                    " · " + env.template("automationActionCount", mapOf("value" to rule.actions.size)),
                                colors = env.colors,
                                textScale = env.textScale,
                                styles = env.styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingGlyph = if (rule.triggerType == "schedule") {
                                    ComposeGlyphs.CLOCK
                                } else {
                                    ComposeGlyphs.AUTOMATION
                                },
                                onPressedChange = onPressedChange,
                                onClick = { launchAutomationPage("automationEdit", rule.id) },
                                trailing = {
                                    ComposeSwitch(
                                        value = rule.enabled,
                                        colors = env.colors,
                                        onChanged = { value ->
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    store.setRuleEnabled(rule.id, value)
                                                    runCatching { ScheduleController.syncNext(applicationContext) }
                                                }
                                                reload()
                                            }
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
                AutomationRowsSection(
                    title = env.text("automationSettingsSection"),
                    count = 5,
                    env = env,
                ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    when (index) {
                        0 -> AutomationNavRow(
                            title = env.text("odTitle"),
                            glyph = ComposeGlyphs.WIFI,
                            subtitle = if (currentConfig.onDemand) {
                                env.text("odAllowlist") + " · " +
                                    env.template("configItemCount", mapOf("count" to currentConfig.ssidRules.size))
                            } else {
                                null
                            },
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            env = env,
                            onPressedChange = onPressedChange,
                            onClick = { launchAutomationPage("onDemand") },
                        )
                        1 -> AutomationNavRow(
                            title = env.text("profilesTitle"),
                            glyph = ComposeGlyphs.FILE_TEXT,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            env = env,
                            onPressedChange = onPressedChange,
                            onClick = { launchAutomationPage("profiles") },
                        )
                        2 -> AutomationNavRow(
                            title = env.text("timetableTitle"),
                            glyph = ComposeGlyphs.CALENDAR,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            env = env,
                            onPressedChange = onPressedChange,
                            onClick = { launchAutomationPage("timetable") },
                        )
                        3 -> AutomationNavRow(
                            title = env.text("netProfileTitle"),
                            glyph = ComposeGlyphs.BROADCAST,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            env = env,
                            onPressedChange = onPressedChange,
                            onClick = { openFlutterRoute(this@AutomationActivity, "/network/profiles") },
                        )
                        else -> ComposeListRow(
                            title = env.text("automationExternalTitle"),
                            colors = env.colors,
                            textScale = env.textScale,
                            styles = env.styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = ComposeGlyphs.SHIELD_LOCK,
                            contentPaddingEnd = 8f,
                            onPressedChange = onPressedChange,
                            onClick = {
                                val next = !currentExternal
                                setExternalAutomationEnabled(applicationContext, next)
                                externalEnabled = next
                                revision += 1
                            },
                            trailing = {
                                ComposeSwitch(
                                    value = currentExternal,
                                    colors = env.colors,
                                    onChanged = { value ->
                                        setExternalAutomationEnabled(applicationContext, value)
                                        externalEnabled = value
                                        revision += 1
                                    },
                                )
                            },
                        )
                    }
                }
                val eventList = currentEvents
                if (eventList != null) {
                    val shown = if (eventList.isEmpty()) listOf<AutomationEventRecord?>(null) else eventList.take(30)
                    AutomationRowsSection(
                        title = env.text("automationHistory"),
                        count = shown.size,
                        env = env,
                    ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        val event = shown[index]
                        if (event == null) {
                            ComposeListRow(
                                title = env.text("automationHistoryEmpty"),
                                colors = env.colors,
                                textScale = env.textScale,
                                styles = env.styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingGlyph = ComposeGlyphs.CLOCK,
                                onPressedChange = onPressedChange,
                            )
                        } else {
                            ComposeListRow(
                                title = "${formatEventTimestamp(event.ts)} · ${event.event}",
                                subtitle = event.outcome.ifEmpty { event.ruleId },
                                colors = env.colors,
                                textScale = env.textScale,
                                styles = env.styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingGlyph = ComposeGlyphs.CIRCLE_CHECK,
                                onPressedChange = onPressedChange,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun formatEventTimestamp(ts: Long): String =
        SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(ts))

    private fun externalAutomationEnabled(context: Context): Boolean =
        context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_EXTERNAL_ENABLED, false)

    private fun setExternalAutomationEnabled(context: Context, value: Boolean) {
        context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_EXTERNAL_ENABLED, value)
            .apply()
    }

    companion object {
        private const val UI_PREFS = "dns_vpn_prefs"
        private const val KEY_EXTERNAL_ENABLED = "external_automation_enabled"
    }
}

@Composable
private fun AutomationOverview(
    total: Int,
    enabled: Int,
    env: AutomationEnv,
    onCreate: () -> Unit,
) {
    val empty = total == 0
    val accent = when {
        empty -> env.colors.primary
        enabled > 0 -> env.colors.success
        else -> env.colors.onSurfaceVariant
    }
    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        ComposeCard(
            colors = env.colors,
            modifier = Modifier.fillMaxWidth(),
            padding = PaddingValues(start = 16.dp, top = 16.dp, end = 12.dp, bottom = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ComposeIconBadge(
                    glyph = if (empty) ComposeGlyphs.AUTOMATION else ComposeGlyphs.LIST_DETAILS,
                    color = accent.copy(alpha = 0.14f),
                    foregroundColor = accent,
                    styles = env.styles,
                    size = 44f,
                    glyphSize = 22f,
                )
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ComposeText(
                        text = if (empty) {
                            env.text("automationOverviewEmptyTitle")
                        } else {
                            env.template(
                                "automationOverviewSummary",
                                mapOf("total" to total, "enabled" to enabled),
                            )
                        },
                        style = env.styles.cardTitle(env.textScale, env.colors.onSurface),
                    )
                    ComposeText(
                        text = if (empty) {
                            env.text("automationOverviewEmptyHint")
                        } else {
                            env.text("automationOverviewHint")
                        },
                        style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant),
                    )
                }
                if (empty) {
                    AutomationTextButton(
                        label = env.text("automationAdd"),
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        onClick = onCreate,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AutomationNavRow(
    title: String,
    glyph: Int,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    env: AutomationEnv,
    onPressedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    ComposeListRow(
        title = title,
        subtitle = subtitle,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        leadingGlyph = glyph,
        onPressedChange = onPressedChange,
        onClick = onClick,
        trailing = {
            TablerIcon(
                glyph = ComposeGlyphs.CHEVRON_RIGHT,
                size = 18f,
                color = env.colors.onSurfaceVariant,
                styles = env.styles,
            )
        },
    )
}
