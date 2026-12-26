package com.haoze.diting.rulespages

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeNoticeDialog
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeStatItem
import com.haoze.diting.composeshared.ComposeStatStrip
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.composeBundlePayload
import kotlinx.coroutines.launch

private data class ParsedRuleLines(
    val accepted: List<String>,
    val duplicated: List<String>,
    val rejected: List<String>,
)

private fun parseRuleLines(text: String, existing: Set<String>): ParsedRuleLines {
    val accepted = mutableListOf<String>()
    val duplicated = mutableListOf<String>()
    val rejected = mutableListOf<String>()
    val seen = existing.toMutableSet()
    for (raw in text.split('\n')) {
        val line = raw.trim()
        if (line.isEmpty()) continue
        if (line.contains("#@#")) {
            rejected.add(line)
            continue
        }
        if (!seen.add(line)) {
            duplicated.add(line)
            continue
        }
        accepted.add(line)
    }
    return ParsedRuleLines(accepted, duplicated, rejected)
}

/** 「批量添加规则」页面。 */
class BatchEditorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = RulesUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        setContent {
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            var kind by remember { mutableStateOf("block") }
            var text by remember { mutableStateOf("") }
            var existing by remember { mutableStateOf<Set<String>>(emptySet()) }

            fun loadExisting(targetKind: String) {
                scope.launch {
                    val result = RulesPageChannel.request("rules.load", mapOf("kind" to targetKind))
                    existing = result.mapList("rules").map { it.str("pattern") }.toSet()
                }
            }

            LaunchedEffect(Unit) { loadExisting(kind) }
            BackHandler(enabled = true) { finish() }

            val kindTitle: (String) -> String = { value ->
                ui.text(
                    when (value) {
                        "allow" -> "ruleKindAllowTitle"
                        "rewrite" -> "ruleKindRewriteTitle"
                        else -> "ruleKindBlockTitle"
                    },
                )
            }
            val parsed = parseRuleLines(text, existing)
            val canSubmit = parsed.accepted.isNotEmpty()

            fun submit() {
                if (!canSubmit) return
                val accepted = parsed.accepted
                val duplicated = parsed.duplicated
                val rejected = parsed.rejected
                val currentKind = kind
                scope.launch {
                    val result = RulesPageChannel.request(
                        "rules.import",
                        mapOf("kind" to currentKind, "patterns" to accepted),
                    )
                    val count = result.int("result")
                    text = ""
                    val lines = buildList {
                        add(
                            ui.template(
                                "ruleBatchImported",
                                mapOf("kindTitle" to kindTitle(currentKind), "count" to count),
                            ),
                        )
                        if (duplicated.isNotEmpty()) {
                            add(
                                ui.template(
                                    "ruleBatchSkippedDuplicates",
                                    mapOf("count" to duplicated.size),
                                ),
                            )
                        }
                        if (rejected.isNotEmpty()) {
                            add(
                                ui.template(
                                    "ruleBatchAllowRejected",
                                    mapOf("count" to rejected.size),
                                ),
                            )
                        }
                    }
                    notice.showDialog(
                        ComposeNoticeDialog(
                            title = ui.text("batchImportDone"),
                            body = lines.joinToString("\n"),
                            confirmLabel = ui.text("uiSubmit"),
                            onConfirm = { finish() },
                        ),
                    )
                }
            }

