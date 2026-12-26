package com.haoze.diting.automation

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.composeBundlePayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** 「分时规则」时间表页面。 */
class TimetableActivity : ComponentActivity() {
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

            fun reload() {
                scope.launch {
                    rules = withContext(Dispatchers.IO) { store.rules() }
                }
            }

            rememberOnResume { reload() }
            BackHandler(enabled = true) { finish() }
            AutomationPageShell(
                ui = base,
                title = base.text("timetableTitle"),
                notice = notice,
                onBack = { finish() },
                actions = { env ->
                    AutomationIconButton(
                        glyph = ComposeGlyphs.PLUS,
                        tooltip = env.text("timetableAdd"),
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                    ) { launchAutomationPage("automationEdit", "new") }
                },
            ) { env ->
                val list = rules ?: return@AutomationPageShell
                val scheduled = list.filter { it.triggerType == "schedule" }
                if (scheduled.isEmpty()) return@AutomationPageShell
                for (iso in 1..7) {
                    val dayRules = scheduled.filter { rule -> windowOf(rule).days.contains(iso) }
                    val label = env.text("weekdayNarrow$iso")
                    val count = if (dayRules.isEmpty()) 1 else dayRules.size
                    AutomationRowsSection(
                        title = label,
                        count = count,
                        env = env,
                    ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        if (dayRules.isEmpty()) {
                            ComposeListRow(
                                title = "—",
                                colors = env.colors,
                                textScale = env.textScale,
                                styles = env.styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingGlyph = ComposeGlyphs.CALENDAR,
                                onPressedChange = onPressedChange,
                            )
                        } else {
                            val rule = dayRules[index]
                            val window = windowOf(rule)
                            ComposeListRow(
                                title = rule.name.ifEmpty { env.text("automationRuleFallbackName") },
                                subtitle = "${clock(window.startMin)} – ${clock(window.endMin)}",
                                colors = env.colors,
                                textScale = env.textScale,
                                styles = env.styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingGlyph = ComposeGlyphs.BAN,
                                onPressedChange = onPressedChange,
                            )
                        }
                    }
                }
            }
        }
    }

    private data class ScheduleWindow(
        val days: List<Int>,
        val startMin: Int,
        val endMin: Int,
    )

    private fun windowOf(rule: AutomationRuleRecord): ScheduleWindow {
        val trigger = rule.spec.optJSONObject("trigger")
        val raw = trigger?.optJSONObject("window")
        if (raw != null) {
            val daysArray = raw.optJSONArray("days")
            val days = ArrayList<Int>()
            if (daysArray != null) {
                for (i in 0 until daysArray.length()) {
                    val value = daysArray.opt(i)
                    if (value is Number) days.add(value.toInt())
                }
            }
            return ScheduleWindow(
                days = days,
                startMin = raw.optInt("startMin", 0),
                endMin = raw.optInt("endMin", 24 * 60),
            )
        }
        return ScheduleWindow(emptyList(), 0, 24 * 60)
    }

    private fun clock(minutes: Int): String {
        val hour = minutes / 60
        val minute = minutes % 60
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }
}
