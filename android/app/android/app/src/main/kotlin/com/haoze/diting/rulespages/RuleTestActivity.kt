package com.haoze.diting.rulespages

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposePopupSelectButton
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.composeBundlePayload
import kotlinx.coroutines.launch

/** 「规则检测」页面。 */
class RuleTestActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = RulesUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        setContent {
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            var domain by remember { mutableStateOf(ui.domain.orEmpty().trim()) }
            var qtype by remember { mutableStateOf(1) }
            var loading by remember { mutableStateOf(false) }
            var result by remember { mutableStateOf<RuleTestResult?>(null) }
            var error by remember { mutableStateOf<String?>(null) }

            fun looksLikeDomain(value: String): Boolean {
                if (value.isEmpty() || value.length > 253 || value.contains(' ')) return false
                return value.contains('.') && !value.startsWith('.') && !value.endsWith('.')
            }

            fun run() {
                val target = domain.trim()
                if (!looksLikeDomain(target)) {
                    error = ui.text("ruleTestInvalidDomain")
                    result = null
                    return
                }
                loading = true
                error = null
                scope.launch {
                    val response = RulesPageChannel.request(
                        "ruleTest.check",
                        mapOf("domain" to target, "qtype" to qtype),
                    )
                    loading = false
                    val message = response.strOrNull("error")
                    if (message != null) {
                        error = message
                        result = null
                    } else {
                        result = RuleTestResult.from(response)
                    }
                }
            }

            LaunchedEffect(Unit) {
                if (domain.isNotEmpty()) run()
            }
            BackHandler(enabled = true) { finish() }

            RulesPageShell(
                ui = ui,
                title = ui.text("ruleTestTitle"),
                notice = notice,
                onBack = { finish() },
            ) { env ->
                RulesScrollPage(
                    listTopPadding = env.listTopPadding,
                    bottomSpace = env.bottomSpace,
                ) {
                    RulesPaddedCard(env = env) {
                        Column(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RulesLabeledField(
                                label = env.text("ruleTestDomainLabel"),
                                value = domain,
                                onValueChange = { domain = it },
                                env = env,
                                hint = env.text("ruleTestDomainHint"),
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Search,
                                sensitive = true,
                                autocorrect = false,
                                onSubmitted = { run() },
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ComposeText(
                                    text = env.text("toolRecordType"),
                                    style = env.styles.rowTitle(env.textScale, env.colors.onSurface),
                                )
                                Spacer(Modifier.width(8.dp))
                                ComposePopupSelectButton(
                                    value = qtype,
                                    items = listOf(1 to "A", 28 to "AAAA"),
                                    onChanged = { qtype = it },
                                    colors = env.colors,
                                    textScale = env.textScale,
                                    styles = env.styles,
                                )
                                Spacer(Modifier.weight(1f))
                                RulesFilledButton(
                                    label = env.text("ruleTestRun"),
                                    env = env,
                                    onClick = if (loading) null else ({ run() }),
                                )
                            }
                        }
                    }
                    error?.let { message ->
                        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            ComposeText(
                                text = message,
                                style = env.styles.body(env.textScale, env.colors.error),
                            )
                        }
                    }
                    val current = result
                    if (current != null) {
                        RulesPaddedCard(env = env) {
                            RuleTestResultCard(result = current, env = env)
                        }
                    } else if (error == null) {
                        RulesPaddedCard(env = env) {
                            ComposeText(
                                text = env.text("ruleTestEmptyHint"),
                                style = env.styles.body(env.textScale, env.colors.onSurface),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RuleTestResultCard(
    result: RuleTestResult,
    env: RulesEnv,
) {
    val (label, color) = when (result.action) {
        "block" -> env.text("ruleTestActionBlock") to env.colors.error
        "allow" -> env.text("ruleTestActionAllow") to env.colors.success
        else -> env.text("ruleTestActionPass") to env.colors.success
    }
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ComposeText(
            text = env.text("ruleTestResultTitle"),
            style = env.styles.rowTitle(env.textScale, env.colors.onSurface),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            TablerIcon(
                glyph = if (result.blocked) ComposeGlyphs.BAN else ComposeGlyphs.CIRCLE_CHECK,
                size = 20f,
                color = color,
                styles = env.styles,
            )
            Spacer(Modifier.width(8.dp))
            ComposeText(
                text = label,
                style = env.styles.rowTitle(env.textScale, color),
            )
        }
        result.matchedRule?.let { matched ->
            RuleTestResultRow(
                label = env.text("ruleTestMatchedRule"),
                value = matched,
                env = env,
            )
        }
        if (result.reason.isNotEmpty()) {
            RuleTestResultRow(
                label = env.text("ruleTestReason"),
                value = result.reason,
                env = env,
            )
        }
        val rewrite = result.rewrite
        if (rewrite != null && !rewrite.isEmpty) {
            RuleTestResultRow(
                label = env.text("ruleTestRewriteTitle"),
                value = rewrite.entries.joinToString("\n"),
                env = env,
            )
        } else {
            RuleTestResultRow(
                label = env.text("ruleTestRewriteTitle"),
                value = env.text("ruleTestNoRewrite"),
                env = env,
            )
        }
    }
}

@Composable
private fun RuleTestResultRow(
    label: String,
    value: String,
    env: RulesEnv,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.width(96.dp)) {
            ComposeText(
                text = label,
                style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant),
            )
        }
        Box(Modifier.weight(1f)) {
            ComposeText(
                text = value,
                style = env.styles.body(env.textScale, env.colors.onSurface),
            )
        }
    }
}
