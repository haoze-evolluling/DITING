package com.haoze.diting.rulespages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeDialogAction
import com.haoze.diting.composeshared.ComposeDialogActionKind
import com.haoze.diting.composeshared.ComposeDialogShell
import com.haoze.diting.composeshared.ComposeFilledField
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeLinearProgress
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.TonalIconButton

@Composable
internal fun RulesRuleDialog(
    title: String,
    initialPattern: String,
    initialTarget: String?,
    existingPatterns: Set<String>,
    env: RulesEnv,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var pattern by remember { mutableStateOf(initialPattern) }
    var target by remember { mutableStateOf(initialTarget.orEmpty()) }
    var patternTouched by remember { mutableStateOf(false) }
    var targetTouched by remember { mutableStateOf(false) }
    fun validatePattern(value: String): String? {
        val text = value.trim()
        if (text.isEmpty()) return env.text("rulePatternRequired")
        if (text.contains("#@#")) return env.text("ruleAllowNeedsAllowlist")
        if (existingPatterns.contains(text)) return env.text("ruleAlreadyExists")
        return null
    }
    fun validateTarget(value: String): String? =
        if (value.trim().isEmpty()) env.text("ruleTargetRequired") else null
    var patternError by remember { mutableStateOf<String?>(null) }
    var targetError by remember { mutableStateOf<String?>(null) }
    fun submit() {
        patternTouched = true
        targetTouched = true
        patternError = validatePattern(pattern)
        targetError = validateTarget(target)
        if (patternError != null || targetError != null) return
        onConfirm(pattern.trim(), target.trim())
    }
    ComposeDialogShell(
        title = title,
        hasFields = true,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        onDismiss = onDismiss,
        actions = listOf(
            ComposeDialogAction(
                label = env.text("uiCancel"),
                kind = ComposeDialogActionKind.NEUTRAL,
                onClick = onDismiss,
            ),
            ComposeDialogAction(
                label = env.text("uiSubmit"),
                kind = ComposeDialogActionKind.DEFAULT,
                onClick = { submit() },
            ),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ComposeFilledField(
                value = pattern,
                onValueChange = { next ->
                    pattern = next
                    if (patternTouched) patternError = validatePattern(next)
                },
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
                label = "",
                hint = env.text("ruleDomainHint"),
                error = patternError,
                autofocus = true,
                sensitive = true,
                singleLine = false,
                minLines = 1,
                maxLines = Int.MAX_VALUE,
                fieldPaddingH = 10f,
            )
            ComposeFilledField(
                value = target,
                onValueChange = { next ->
                    target = next
                    if (targetTouched) targetError = validateTarget(next)
                },
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
                label = "",
                hint = env.text("ruleTargetHint"),
                error = targetError,
                sensitive = true,
                singleLine = false,
                minLines = 1,
                maxLines = Int.MAX_VALUE,
                fieldPaddingH = 10f,
            )
        }
    }
}

