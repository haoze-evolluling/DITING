package com.haoze.diting.automation

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeSelectionCheck
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.composeBundlePayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 「自定义资源 - 用户代理」页面。 */
class UserAgentsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = AutomationUiState.fromPayload(composeBundlePayload(intent.extras))
        val store = AutomationStore(applicationContext)
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(base.chrome.colors.page.toArgb()))
        setContent {
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            var config by remember { mutableStateOf(store.loadConfig()) }
            var revision by remember { mutableStateOf(0) }
            var dialogOpen by remember { mutableStateOf(false) }
            var dialogExisting by remember { mutableStateOf<MockUserAgent?>(null) }
            var pendingDelete by remember { mutableStateOf<MockUserAgent?>(null) }

            fun reload() {
                scope.launch {
                    config = withContext(Dispatchers.IO) { store.loadConfig() }
                    revision += 1
                }
            }

            rememberOnResume { reload() }
            BackHandler(enabled = true) {
                when {
                    dialogOpen -> dialogOpen = false
                    pendingDelete != null -> pendingDelete = null
                    notice.dialog != null -> notice.dialog = null
                    else -> finish()
                }
            }

            val snapshot = config
            val selected = snapshot.selectedUserAgent
            val selectedAgent = snapshot.userAgents.firstOrNull { it.value == selected }

            AutomationPageShell(
                ui = base,
                title = base.text("customResourcesTitle"),
                notice = notice,
                onBack = { finish() },
                actions = { env ->
                    AutomationIconButton(
                        glyph = ComposeGlyphs.PLUS,
                        tooltip = env.text("uaAdd"),
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                    ) {
                        dialogExisting = null
                        dialogOpen = true
                    }
                },
                overlay = { env ->
                    if (dialogOpen) {
                        UserAgentDialog(
                            env = env,
                            agents = snapshot.userAgents,
                            initial = dialogExisting,
                            onDismiss = {
                                dialogOpen = false
                                dialogExisting = null
                            },
                            onSubmit = { name, value ->
                                val existing = dialogExisting
                                dialogOpen = false
                                dialogExisting = null
                                val ok = if (existing == null) {
                                    store.addUserAgent(value, name)
                                } else {
                                    store.updateUserAgent(existing.value, value, name)
                                }
                                if (!ok) {
                                    env.hint(env.text("uaDuplicateError"))
                                } else {
                                    config = store.loadConfig()
                                    revision += 1
                                }
                            },
                        )
                    }
                    pendingDelete?.let { agent ->
                        AutomationConfirmDialog(
                            title = env.text("uaDeleteTitle"),
                            body = env.text("uaDeleteBody"),
                            cancelLabel = env.text("commonCancel"),
                            confirmLabel = env.text("commonDelete"),
                            env = env,
                            onConfirm = {
                                pendingDelete = null
                                store.removeUserAgent(agent.value)
                                config = store.loadConfig()
                                revision += 1
                            },
                            onDismiss = { pendingDelete = null },
                        )
                    }
                },
            ) { env ->
                AutomationRowsSection(
                    title = env.text("uaCurrent"),
                    count = 1,
                    env = env,
                ) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    ComposeListRow(
                        title = selectedAgent?.displayName ?: env.text("uaNoOverride"),
                        subtitle = agentKindLabel(selectedAgent, env),
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = if (selectedAgent == null) ComposeGlyphs.USER else ComposeGlyphs.CIRCLE_CHECK,
                        onPressedChange = onPressedChange,
                    )
                }
                AutomationRowsSection(
                    title = env.text("uaAll"),
                    count = 1 + snapshot.userAgents.size,
                    env = env,
                ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    if (index == 0) {
                        ComposeListRow(
                            title = env.text("uaNoOverride"),
                            colors = env.colors,
                            textScale = env.textScale,
                            styles = env.styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = ComposeGlyphs.CIRCLE_CHECK,
                            onPressedChange = onPressedChange,
                            onClick = {
                                store.selectUserAgent(null)
                                config = store.loadConfig()
                                revision += 1
                            },
                            trailing = if (selected == null) {
                                {
                                    ComposeSelectionCheck(
                                        colors = env.colors,
                                        styles = env.styles,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    } else {
                        val agent = snapshot.userAgents[index - 1]
                        ComposeListRow(
                            title = agent.displayName,
                            subtitle = if (agent.isDefault) env.text("uaBuiltin") else env.text("uaCustom"),
                            colors = env.colors,
                            textScale = env.textScale,
                            styles = env.styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = ComposeGlyphs.USER,
                            onPressedChange = onPressedChange,
                            onClick = {
                                store.selectUserAgent(agent.value)
                                config = store.loadConfig()
                                revision += 1
                            },
                            trailing = {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (agent.value == selected) {
                                        ComposeSelectionCheck(
                                            colors = env.colors,
                                            styles = env.styles,
                                        )
                                    }
                                    if (!agent.isDefault) {
                                        AutomationConfigRemoveButton(
                                            glyph = ComposeGlyphs.PENCIL,
                                            tooltip = env.text("uaEdit"),
                                            env = env,
                                        ) {
                                            dialogExisting = agent
                                            dialogOpen = true
                                        }
                                        AutomationConfigRemoveButton(
                                            glyph = ComposeGlyphs.CIRCLE_MINUS,
                                            tooltip = env.text("configDelete"),
                                            env = env,
                                        ) { pendingDelete = agent }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    private fun agentKindLabel(agent: MockUserAgent?, env: AutomationEnv): String =
        if (agent == null) {
            env.text("uaNoOverrideBody")
        } else if (agent.isDefault) {
            env.text("uaBuiltin")
        } else {
            env.text("uaCustom")
        }
}

@Composable
private fun UserAgentDialog(
    env: AutomationEnv,
    agents: List<MockUserAgent>,
    initial: MockUserAgent?,
    onDismiss: () -> Unit,
    onSubmit: (name: String, value: String) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var value by remember(initial) { mutableStateOf(initial?.value ?: "") }
    val nameText = name.trim()
    val valueText = value.trim()
    val nameTaken = nameText.isNotEmpty() && agents.any {
        it.value != initial?.value && it.name == nameText
    }
    val valueTaken = valueText.isNotEmpty() && agents.any {
        it.value != initial?.value && it.value == valueText
    }
    val valid = nameText.isNotEmpty() && valueText.isNotEmpty() && !nameTaken && !valueTaken
    val partiallyEmpty = (nameText.isNotEmpty() && valueText.isEmpty()) ||
        (valueText.isNotEmpty() && nameText.isEmpty())

    AutomationFieldsDialog(
        title = env.text(if (initial == null) "uaAdd" else "uaEdit"),
        env = env,
        confirmLabel = env.text("commonSave"),
        cancelLabel = env.text("uiCancel"),
        confirmEnabled = valid,
        onConfirm = {
            if (valid) onSubmit(nameText, valueText)
        },
        onDismiss = onDismiss,
    ) {
        AutomationDialogTextField(
            value = name,
            onValueChange = { name = it.take(64) },
            label = env.text("uaNameLabel"),
            env = env,
            hint = env.text("uaNameHint"),
            autofocus = initial == null,
        )
        AutomationDialogTextField(
            value = value,
            onValueChange = { value = it.take(512) },
            label = "User-Agent",
            env = env,
            hint = env.text("uaHint"),
            sensitive = true,
        )
        if (nameTaken || valueTaken) {
            ComposeText(
                text = env.text("uaDuplicateError"),
                style = env.styles.supporting(env.textScale, env.colors.error),
            )
        } else if (partiallyEmpty) {
            ComposeText(
                text = env.text("uaEmptyError"),
                style = env.styles.supporting(env.textScale, env.colors.error),
            )
        }
    }
}
