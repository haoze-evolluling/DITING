package com.haoze.diting.rulespages

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeBarIconAction
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeDebouncedSearchField
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeNoticeDialog
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeNullStatus
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposeStatItem
import com.haoze.diting.composeshared.ComposeSwitch
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.cjkRowTitleOffset
import com.haoze.diting.composeshared.composeBundlePayload
import kotlinx.coroutines.launch

private data class RuleDialogRequest(
    val title: String,
    val initialPattern: String,
    val initialTarget: String?,
    val existingPatterns: Set<String>,
    val editingId: String?,
)

private data class RulesActionConfirmRequest(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val onConfirm: () -> Unit,
)

/** 「规则列表」页面（拦截 / 放行 / 重写）。 */
class RulesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = RulesUiState.fromPayload(composeBundlePayload(intent.extras))
        val kind = ui.kind
        enableEdgeToEdge()
        setContent {
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            val dialogEnv = rememberRulesDialogEnv(ui)
            var rules by remember { mutableStateOf<List<RuleItem>?>(null) }
            var allowPresetEditable by remember { mutableStateOf(false) }
            var query by remember { mutableStateOf("") }
            var sourceFilter by remember { mutableStateOf<String?>(null) }
            var ruleDialog by remember { mutableStateOf<RuleDialogRequest?>(null) }
            var confirm by remember { mutableStateOf<RulesActionConfirmRequest?>(null) }

            fun applyRules(result: Map<String, Any?>) {
                if (result.containsKey("rules")) {
                    rules = result.mapList("rules").map { RuleItem.from(it) }
                }
            }

            fun load() {
                scope.launch {
                    val result = RulesPageChannel.request("rules.load", mapOf("kind" to kind))
                    rules = result.mapList("rules").map { RuleItem.from(it) }
                    allowPresetEditable = result.bool("allowPresetEditable")
                }
            }

            LaunchedEffect(Unit) { load() }
            RulesOnResume { load() }
            BackHandler(enabled = true) { finish() }

            val kindTitle = ui.text(
                when (kind) {
                    "allow" -> "ruleKindAllowTitle"
                    "rewrite" -> "ruleKindRewriteTitle"
                    else -> "ruleKindBlockTitle"
                },
            )
            val kindSummary = ui.text(
                when (kind) {
                    "allow" -> "ruleKindAllowSummary"
                    "rewrite" -> "ruleKindRewriteSummary"
                    else -> "ruleKindBlockSummary"
                },
            )
            val kindGlyph = when (kind) {
                "allow" -> ComposeGlyphs.CIRCLE_CHECK
                "rewrite" -> ComposeGlyphs.ARROWS_EXCHANGE
                else -> ComposeGlyphs.LIST_DETAILS
            }
            val sourceLabel: (String) -> String = { source ->
                ui.text(
                    when (source) {
                        "subscription" -> "ruleSourceSubscription"
                        "preset" -> "ruleSourcePreset"
                        else -> "ruleSourceUser"
                    },
                )
            }
            val allRules = rules.orEmpty()
            val filtered = allRules.filter { rule ->
                (sourceFilter == null || rule.source == sourceFilter) &&
                    (query.isEmpty() ||
                        rule.pattern.lowercase().contains(query) ||
                        (rule.target?.lowercase()?.contains(query) == true))
            }
            val total = allRules.size
            val enabledCount = allRules.count { it.enabled }
            val customCount = allRules.count { it.source == "user" }
            val matchedEnabled = filtered.count { it.enabled }
            val searching = query.isNotEmpty() || sourceFilter != null

            fun isProtected(rule: RuleItem): Boolean =
                kind == "allow" && rule.source == "preset" && !allowPresetEditable

            fun validatePattern(value: String, existing: Set<String>): String? {
                val text = value.trim()
                if (text.isEmpty()) return ui.text("rulePatternRequired")
                if (kind != "allow" && text.contains("#@#")) return ui.text("ruleAllowNeedsAllowlist")
                if (existing.contains(text)) return ui.text("ruleAlreadyExists")
                return null
            }

            fun promptAdd() {
                val existing = allRules.map { it.pattern }.toSet()
                ruleDialog = RuleDialogRequest(
                    title = ui.template("ruleAddForKind", mapOf("kind" to kindTitle)),
                    initialPattern = "",
                    initialTarget = null,
                    existingPatterns = existing,
                    editingId = null,
                )
            }

            fun promptEdit(rule: RuleItem) {
                val existing = allRules.filter { it.id != rule.id }.map { it.pattern }.toSet()
                ruleDialog = RuleDialogRequest(
                    title = if (rule.source == "preset") {
                        ui.text("ruleEditDefaultPreset")
                    } else {
                        ui.template("ruleEditForKind", mapOf("kind" to kindTitle))
                    },
                    initialPattern = rule.pattern,
                    initialTarget = rule.target,
                    existingPatterns = existing,
                    editingId = rule.id,
                )
            }

            fun toggleRule(rule: RuleItem, enabled: Boolean) {
                scope.launch {
                    val result = RulesPageChannel.request(
                        "rules.toggle",
                        mapOf("kind" to kind, "id" to rule.id, "enabled" to enabled),
                    )
                    applyRules(result)
                }
            }

            fun deleteRule(rule: RuleItem) {
                val message = when (rule.source) {
                    "preset" -> ui.template("ruleDeletePresetMessage", mapOf("pattern" to rule.pattern))
                    "subscription" -> ui.template(
                        "ruleDeleteSubscriptionMessage",
                        mapOf(
                            "pattern" to rule.pattern,
                            "subscriptionName" to (rule.subscriptionName ?: ui.text("ruleSourceSubscription")),
                        ),
                    )
                    else -> ui.template("ruleDeleteUserMessage", mapOf("pattern" to rule.pattern))
                }
                confirm = RulesActionConfirmRequest(
                    title = ui.text("ruleDelete"),
                    message = message,
                    confirmLabel = ui.text("formDelete"),
                    onConfirm = {
                        scope.launch {
                            val result = RulesPageChannel.request(
                                "rules.remove",
                                mapOf("kind" to kind, "id" to rule.id),
                            )
                            applyRules(result)
                        }
                    },
                )
            }

            fun clearCustom() {
                confirm = RulesActionConfirmRequest(
                    title = ui.text("ruleClearCustomTitle"),
                    message = ui.template("ruleClearCustomMessage", mapOf("kind" to kindTitle)),
                    confirmLabel = ui.text("commonClearAll"),
                    onConfirm = {
                        scope.launch {
                            val result = RulesPageChannel.request("rules.clearCustom", mapOf("kind" to kind))
                            applyRules(result)
                        }
                    },
                )
            }

            fun resetPreset() {
                confirm = RulesActionConfirmRequest(
                    title = ui.text("ruleResetDefault"),
                    message = ui.text("ruleResetMessage"),
                    confirmLabel = ui.text("commonReset"),
                    onConfirm = {
                        scope.launch {
                            val result = RulesPageChannel.request("rules.resetPreset", mapOf("kind" to kind))
                            applyRules(result)
                        }
                    },
                )
            }

            fun showProtectedHint() {
                notice.showDialog(
                    ComposeNoticeDialog(
                        title = ui.text("rulePresetProtectedTitle"),
                        body = ui.text("rulePresetProtectedMessage"),
                        confirmLabel = ui.text("uiClose"),
                    ),
                )
            }

            fun togglePresetEditing(value: Boolean) {
                if (!value) {
                    allowPresetEditable = false
                    scope.launch {
                        RulesPageChannel.request("rules.setAllowPresetEditable", mapOf("value" to false))
                    }
                    return
                }
                confirm = RulesActionConfirmRequest(
                    title = ui.text("ruleAllowEditTitle"),
                    message = ui.text("ruleAllowEditMessage"),
                    confirmLabel = ui.text("ruleAllowEditConfirm"),
                    onConfirm = {
                        allowPresetEditable = true
                        scope.launch {
                            RulesPageChannel.request("rules.setAllowPresetEditable", mapOf("value" to true))
                        }
                    },
                )
            }

            RulesPageShell(
                ui = ui,
                title = kindTitle,
                notice = notice,
                onBack = { finish() },
                actions = { env ->
                    RulesTopBarActions(
                        env = env,
                        iconActions = listOf(
                            ComposeBarIconAction(
                                glyph = ComposeGlyphs.PLUS,
                                tooltip = env.template("ruleAddForKind", mapOf("kind" to kindTitle)),
                                onClick = { promptAdd() },
                            ),
                            ComposeBarIconAction(
                                glyph = ComposeGlyphs.PLAYLIST_ADD,
                                tooltip = env.text("batchAddTitle"),
                                onClick = { launchRulesPage("batch") },
                            ),
                        ),
                        menuItems = buildList {
                            add(
                                ComposeMenuItem(
                                    label = env.template("ruleClearCustomForKind", mapOf("kind" to kindTitle)),
                                    glyph = ComposeGlyphs.BRUSH,
                                    danger = true,
                                    onPressed = if (customCount == 0) null else ({ clearCustom() }),
                                ),
                            )
                            if (kind == "allow") {
                                add(
                                    ComposeMenuItem(
                                        label = env.text("ruleResetDefault"),
                                        glyph = ComposeGlyphs.RESTORE,
                                        onPressed = { resetPreset() },
                                    ),
                                )
                            }
                        },
                    )
                },
            ) { env ->
                RulesLazyPage(
                    listTopPadding = env.listTopPadding,
                    bottomSpace = env.bottomSpace,
                ) {
                    item {
                        Column(Modifier.fillMaxWidth()) {
                            RulesStatCard(
                                stats = listOf(
                                    ComposeStatItem(
                                        label = env.text("ruleTotal"),
                                        value = total.toString(),
                                    ),
                                    ComposeStatItem(
                                        label = env.text("ruleEnabled"),
                                        value = enabledCount.toString(),
                                        color = env.colors.success,
                                    ),
                                    ComposeStatItem(
                                        label = if (kind == "rewrite") {
                                            env.text("ruleRewriteEntries")
                                        } else {
                                            env.text("ruleCustom")
                                        },
                                        value = customCount.toString(),
                                    ),
                                ),
                                env = env,
                            )
                            if (kind == "allow") {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, top = 12.dp),
                                ) {
                                    ComposeCard(colors = env.colors, modifier = Modifier.fillMaxWidth()) {
                                        RulesSwitchRow(
                                            title = env.text("ruleAllowEditDefault"),
                                            value = allowPresetEditable,
                                            onChanged = { togglePresetEditing(it) },
                                            topRadius = 0f,
                                            bottomRadius = 0f,
                                            separatorVisible = false,
                                            env = env,
                                            backgroundColor = null,
                                        )
                                    }
                                }
                            }
                            ComposeDebouncedSearchField(
                                hint = env.text("uiSearch"),
                                clearTooltip = env.text("uiClearSearch"),
                                colors = env.colors,
                                textScale = env.textScale,
                                styles = env.styles,
                                onChanged = { query = it.trim().lowercase() },
                            )
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
                            ) {
                                RulesChipRow {
                                    RulesFilterPill(
                                        label = env.text("ruleAll"),
                                        selected = sourceFilter == null,
                                        env = env,
                                        onClick = { sourceFilter = null },
                                    )
                                    for (source in listOf("user", "subscription", "preset")) {
                                        RulesFilterPill(
                                            label = sourceLabel(source),
                                            selected = sourceFilter == source,
                                            env = env,
                                            onClick = { sourceFilter = source },
                                        )
                                    }
                                }
                            }
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                ComposeText(
                                    text = env.template(
                                        "ruleTally",
                                        mapOf("matched" to filtered.size, "enabled" to matchedEnabled),
                                    ),
                                    style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant),
                                )
                            }
                        }
                    }
                    if (filtered.isEmpty()) {
                        item {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 320.dp),
                            ) {
                                ComposeNullStatus(
                                    label = if (searching) {
                                        env.text("ruleNoMatch")
                                    } else {
                                        env.template("ruleNoRulesForKind", mapOf("kind" to kindTitle))
                                    },
                                    description = if (searching) {
                                        env.text("ruleNoMatchDescription")
                                    } else {
                                        kindSummary
                                    },
                                    colors = env.colors,
                                    textScale = env.textScale,
                                    styles = env.styles,
                                    illustration = ComposeEmptyIllustration.RULES,
                                    minHeight = 320f,
                                    action = if (searching) {
                                        null
                                    } else {
                                        {
                                            RulesFilledButton(
                                                label = env.template("ruleAddForKind", mapOf("kind" to kindTitle)),
                                                env = env,
                                                onClick = { promptAdd() },
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    } else {
                        for (source in listOf("user", "subscription", "preset")) {
                            val sectionRules = filtered.filter { it.source == source }
                            if (sectionRules.isEmpty()) continue
                            item(key = "header-$source") {
                                RulesRowsSection(
                                    title = sourceLabel(source),
                                    count = sectionRules.size,
                                    env = env,
                                ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                                    val rule = sectionRules[index]
                                    RuleRow(
                                        rule = rule,
                                        kindGlyph = kindGlyph,
                                        protected = isProtected(rule),
                                        topRadius = topRadius,
                                        bottomRadius = bottomRadius,
                                        separatorVisible = separatorVisible,
                                        env = env,
                                        onPressedChange = onPressedChange,
                                        onToggle = { toggleRule(rule, it) },
                                        onEdit = { promptEdit(rule) },
                                        onDelete = { deleteRule(rule) },
                                        onProtected = { showProtectedHint() },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ruleDialog?.let { request ->
                if (kind == "rewrite") {
                    RulesRuleDialog(
                        title = request.title,
                        initialPattern = request.initialPattern,
                        initialTarget = request.initialTarget,
                        existingPatterns = request.existingPatterns,
                        env = dialogEnv,
                        onConfirm = { pattern, target ->
                            ruleDialog = null
                            scope.launch {
                                val result = if (request.editingId == null) {
                                    RulesPageChannel.request(
                                        "rules.add",
                                        mapOf("kind" to kind, "pattern" to pattern, "target" to target),
                                    )
                                } else {
                                    RulesPageChannel.request(
                                        "rules.edit",
                                        mapOf(
                                            "kind" to kind,
                                            "id" to request.editingId,
                                            "pattern" to pattern,
                                            "target" to target,
                                        ),
                                    )
                                }
                                applyRules(result)
                            }
                        },
                        onDismiss = { ruleDialog = null },
                    )
                } else {
                    RulesInputDialog(
                        title = request.title,
                        initialValue = request.initialPattern,
                        env = dialogEnv,
                        hint = ui.text("rulePatternHint"),
                        validate = { validatePattern(it, request.existingPatterns) },
                        selectAll = request.initialPattern.isNotEmpty(),
                        onConfirm = { pattern ->
                            ruleDialog = null
                            scope.launch {
                                val result = if (request.editingId == null) {
                                    RulesPageChannel.request(
                                        "rules.add",
                                        mapOf("kind" to kind, "pattern" to pattern),
                                    )
                                } else {
                                    RulesPageChannel.request(
                                        "rules.edit",
                                        mapOf(
                                            "kind" to kind,
                                            "id" to request.editingId,
                                            "pattern" to pattern,
                                        ),
                                    )
                                }
                                applyRules(result)
                            }
                        },
                        onDismiss = { ruleDialog = null },
                    )
                }
            }

            confirm?.let { request ->
                RulesConfirmDialog(
                    title = request.title,
                    message = request.message,
                    confirmLabel = request.confirmLabel,
                    env = dialogEnv,
                    onConfirm = {
                        confirm = null
                        request.onConfirm()
                    },
                    onDismiss = { confirm = null },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleRow(
    rule: RuleItem,
    kindGlyph: Int,
    protected: Boolean,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    env: RulesEnv,
    onPressedChange: (Boolean) -> Unit,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onProtected: () -> Unit,
) {
    val opacity = when {
        protected -> 0.75f
        rule.enabled -> 1f
        else -> 0.5f
    }
    val patternText = if (rule.target == null) rule.pattern else "${rule.pattern} → ${rule.target}"
    ComposeListRow(
        title = patternText,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        modifier = Modifier.alpha(opacity),
        leadingGlyph = kindGlyph,
        leadingColor = if (protected) env.colors.onSurfaceVariant else env.colors.primary,
        onPressedChange = onPressedChange,
        onClick = if (protected) onProtected else null,
        titleContent = {
            ComposeText(
                text = patternText,
                modifier = Modifier.offset(y = cjkRowTitleOffset(patternText, env.textScale)),
                style = env.styles.rowTitle(env.textScale, env.colors.onSurface)
                    .copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        subtitleContent = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (rule.important) {
                    RulesTonalChip(
                        label = env.text("ruleImportant"),
                        color = env.colors.warningContainer,
                        foregroundColor = env.colors.onWarningContainer,
                        env = env,
                    )
                }
                rule.group?.let { RulesMetaChip(label = it, env = env) }
                rule.subscriptionName?.let { RulesMetaChip(label = it, env = env) }
                if (protected) RulesMetaChip(label = env.text("ruleReadOnly"), env = env)
                ComposeText(
                    text = env.text(
                        when (rule.source) {
                            "subscription" -> "ruleSourceSubscription"
                            "preset" -> "ruleSourcePreset"
                            else -> "ruleSourceUser"
                        },
                    ),
                    style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ComposeSwitch(
                    value = rule.enabled,
                    colors = env.colors,
                    onChanged = if (protected) null else onToggle,
                )
                if (protected) {
                    ComposePlainIconButton(
                        glyph = ComposeGlyphs.DOTS,
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        tooltip = env.text("uiMore"),
                        onClick = onProtected,
                        iconSize = 24f,
                        buttonSize = 48f,
                        tint = env.colors.onSurfaceVariant,
                    )
                } else {
                    ComposePopupMenuBox(
                        items = listOf(
                            ComposeMenuItem(
                                label = env.text("ruleEdit"),
                                glyph = ComposeGlyphs.PENCIL,
                                onPressed = onEdit,
                            ),
                            ComposeMenuItem(
                                label = env.text("ruleDelete"),
                                glyph = ComposeGlyphs.TRASH,
                                danger = true,
                                onPressed = onDelete,
                            ),
                        ),
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                    ) { open ->
                        ComposePlainIconButton(
                            glyph = ComposeGlyphs.DOTS,
                            colors = env.colors,
                            textScale = env.textScale,
                            styles = env.styles,
                            tooltip = env.text("uiMore"),
                            onClick = open,
                            iconSize = 24f,
                            buttonSize = 48f,
                            tint = env.colors.onSurfaceVariant,
                        )
                    }
                }
            }
        },
    )
}