@Composable
internal fun RulesDynamicParamsDialog(
    thresholdInitial: Int,
    windowInitial: Int,
    durationInitial: Int,
    env: RulesEnv,
    onConfirm: (Int, Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var threshold by remember { mutableStateOf(thresholdInitial.toString()) }
    var window by remember { mutableStateOf(windowInitial.toString()) }
    var duration by remember { mutableStateOf(durationInitial.toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    fun save() {
        val thresholdValue = threshold.toIntOrNull()
        val windowValue = window.toIntOrNull()
        val durationValue = duration.toIntOrNull()
        val message = when {
            thresholdValue == null || thresholdValue < 2 || thresholdValue > 100 ->
                env.text("blockResponseThresholdError")
            windowValue == null || windowValue < 10 || windowValue > 300 ->
                env.text("blockResponseWindowError")
            durationValue == null || durationValue < 60 || durationValue > 3600 ->
                env.text("blockResponseDurationError")
            else -> null
        }
        if (message != null) {
            error = message
            return
        }
        onConfirm(thresholdValue!!, windowValue!!, durationValue!!)
    }
    ComposeDialogShell(
        title = env.text("blockResponseParameters"),
        hasFields = true,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        onDismiss = onDismiss,
        actions = listOf(
            ComposeDialogAction(
                label = env.text("uiCancel"),
                kind = ComposeDialogActionKind.NEUTRAL,
                onClick = onDismiss,
            ),
            ComposeDialogAction(
                label = env.text("commonSave"),
                kind = ComposeDialogActionKind.DEFAULT,
                onClick = { save() },
            ),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ComposeFilledField(
                value = threshold,
                onValueChange = { threshold = it },
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
                label = env.text("blockResponseThresholdLabel"),
                helper = env.text("blockResponseThresholdHelper"),
                keyboardType = KeyboardType.Number,
                sensitive = true,
                fieldPaddingH = 10f,
            )
            ComposeFilledField(
                value = window,
                onValueChange = { window = it },
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
                label = env.text("blockResponseWindowLabel"),
                helper = env.text("blockResponseWindowHelper"),
                keyboardType = KeyboardType.Number,
                sensitive = true,
                fieldPaddingH = 10f,
            )
            ComposeFilledField(
                value = duration,
                onValueChange = { duration = it },
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
                label = env.text("blockResponseDurationLabel"),
                helper = env.text("blockResponseDurationHelper"),
                keyboardType = KeyboardType.Number,
                sensitive = true,
                fieldPaddingH = 10f,
            )
            error?.let { message ->
                ComposeText(
                    text = message,
                    style = env.styles.supporting(env.textScale, env.colors.error),
                )
            }
        }
    }
}

@Composable
internal fun RulesCustomPauseDialog(
    env: RulesEnv,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    fun submit() {
        val minutes = value.trim().toIntOrNull()
        if (minutes == null || minutes < 1 || minutes > 1440) {
            error = env.text("blockPauseMinutesInvalid")
            return
        }
        onConfirm(minutes)
    }
    ComposeDialogShell(
        title = env.text("blockPauseCustomTitle"),
        hasFields = true,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        onDismiss = onDismiss,
        actions = listOf(
            ComposeDialogAction(
                label = env.text("uiCancel"),
                kind = ComposeDialogActionKind.NEUTRAL,
                onClick = onDismiss,
            ),
            ComposeDialogAction(
                label = env.text("commonSave"),
                kind = ComposeDialogActionKind.DEFAULT,
                onClick = { submit() },
            ),
        ),
    ) {
        ComposeFilledField(
            value = value,
            onValueChange = {
                value = it
                if (error != null) error = null
            },
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
            label = env.text("blockPauseMinutesLabel"),
            helper = env.text("blockPauseMinutesHelper"),
            error = error,
            autofocus = true,
            keyboardType = KeyboardType.Number,
            sensitive = true,
            fieldPaddingH = 10f,
            onSubmitted = { submit() },
        )
    }
}

@Composable
internal fun RulesIntervalDialog(
    initial: Int,
    minInterval: Int,
    maxInterval: Int,
    env: RulesEnv,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember { mutableStateOf(initial.toString()) }
    fun submit() {
        val parsed = value.toIntOrNull()
        if (parsed == null || parsed < minInterval || parsed > maxInterval) return
        onConfirm(parsed)
    }
    ComposeDialogShell(
        title = env.text("autoUpdateCustomInterval"),
        hasFields = true,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        onDismiss = onDismiss,
        actions = listOf(
            ComposeDialogAction(
                label = env.text("uiCancel"),
                kind = ComposeDialogActionKind.NEUTRAL,
                onClick = onDismiss,
            ),
            ComposeDialogAction(
                label = env.text("commonSave"),
                kind = ComposeDialogActionKind.DEFAULT,
                onClick = { submit() },
            ),
        ),
    ) {
        ComposeFilledField(
            value = value,
            onValueChange = { value = it },
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
            label = env.text("autoUpdateIntervalLabel"),
            helper = env.text("autoUpdateIntervalHelper"),
            keyboardType = KeyboardType.Number,
            sensitive = true,
            fieldPaddingH = 10f,
            onSubmitted = { submit() },
        )
    }
}

private val templatePlaceholder = Regex("\\{(url|scheme|urlEncoded|host|path|pathAndQuery)\\}")

@Composable
internal fun RulesTemplateDialog(
    initialName: String?,
    initialTemplate: String?,
    env: RulesEnv,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName.orEmpty()) }
    var template by remember { mutableStateOf(initialTemplate.orEmpty()) }
    val valid = template.startsWith("http") && templatePlaceholder.containsMatchIn(template)
    fun submit() {
        if (!valid || name.trim().isEmpty()) return
        onConfirm(name.trim(), template.trim())
    }
    ComposeDialogShell(
        title = env.text(if (initialName == null) "mirrorTplAddTitle" else "mirrorTplEditTitle"),
        hasFields = true,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        onDismiss = onDismiss,
        actions = listOf(
            ComposeDialogAction(
                label = env.text("uiCancel"),
                kind = ComposeDialogActionKind.NEUTRAL,
                onClick = onDismiss,
            ),
            ComposeDialogAction(
                label = env.text("commonSave"),
                kind = ComposeDialogActionKind.DEFAULT,
                onClick = { submit() },
                enabled = valid && name.trim().isNotEmpty(),
            ),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ComposeFilledField(
                value = name,
                onValueChange = { name = it },
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
                label = env.text("mirrorTplNameLabel"),
                hint = env.text("mirrorTplNameHint"),
                fieldPaddingH = 10f,
            )
            ComposeFilledField(
                value = template,
                onValueChange = { template = it },
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
                label = env.text("mirrorTplAddressLabel"),
                hint = "https://mirror.example.com/{url}",
                sensitive = true,
                fieldPaddingH = 10f,
            )
            ComposeText(
                text = if (valid) {
                    env.template(
                        "mirrorTplFormatPlaceholders",
                        mapOf(
                            "url" to "{url}",
                            "scheme" to "{scheme}",
                            "urlEncoded" to "{urlEncoded}",
                            "host" to "{host}",
                            "path" to "{path}",
                            "pathAndQuery" to "{pathAndQuery}",
                        ),
                    )
                } else {
                    env.text("mirrorTplInvalid")
                },
                style = env.styles.supporting(
                    env.textScale,
                    if (valid) env.colors.onSurfaceVariant else env.colors.error,
                ),
            )
        }
    }
}

@Composable
internal fun RulesFormatGuideDialog(
    env: RulesEnv,
    onDismiss: () -> Unit,
) {
    val lines = listOf(
        env.text("mirrorTplFormatIntro"),
        env.template("mirrorTplFormatUrl", mapOf("token" to "{url}")),
        env.template("mirrorTplFormatScheme", mapOf("token" to "{scheme}")),
        env.template("mirrorTplFormatUrlEncoded", mapOf("token" to "{urlEncoded}")),
        env.template("mirrorTplFormatHost", mapOf("token" to "{host}")),
        env.template("mirrorTplFormatPath", mapOf("token" to "{path}")),
        env.template("mirrorTplFormatPathAndQuery", mapOf("token" to "{pathAndQuery}")),
        env.template("mirrorTplFormatSample", mapOf("token" to "{url}")),
    )
    ComposeDialogShell(
        title = env.text("mirrorTplFormatTitle"),
        hasFields = false,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        onDismiss = onDismiss,
        actions = listOf(
            ComposeDialogAction(
                label = env.text("uiClose"),
                kind = ComposeDialogActionKind.NEUTRAL,
                onClick = onDismiss,
            ),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (line in lines) {
                ComposeText(
                    text = line,
                    style = env.styles.body(env.textScale, env.colors.onSurface),
                )
            }
        }
    }
}

@Composable
internal fun RulesDiffDialog(
    addedCount: Int,
    removedCount: Int,
    added: List<String>,
    removed: List<String>,
    env: RulesEnv,
    onDismiss: () -> Unit,
) {
    ComposeDialogShell(
        title = env.text("ruleVersionsDiffTitle"),
        hasFields = false,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        onDismiss = onDismiss,
        actions = listOf(
            ComposeDialogAction(
                label = env.text("uiClose"),
                kind = ComposeDialogActionKind.NEUTRAL,
                onClick = onDismiss,
            ),
        ),
    ) {
        Column(Modifier.fillMaxWidth()) {
            ComposeText(
                text = env.template(
                    "ruleVersionsDiffSummary",
                    mapOf("added" to addedCount, "removed" to removedCount),
                ),
                style = env.styles.body(env.textScale, env.colors.onSurface),
            )
            if (added.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                ComposeText(
                    text = env.text("ruleVersionsAdded"),
                    style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant)
                        .copy(fontWeight = FontWeight.W600),
                )
                ComposeText(
                    text = added.take(50).joinToString("\n"),
                    style = env.styles.body(env.textScale, env.colors.onSurface),
                )
            }
            if (removed.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                ComposeText(
                    text = env.text("ruleVersionsRemoved"),
                    style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant)
                        .copy(fontWeight = FontWeight.W600),
                )
                ComposeText(
                    text = removed.take(50).joinToString("\n"),
                    style = env.styles.body(env.textScale, env.colors.onSurface),
                )
            }
        }
    }
}

