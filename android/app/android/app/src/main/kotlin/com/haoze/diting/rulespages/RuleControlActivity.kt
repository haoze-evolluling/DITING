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
import androidx.compose.ui.Modifier
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.rootpages.openFlutterRoute
import kotlinx.coroutines.launch

/** 「规则控制」页面。 */
class RuleControlActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = RulesUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        setContent {
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            var state by remember { mutableStateOf<RuleControlState?>(null) }

            fun load() {
                scope.launch {
                    val result = RulesPageChannel.request("ruleControl.load")
                    if (result.isNotEmpty()) state = RuleControlState.from(result)
                }
            }

            LaunchedEffect(Unit) { load() }
            RulesOnResume { load() }
            BackHandler(enabled = true) { finish() }

            RulesPageShell(
                ui = ui,
                title = ui.text("hubRuleControl"),
                notice = notice,
                onBack = { finish() },
            ) { env ->
                val current = state
                RulesScrollPage(
                    listTopPadding = env.listTopPadding,
                    bottomSpace = env.bottomSpace,
                ) {
                    if (current != null) {
                        val blockModeLabel = when (current.blockMode) {
                            "nodata" -> env.text("blockResponseNodata")
                            "refused" -> env.text("blockResponseRefused")
                            "zero_address" -> env.text("blockResponseZeroAddress")
                            else -> env.text("blockResponseNxdomain")
                        }
                        val urlSubtitle = when {
                            !current.caReady -> env.text("ruleControlUrlNotReadyCa")
                            !current.httpInspectionEnabled -> env.text("ruleControlUrlNotReadyInspection")
                            current.inspectionAppsCount == 0 -> env.text("ruleControlUrlNotReadyApps")
                            !current.domainRules -> env.text("ruleControlUrlPaused")
                            else -> env.text("ruleControlUrlRunning")
                        }
                        RulesRowsSection(
                            title = env.text("ruleControlFilterSection"),
                            count = if (current.withTunnel) 2 else 1,
                            env = env,
                        ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            if (index == 0) {
                                RulesSwitchRow(
                                    title = env.text("ruleControlDomainRules"),
                                    subtitle = if (current.domainRules) {
                                        env.text("ruleControlDomainRulesOn")
                                    } else {
                                        env.text("ruleControlDomainRulesOff")
                                    },
                                    value = current.domainRules,
                                    onChanged = { value ->
                                        state = current.copy(domainRules = value)
                                        scope.launch {
                                            RulesPageChannel.request(
                                                "ruleControl.setDomainRulesEnabled",
                                                mapOf("value" to value),
                                            )
                                        }
                                    },
                                    leadingGlyph = ComposeGlyphs.LIST_DETAILS,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                )
                            } else {
                                RulesNavRow(
                                    title = env.text("ruleControlUrlRules"),
                                    subtitle = urlSubtitle,
                                    leadingGlyph = ComposeGlyphs.TARGET,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = { openFlutterRoute(this@RuleControlActivity, "/hub/https-inspection") },
                                    trailing = {
                                        RulesTextTrailing(
                                            text = if (
                                                current.httpInspectionEnabled &&
                                                current.addressRulesEnabled &&
                                                current.caReady
                                            ) {
                                                env.text("stateRunning")
                                            } else {
                                                env.text("ruleControlNotReady")
                                            },
                                            env = env,
                                        )
                                    },
                                )
                            }
                        }
                        RulesRowsSection(
                            title = env.text("ruleControlDiagnosticsSection"),
                            count = 2,
                            env = env,
                        ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            if (index == 0) {
                                RulesNavRow(
                                    title = env.text("ruleTestTitle"),
                                    leadingGlyph = ComposeGlyphs.SEARCH,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = { launchRulesPage("ruleTest") },
                                )
                            } else {
                                RulesNavRow(
                                    title = env.text("hitRankingTitle"),
                                    leadingGlyph = ComposeGlyphs.TROPHY,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = { openFlutterRoute(this@RuleControlActivity, "/logs/hit-ranking") },
                                )
                            }
                        }
                        RulesRowsSection(
                            title = env.text("ruleControlControlSection"),
                            count = 2,
                            env = env,
                        ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            if (index == 0) {
                                RulesNavRow(
                                    title = env.text("blockPauseTitle"),
                                    leadingGlyph = ComposeGlyphs.PLAYER_PAUSE,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = { launchRulesPage("blockPause") },
                                )
                            } else {
                                RulesNavRow(
                                    title = env.text("ruleControlBlockResponse"),
                                    subtitle = if (current.dynamicBlockEnabled) {
                                        env.template(
                                            "ruleControlDynamicSummary",
                                            mapOf("mode" to blockModeLabel),
                                        )
                                    } else {
                                        blockModeLabel
                                    },
                                    leadingGlyph = ComposeGlyphs.BAN,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = { launchRulesPage("blockResponse") },
                                )
                            }
                        }
                        RulesRowsSection(
                            title = env.text("ruleControlDomainSection"),
                            count = 3,
                            env = env,
                        ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            when (index) {
                                0 -> RulesNavRow(
                                    title = env.text("hubBlocklist"),
                                    leadingGlyph = ComposeGlyphs.SHIELD,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = { launchRulesPage("rules", kind = "block") },
                                )
                                1 -> RulesNavRow(
                                    title = env.text("hubAllowlist"),
                                    leadingGlyph = ComposeGlyphs.ROSETTE_DISCOUNT_CHECK,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = { launchRulesPage("rules", kind = "allow") },
                                )
                                else -> RulesNavRow(
                                    title = env.text("hubRewrite"),
                                    leadingGlyph = ComposeGlyphs.ARROWS_EXCHANGE,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = { launchRulesPage("rules", kind = "rewrite") },
                                )
                            }
                        }
                        RulesRowsSection(
                            title = env.text("hubModuleMore"),
                            count = 1,
                            env = env,
                        ) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            RulesNavRow(
                                title = env.text("automationTitle"),
                                leadingGlyph = ComposeGlyphs.AUTOMATION,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                env = env,
                                onPressedChange = onPressedChange,
                                onClick = { openFlutterRoute(this@RuleControlActivity, "/automation") },
                            )
                        }
                        RulesSectionGap()
                    }
                }
            }
        }
    }
}
