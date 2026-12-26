package com.haoze.diting.rulespages

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.composeBundlePayload
import kotlinx.coroutines.launch

/** 「拦截响应」页面。 */
class BlockResponseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = RulesUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        setContent {
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            val dialogEnv = rememberRulesDialogEnv(ui)
            var state by remember { mutableStateOf<BlockResponseState?>(null) }
            var editing by remember { mutableStateOf(false) }

            fun load() {
                scope.launch {
                    val result = RulesPageChannel.request("blockResponse.load")
                    if (result.isNotEmpty()) state = BlockResponseState.from(result)
                }
            }

            LaunchedEffect(Unit) { load() }
            RulesOnResume { load() }
            BackHandler(enabled = true) { finish() }

            RulesPageShell(
                ui = ui,
                title = ui.text("ruleControlBlockResponse"),
                notice = notice,
                onBack = { finish() },
            ) { env ->
                val current = state
                RulesScrollPage(
                    listTopPadding = env.listTopPadding,
                    bottomSpace = env.bottomSpace,
                ) {
                    if (current != null) {
                        val modeLabel: (String) -> String = { mode ->
                            env.text(
                                when (mode) {
                                    "nodata" -> "blockResponseNodata"
                                    "refused" -> "blockResponseRefused"
                                    "zero_address" -> "blockResponseZeroAddress"
                                    else -> "blockResponseNxdomain"
                                },
                            )
                        }
                        RulesRowsSection(
                            title = env.text("blockResponseFixedSection"),
                            count = 1,
                            env = env,
                        ) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            RulesOptionsRow(
                                title = env.text("blockResponseFixedSection"),
                                value = current.mode,
                                options = listOf("nxdomain", "nodata", "refused", "zero_address"),
                                optionLabel = modeLabel,
                                onSelected = { mode ->
                                    state = current.copy(mode = mode)
                                    scope.launch {
                                        RulesPageChannel.request(
                                            "blockResponse.setMode",
                                            mapOf("mode" to mode),
                                        )
                                    }
                                },
                                leadingGlyph = ComposeGlyphs.BAN,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                env = env,
                                onPressedChange = onPressedChange,
                            )
                        }
                        RulesRowsSection(
                            title = env.text("blockResponseDynamicSection"),
                            count = 2,
                            env = env,
                        ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            if (index == 0) {
                                RulesSwitchRow(
                                    title = env.text("blockResponseEnableDynamic"),
                                    value = current.enabled,
                                    onChanged = { enabled ->
                                        state = current.copy(enabled = enabled)
                                        scope.launch {
                                            RulesPageChannel.request(
                                                "blockResponse.setEnabled",
                                                mapOf("enabled" to enabled),
                                            )
                                        }
                                    },
                                    leadingGlyph = ComposeGlyphs.SHIELD_BOLT,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                )
                            } else {
                                RulesNavRow(
                                    title = env.text("blockResponseParameters"),
                                    subtitle = env.template(
                                        "blockResponseParamsSummary",
                                        mapOf(
                                            "threshold" to current.threshold,
                                            "window" to current.window,
                                            "duration" to current.duration,
                                        ),
                                    ),
                                    leadingGlyph = ComposeGlyphs.ADJUSTMENTS,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = if (current.enabled) ({ editing = true }) else null,
                                )
                            }
                        }
                        RulesSectionGap()
                    }
                }
            }

            if (editing && state != null) {
                val current = state!!
                RulesDynamicParamsDialog(
                    thresholdInitial = current.threshold,
                    windowInitial = current.window,
                    durationInitial = current.duration,
                    env = dialogEnv,
                    onConfirm = { threshold, window, duration ->
                        editing = false
                        state = current.copy(
                            enabled = true,
                            threshold = threshold,
                            window = window,
                            duration = duration,
                        )
                        scope.launch {
                            RulesPageChannel.request(
                                "blockResponse.setPolicy",
                                mapOf(
                                    "enabled" to true,
                                    "threshold" to threshold,
                                    "window" to window,
                                    "duration" to duration,
                                ),
                            )
                        }
                    },
                    onDismiss = { editing = false },
                )
            }
        }
    }
}