@Composable
internal fun RulesQrSheet(
    name: String,
    url: String,
    env: RulesEnv,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
) {
    RulesBottomSheet(
        title = env.text("subsQrCode"),
        env = env,
        onDismiss = onDismiss,
    ) {
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ComposeText(
                text = name,
                modifier = Modifier.fillMaxWidth(),
                style = env.styles.sectionTitle(env.textScale, env.colors.onSurface)
                    .copy(textAlign = TextAlign.Center),
            )
            Spacer(Modifier.height(18.dp))
            RulesQrView(data = url, size = 260f, env = env)
            Spacer(Modifier.height(16.dp))
            ComposeText(
                text = env.text("subsQrCodeHint"),
                modifier = Modifier.fillMaxWidth(),
                style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant)
                    .copy(textAlign = TextAlign.Center),
            )
            Spacer(Modifier.height(10.dp))
            ComposeText(
                text = url,
                modifier = Modifier.fillMaxWidth(),
                style = env.styles.numeric(env.textScale, env.colors.onSurface)
                    .copy(textAlign = TextAlign.Center),
            )
            Spacer(Modifier.height(8.dp))
            RulesTextButton(
                label = env.text("commonCopy"),
                env = env,
                onClick = onCopy,
                glyph = ComposeGlyphs.COPY,
                glyphSize = 18f,
                gap = 8f,
            )
        }
    }
}