            RulesPageShell(
                ui = ui,
                title = ui.text("batchAddTitle"),
                notice = notice,
                onBack = { finish() },
            ) { env ->
                RulesScrollPage(
                    listTopPadding = env.listTopPadding + 8f,
                    bottomSpace = env.bottomSpace + 16f,
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        ComposeSectionHeader(
                            title = env.text("batchTarget"),
                            colors = env.colors,
                            textScale = env.textScale,
                            styles = env.styles,
                        )
                        ComposeCardList(count = 1, colors = env.colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            RulesOptionsRow(
                                title = env.text("batchTargetTable"),
                                value = kind,
                                options = listOf("block", "allow", "rewrite"),
                                optionLabel = kindTitle,
                                onSelected = { next ->
                                    kind = next
                                    loadExisting(next)
                                },
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                env = env,
                                onPressedChange = onPressedChange,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        RulesBatchTextArea(
                            value = text,
                            onValueChange = { text = it },
                            hint = env.text("batchPlaceholder"),
                            env = env,
                        )
                        Spacer(Modifier.height(12.dp))
                        ComposeCard(colors = env.colors, modifier = Modifier.fillMaxWidth()) {
                            ComposeStatStrip(
                                stats = listOf(
                                    ComposeStatItem(
                                        label = env.text("batchImportable"),
                                        value = parsed.accepted.size.toString(),
                                        color = env.colors.success,
                                    ),
                                    ComposeStatItem(
                                        label = env.text("batchDuplicated"),
                                        value = parsed.duplicated.size.toString(),
                                        color = env.colors.warning,
                                    ),
                                    ComposeStatItem(
                                        label = env.text("batchInvalid"),
                                        value = parsed.rejected.size.toString(),
                                        color = if (parsed.rejected.isEmpty()) null else env.colors.destructive,
                                    ),
                                ),
                                colors = env.colors,
                                textScale = env.textScale,
                                styles = env.styles,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        RulesTonalButton(
                            label = env.template(
                                "ruleBatchImportCount",
                                mapOf("count" to parsed.accepted.size),
                            ),
                            env = env,
                            onClick = if (canSubmit) ({ submit() }) else null,
                            modifier = Modifier.fillMaxWidth(),
                            background = env.colors.card,
                        )
                        if (parsed.rejected.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            RulesCard(
                                colors = env.colors,
                                error = true,
                                modifier = Modifier.fillMaxWidth(),
                                padding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                            ) {
                                Column(
                                    Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        TablerIcon(
                                            glyph = ComposeGlyphs.ALERT_TRIANGLE,
                                            size = 16f,
                                            color = env.colors.error,
                                            styles = env.styles,
                                        )
                                        ComposeText(
                                            text = env.text("batchInvalidHeader"),
                                            style = env.styles.rowTitle(env.textScale, env.colors.onSurface),
                                        )
                                    }
                                    for (line in parsed.rejected.take(5)) {
                                        ComposeText(
                                            text = line,
                                            style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant)
                                                .copy(fontFeatureSettings = "tnum"),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    ComposeText(
                                        text = env.text("ruleAllowNeedsAllowlist"),
                                        style = env.styles.supporting(env.textScale, env.colors.error),
                                    )
                                }
                            }
                        }
                        if (parsed.duplicated.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            RulesCard(
                                colors = env.colors,
                                modifier = Modifier.fillMaxWidth(),
                                padding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                            ) {
                                Column(
                                    Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    ComposeText(
                                        text = env.text("batchDuplicateHeader"),
                                        style = env.styles.rowTitle(env.textScale, env.colors.onSurface),
                                    )
                                    for (line in parsed.duplicated.take(3)) {
                                        ComposeText(
                                            text = line,
                                            style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant)
                                                .copy(fontFeatureSettings = "tnum"),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (parsed.duplicated.size > 3) {
                                        ComposeText(
                                            text = env.template(
                                                "ruleBatchMoreDuplicates",
                                                mapOf("count" to parsed.duplicated.size),
                                            ),
                                            style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RulesBatchTextArea(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    env: RulesEnv,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().height(360.dp),
        textStyle = env.styles.body(env.textScale, env.colors.onSurface)
            .copy(fontFeatureSettings = "tnum"),
        cursorBrush = SolidColor(env.colors.primary),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Text,
            imeAction = ImeAction.Default,
            autoCorrectEnabled = false,
        ),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(env.colors.card)
                    .padding(start = 12.dp, top = 20.dp, end = 12.dp, bottom = 12.dp),
                contentAlignment = Alignment.TopStart,
            ) {
                if (value.isEmpty()) {
                    ComposeText(
                        text = hint,
                        style = env.styles.body(env.textScale, env.colors.onSurfaceVariant),
                    )
                }
                inner()
            }
        },
    )
}
