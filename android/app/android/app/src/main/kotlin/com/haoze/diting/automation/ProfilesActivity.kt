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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.composeBundlePayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** 「配置档案」页面。 */
class ProfilesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = AutomationUiState.fromPayload(composeBundlePayload(intent.extras))
        val store = AutomationStore(applicationContext)
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(base.chrome.colors.page.toArgb()))
        setContent {
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            var profiles by remember { mutableStateOf<List<AutomationProfileRecord>?>(null) }
            var dialogOpen by remember { mutableStateOf(false) }

            fun reload() {
                scope.launch {
                    profiles = withContext(Dispatchers.IO) { store.profiles() }
                }
            }

            rememberOnResume { reload() }
            BackHandler(enabled = true) {
                if (dialogOpen) dialogOpen = false else finish()
            }
            AutomationPageShell(
                ui = base,
                title = base.text("profilesTitle"),
                notice = notice,
                onBack = { finish() },
                actions = { env ->
                    AutomationIconButton(
                        glyph = ComposeGlyphs.PLUS,
                        tooltip = env.text("profilesAdd"),
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                    ) { dialogOpen = true }
                },
                overlay = { env ->
                    if (dialogOpen) {
                        ProfileDialog(
                            env = env,
                            onDismiss = { dialogOpen = false },
                            onSubmit = { name, upstream, mode ->
                                dialogOpen = false
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        val now = System.currentTimeMillis()
                                        val payload = JSONObject()
                                            .put("kind", "config")
                                            .put("workMode", mode)
                                            .put("upstreamSet", upstream)
                                            .put("ruleGroupStates", JSONArray())
                                            .put("featureToggles", JSONObject())
                                        store.saveProfile(
                                            AutomationProfileRecord(
                                                id = AutomationStore.newId("profile"),
                                                name = name.ifEmpty { "profile" },
                                                payload = payload,
                                                createdAt = now,
                                                updatedAt = now,
                                            )
                                        )
                                    }
                                    reload()
                                }
                            },
                        )
                    }
                },
            ) { env ->
                val list = profiles ?: return@AutomationPageShell
                val configs = list.filter { it.payload.optString("kind") != "network" }
                if (configs.isEmpty()) return@AutomationPageShell
                AutomationRowsSection(
                    title = env.text("profilesListSection"),
                    count = configs.size,
                    env = env,
                ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    val profile = configs[index]
                    ComposeListRow(
                        title = profile.name,
                        subtitle = "${profile.workMode} · ${profile.upstreamSet.ifEmpty { "—" }}",
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = ComposeGlyphs.FILE_TEXT,
                        onPressedChange = onPressedChange,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AutomationTextButton(
                                    label = env.text("profilesApply"),
                                    colors = env.colors,
                                    textScale = env.textScale,
                                    styles = env.styles,
                                    onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            store.logEvent(
                                                AutomationEventRecord(
                                                    id = 0,
                                                    ts = System.currentTimeMillis(),
                                                    ruleId = "",
                                                    event = "profile.applied",
                                                    outcome = "ok",
                                                )
                                            )
                                        }
                                        env.showSnack(
                                            env.template("profilesApplied", mapOf("name" to profile.name)),
                                            ComposeBannerLevel.INFO,
                                            4000L,
                                        )
                                    }
                                    },
                                )
                                ComposePlainIconButton(
                                    glyph = ComposeGlyphs.MINUS,
                                    colors = env.colors,
                                    textScale = env.textScale,
                                    styles = env.styles,
                                    tooltip = env.text("profilesDelete"),
                                    onClick = {
                                        scope.launch {
                                            withContext(Dispatchers.IO) { store.deleteProfile(profile.id) }
                                            reload()
                                        }
                                    },
                                    buttonSize = 40f,
                                    iconSize = 20f,
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileDialog(
    env: AutomationEnv,
    onDismiss: () -> Unit,
    onSubmit: (name: String, upstream: String, mode: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var upstream by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("normal") }
    AutomationFieldsDialog(
        title = env.text("profilesAdd"),
        env = env,
        confirmLabel = env.text("profilesSave"),
        cancelLabel = env.text("profilesCancel"),
        confirmEnabled = true,
        onConfirm = { onSubmit(name.trim(), upstream.trim(), mode) },
        onDismiss = onDismiss,
    ) {
        AutomationDialogTextField(
            value = name,
            onValueChange = { name = it },
            label = env.text("profilesName"),
            env = env,
        )
        AutomationOptionsRow(
            title = env.text("workModeSettingTitle"),
            value = mode,
            options = listOf("normal", "express"),
            optionLabel = { value ->
                if (value == "express") env.text("workModeExpressTitle") else env.text("workModeNormalTitle")
            },
            onSelected = { mode = it },
            topRadius = 0f,
            bottomRadius = 0f,
            separatorVisible = false,
            env = env,
            leadingGlyph = ComposeGlyphs.BOLT,
            contentPaddingStart = 16f,
            contentPaddingEnd = 8f,
            backgroundColor = env.colors.floating,
        )
        AutomationDialogTextField(
            value = upstream,
            onValueChange = { upstream = it },
            label = env.text("profilesUpstreamSet"),
            env = env,
            sensitive = true,
        )
    }
}