@Composable
internal fun RulesGroupManageSheet(
    groups: List<SubscriptionGroup>?,
    entries: List<SubscriptionEntry>,
    env: RulesEnv,
    onDismiss: () -> Unit,
    onCreate: () -> Unit,
    onRename: (SubscriptionGroup) -> Unit,
    onDelete: (SubscriptionGroup) -> Unit,
) {
    RulesBottomSheet(
        title = env.text("subsManageGroupsTitle"),
        env = env,
        onDismiss = onDismiss,
        actions = {
            TonalIconButton(
                glyph = ComposeGlyphs.PLUS,
                iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
                tooltip = env.text("subsNewGroupTitle"),
                onClick = onCreate,
            )
        },
    ) {
        if (groups == null) {
            Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp)) {
                ComposeLinearProgress(
                    value = null,
                    colors = env.colors,
                    minHeight = 3f,
                )
            }
        } else {
            RulesRowsSection(
                title = env.text("subsGroupsList"),
                count = maxOf(1, groups.size),
                env = env,
            ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                if (groups.isEmpty()) {
                    RulesNavRow(
                        title = env.text("subsGroupsEmpty"),
                        subtitle = env.text("subsGroupsEmptyHint"),
                        leadingGlyph = ComposeGlyphs.FOLDER,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        env = env,
                        onPressedChange = onPressedChange,
                        onClick = null,
                    )
                } else {
                    val group = groups[index]
                    val count = entries.count { it.groupId == group.id }
                    RulesNavRow(
                        title = group.name,
                        subtitle = env.template("subsGroupSubCount", mapOf("count" to count)),
                        leadingGlyph = ComposeGlyphs.FOLDER,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        env = env,
                        onPressedChange = onPressedChange,
                        onClick = null,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ComposePlainIconButton(
                                    glyph = ComposeGlyphs.PENCIL,
                                    colors = env.colors,
                                    textScale = env.textScale,
                                    styles = env.styles,
                                    tooltip = env.text("commonEdit"),
                                    onClick = { onRename(group) },
                                    iconSize = 20f,
                                    buttonSize = 48f,
                                    tint = env.colors.onSurfaceVariant,
                                )
                                ComposePlainIconButton(
                                    glyph = ComposeGlyphs.TRASH,
                                    colors = env.colors,
                                    textScale = env.textScale,
                                    styles = env.styles,
                                    tooltip = env.text("commonDelete"),
                                    onClick = { onDelete(group) },
                                    iconSize = 20f,
                                    buttonSize = 48f,
                                    tint = env.colors.onSurfaceVariant,
                                )
                            }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
