package com.haoze.diting.automation

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeChipRow
import com.haoze.diting.composeshared.ComposeFilterPill
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.composeBundlePayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** 新建/编辑自动化规则页面。 */
class AutomationEditActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = AutomationUiState.fromPayload(composeBundlePayload(intent.extras))
        val store = AutomationStore(applicationContext)
        val ruleId = base.ruleId ?: "new"
        val isNew = ruleId == "new"
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(base.chrome.colors.page.toArgb()))
        setContent {
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            var loaded by remember { mutableStateOf(false) }
            var name by remember { mutableStateOf("") }
            var priority by remember { mutableStateOf("100") }
            var start by remember { mutableStateOf("09:00") }
            var end by remember { mutableStateOf("23:00") }
            var minutes by remember { mutableStateOf("60") }
            var trigger by remember { mutableStateOf("manual") }
            var match by remember { mutableStateOf("all") }
            var networkTypes by remember { mutableStateOf(setOf("wifi")) }
            var pause by remember { mutableStateOf(false) }

            LaunchedEffect(ruleId) {
                if (!isNew) {
                    val rule = withContext(Dispatchers.IO) { store.rule(ruleId) }
                    if (rule != null) {
                        name = rule.name
                        priority = rule.priority.toString()
                        match = rule.match
                        trigger = if (rule.triggerType == "schedule" || rule.triggerType == "network") {
                            rule.triggerType
                        } else {
                            "manual"
                        }
                        val window = rule.spec.optJSONObject("trigger")?.optJSONObject("window")
                        if (window != null) {
                            start = minutesToClock(window.optInt("startMin", 540))
                            end = minutesToClock(window.optInt("endMin", 1380))
                        }
                        for (condition in rule.conditions) {
                            if (condition.optString("type") == "network") {
                                val types = condition.optJSONArray("types") ?: continue
                                val values = LinkedHashSet<String>()
                                for (i in 0 until types.length()) {
                                    types.optString(i).takeIf { it.isNotEmpty() }?.let { values.add(it) }
                                }
                                networkTypes = values
                            }
                        }
                        for (action in rule.actions) {
                            if (action.optString("type") == "pause") {
                                pause = true
                                minutes = action.optInt("minutes", 60).toString()
                            }
                        }
                    }
                }
                loaded = true
            }

            fun save() {
                val actions = JSONArray()
                if (pause) {
                    val parsed = minutes.trim().toIntOrNull() ?: 60
                    actions.put(
                        JSONObject()
                            .put("type", "pause")
                            .put("minutes", parsed.coerceIn(1, 24 * 60)),
                    )
                }
                val triggerObj = JSONObject().put("type", trigger)
                if (trigger == "schedule") {
                    val days = JSONArray()
                    for (day in 1..7) days.put(day)
                    triggerObj.put(
                        "window",
                        JSONObject()
                            .put("days", days)
                            .put("startMin", parseClock(start))
                            .put("endMin", parseClock(end)),
                    )
                }
                val conditions = JSONArray()
                if (trigger == "network" && networkTypes.isNotEmpty()) {
                    val types = JSONArray()
                    for (type in networkTypes) types.put(type)
                    conditions.put(JSONObject().put("type", "network").put("types", types))
                }
                val spec = JSONObject()
                    .put("trigger", triggerObj)
                    .put("conditions", conditions)
                    .put("actions", actions)
                scope.launch {
                    withContext(Dispatchers.IO) {
                        val now = System.currentTimeMillis()
                        val existing = if (isNew) null else store.rule(ruleId)
                        val record = AutomationRuleRecord(
                            id = if (isNew) AutomationStore.newId("rule") else ruleId,
                            name = name.trim(),
                            enabled = existing?.enabled ?: true,
                            priority = priority.trim().toIntOrNull() ?: 100,
                            match = match,
                            spec = spec,
                            lastRunAt = existing?.lastRunAt ?: 0L,
                            createdAt = existing?.createdAt ?: now,
                            updatedAt = now,
                        )
                        store.saveRule(record)
                        runCatching { ScheduleController.syncNext(applicationContext) }
                    }
                    finish()
                }
            }

            BackHandler(enabled = true) { finish() }
            AutomationPageShell(
                ui = base,
                title = base.text(if (isNew) "automationNewTitle" else "automationEditTitle"),
                notice = notice,
                onBack = { finish() },
                actions = { env ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isNew) {
                            AutomationIconButton(
                                glyph = ComposeGlyphs.MINUS,
                                tooltip = env.text("automationDelete"),
                                colors = env.colors,
                                textScale = env.textScale,
                                styles = env.styles,
                            ) {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        store.deleteRule(ruleId)
                                        runCatching { ScheduleController.syncNext(applicationContext) }
                                    }
                                    finish()
                                }
                            }
                        }
                        AutomationTextButton(
                            label = env.text("automationSave"),
                            colors = env.colors,
                            textScale = env.textScale,
                            styles = env.styles,
                            onClick = if (loaded) ({ save() }) else null,
                        )
                    }
                },
            ) { env ->
                AutomationPaddedCard(env) {
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        AutomationLabeledInputField(
                            label = env.text("automationRuleName"),
                            value = name,
                            onValueChange = { name = it },
                            env = env,
                        )
                        AutomationLabeledInputField(
                            label = env.text("automationPriority"),
                            value = priority,
                            onValueChange = { priority = it },
                            env = env,
                            keyboardType = KeyboardType.Number,
                        )
                    }
                }
                AutomationCardSection(
                    title = env.text("automationTrigger"),
                    env = env,
                    trailing = {
                        AutomationPopupSelectButton(
                            value = trigger,
                            items = listOf(
                                "manual" to env.text("automationTriggerManual"),
                                "schedule" to env.text("automationTriggerSchedule"),
                                "network" to env.text("automationTriggerNetwork"),
                            ),
                            onChanged = { trigger = it },
                            env = env,
                        )
                    },
                ) {
                    TriggerDetail(
                        trigger = trigger,
                        start = start,
                        end = end,
                        onStart = { start = it },
                        onEnd = { end = it },
                        networkTypes = networkTypes,
                        onToggleNetwork = { type ->
                            networkTypes = LinkedHashSet(networkTypes).apply {
                                if (contains(type)) remove(type) else add(type)
                            }
                        },
                        env = env,
                    )
                }
                AutomationCardSection(
                    title = env.text("automationMatch"),
                    env = env,
                ) {
                    AutomationOptionsRow(
                        title = env.text("automationMatch"),
                        value = match,
                        options = listOf("all", "any"),
                        optionLabel = { value ->
                            if (value == "any") env.text("automationMatchAny") else env.text("automationMatchAll")
                        },
                        onSelected = { match = it },
                        topRadius = 0f,
                        bottomRadius = 0f,
                        separatorVisible = false,
                        env = env,
                        leadingGlyph = ComposeGlyphs.LIST_DETAILS,
                        contentPaddingStart = 0f,
                        contentPaddingEnd = 0f,
                    )
                }
                AutomationCardSection(
                    title = env.text("automationActions"),
                    env = env,
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        ComposeListRow(
                            title = env.text("automationActionPause"),
                            colors = env.colors,
                            textScale = env.textScale,
                            styles = env.styles,
                            topRadius = 0f,
                            bottomRadius = 0f,
                            separatorVisible = false,
                            contentPaddingStart = 0f,
                            contentPaddingEnd = 0f,
                            onClick = { pause = !pause },
                            trailing = {
                                com.haoze.diting.composeshared.ComposeSwitch(
                                    value = pause,
                                    colors = env.colors,
                                    onChanged = { pause = it },
                                )
                            },
                        )
                        if (pause) {
                            AutomationLabeledInputField(
                                label = env.text("automationMinutes"),
                                value = minutes,
                                onValueChange = { minutes = it },
                                env = env,
                                keyboardType = KeyboardType.Number,
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }

    companion object {
        private fun parseClock(text: String): Int {
            val parts = text.trim().split(':')
            val hour = (parts.getOrNull(0)?.toIntOrNull() ?: 0).coerceIn(0, 23)
            val minute = (if (parts.size > 1) parts[1].toIntOrNull() ?: 0 else 0).coerceIn(0, 59)
            return hour * 60 + minute
        }

        private fun minutesToClock(minutes: Int): String {
            val hour = minutes / 60
            val minute = minutes % 60
            return String.format(Locale.US, "%02d:%02d", hour, minute)
        }
    }
}

@Composable
private fun TriggerDetail(
    trigger: String,
    start: String,
    end: String,
    onStart: (String) -> Unit,
    onEnd: (String) -> Unit,
    networkTypes: Set<String>,
    onToggleNetwork: (String) -> Unit,
    env: AutomationEnv,
) {
    if (trigger == "schedule") {
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                AutomationLabeledInputField(
                    label = env.text("automationScheduleStart"),
                    value = start,
                    onValueChange = onStart,
                    env = env,
                    hint = "HH:mm",
                )
            }
            Column(Modifier.weight(1f)) {
                AutomationLabeledInputField(
                    label = env.text("automationScheduleEnd"),
                    value = end,
                    onValueChange = onEnd,
                    env = env,
                    hint = "HH:mm",
                )
            }
        }
    } else if (trigger == "network") {
        Spacer(Modifier.height(12.dp))
        ComposeChipRow(colors = env.colors) {
            for (type in listOf("wifi", "cellular", "ethernet")) {
                ComposeFilterPill(
                    label = type,
                    selected = type in networkTypes,
                    colors = env.colors,
                    textScale = env.textScale,
                    styles = env.styles,
                    onClick = { onToggleNetwork(type) },
                    raisedColor = env.colors.block,
                )
            }
        }
    }
}
