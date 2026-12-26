package com.haoze.diting.rulespages

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeBarIconAction
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.showAppSnack
import kotlinx.coroutines.launch

private data class TemplateDialogRequest(val initial: MirrorTemplate?)

/** 「镜像模板」页面。 */
class MirrorTemplatesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = RulesUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        setContent {
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            val dialogEnv = rememberRulesDialogEnv(ui)
            var hasError by remember { mutableStateOf(false) }
            var templates by remember { mutableStateOf<List<MirrorTemplate>?>(null) }
            var globalEnabled by remember { mutableStateOf(false) }
            var globalTemplate by remember { mutableStateOf<String?>(null) }
            var templateDialog by remember { mutableStateOf<TemplateDialogRequest?>(null) }
            var formatGuide by remember { mutableStateOf(false) }

            val titles = mapOf(
                ComposeBannerLevel.INFO to ui.text("errorSeverityInfo", ui.text("commonGotIt")),
                ComposeBannerLevel.SUCCESS to ui.text("commonSuccess", ui.text("commonGotIt")),
                ComposeBannerLevel.WARNING to ui.text("errorSeverityWarning", ui.text("commonGotIt")),
                ComposeBannerLevel.ERROR to ui.text("errorSeverityError", ui.text("commonGotIt")),
            )
            val gotIt = ui.text("commonGotIt")
            fun showSnack(message: String, level: Int = ComposeBannerLevel.INFO, duration: Long = 4000L) {
                notice.showAppSnack(message, titles, gotIt, level, duration)
            }

            fun load() {
                scope.launch {
                    val result = RulesPageChannel.request("subs.mirrorTemplates.load")
                    if (result.isEmpty()) {
                        hasError = true
                        templates = null
                    } else {
                        val state = MirrorTemplatesState.from(result)
                        hasError = state.hasError
                        templates = if (state.hasError) null else state.templates
                        globalEnabled = state.globalEnabled
                        globalTemplate = state.globalTemplate
                    }
                }
            }

            fun create(name: String, template: String) {
                scope.launch {
                    val result = RulesPageChannel.request(
                        "subs.mirrorTemplates.create",
                        mapOf("name" to name, "template" to template),
                    )
                    if (result.intOrNull("id") == null) {
                        showSnack(ui.text("mirrorTplDuplicate"))
                    }
                    load()
                }
            }

            fun update(row: MirrorTemplate, name: String, template: String) {
                scope.launch {
                    val result = RulesPageChannel.request(
                        "subs.mirrorTemplates.update",
                        mapOf("id" to row.id, "name" to name, "template" to template),
                    )
                    if (!result.bool("ok")) {
                        showSnack(ui.text("mirrorTplDuplicateSave"))
                        return@launch
                    }
                    RulesPageChannel.request(
                        "subs.mirrorTemplates.templateChanged",
                        mapOf("from" to row.template, "to" to template),
                    )
                    load()
                }
            }

            fun remove(row: MirrorTemplate) {
                scope.launch {
                    RulesPageChannel.request(
                        "subs.mirrorTemplates.remove",
                        mapOf("id" to row.id, "template" to row.template),
                    )
                    load()
                }
            }

            fun setGlobalEnabled(enabled: Boolean, fallbackTemplate: String?) {
                scope.launch {
                    RulesPageChannel.request(
                        "subs.mirrorTemplates.setGlobalEnabled",
                        mapOf("enabled" to enabled, "fallbackTemplate" to fallbackTemplate),
                    )
                    load()
                }
            }

            fun selectGlobal(template: String) {
                scope.launch {
                    RulesPageChannel.request(
                        "subs.mirrorTemplates.selectGlobal",
                        mapOf("template" to template),
                    )
                    load()
                }
            }

            LaunchedEffect(Unit) { load() }
            BackHandler(enabled = true) { finish() }

            RulesPageShell(
                ui = ui,
                title = ui.text("mirrorTplTitle"),
                notice = notice,
                onBack = { finish() },
                actions = { env ->
                    RulesTopBarActions(
                        env = env,
                        iconActions = listOf(
                            ComposeBarIconAction(
                                glyph = ComposeGlyphs.PLUS,
                                tooltip = env.text("mirrorTplAdd"),
                                onClick = { templateDialog = TemplateDialogRequest(null) },
                            ),
                        ),
                    )
                },
                overlay = { env ->
                    templateDialog?.let { request ->
                        RulesTemplateDialog(
                            initialName = request.initial?.name,
                            initialTemplate = request.initial?.template,
                            env = dialogEnv,
                            onConfirm = { name, template ->
                                val initial = request.initial
                                templateDialog = null
                                if (initial == null) {
                                    create(name, template)
                                } else {
                                    update(initial, name, template)
                                }
                            },
                            onDismiss = { templateDialog = null },
                        )
                    }
                    if (formatGuide) {
                        RulesFormatGuideDialog(
                            env = dialogEnv,
                            onDismiss = { formatGuide = false },
                        )
                    }
                },
            ) { env ->
                RulesScrollPage(
                    listTopPadding = env.listTopPadding,
                    bottomSpace = env.bottomSpace,
                ) {
                    val rows = templates
                    if (rows != null) {
                        GlobalMirrorSection(
                            templates = rows,
                            globalEnabled = globalEnabled,
                            globalTemplate = globalTemplate,
                            env = env,
                            onSetEnabled = { enabled, fallback -> setGlobalEnabled(enabled, fallback) },
                            onSelect = { selectGlobal(it) },
                        )
                    }
                    RulesRowsSection(
                        title = env.text("mirrorTplActions"),
                        count = 1,
                        env = env,
                    ) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        RulesNavRow(
                            title = env.text("mirrorTplFormatExample"),
                            leadingGlyph = ComposeGlyphs.INFO_CIRCLE,
                            leadingIconSize = 24f,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            env = env,
                            onPressedChange = onPressedChange,
                            onClick = { formatGuide = true },
                            backgroundColor = null,
                        )
                    }
                    if (hasError) {
                        RulesRowsSection(
                            title = env.text("mirrorTplSaved"),
                            count = 1,
                            env = env,
                        ) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            RulesNavRow(
                                title = env.text("mirrorTplReadFailed"),
                                subtitle = env.text("mirrorTplReadFailedSubtitle"),
                                leadingGlyph = ComposeGlyphs.ALERT_CIRCLE,
                                leadingIconSize = 24f,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                env = env,
                                onPressedChange = onPressedChange,
                                onClick = null,
                                backgroundColor = null,
                            )
                        }
                    } else {
                        val count = when {
                            rows == null -> 1
                            rows.isEmpty() -> 1
                            else -> rows.size
                        }
                        RulesRowsSection(
                            title = env.template(
                                "mirrorTplSavedCount",
                                mapOf("count" to (rows?.size ?: 0)),
                            ),
                            count = count,
                            env = env,
                        ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            if (rows == null) {
                                RulesNavRow(
                                    title = env.text("mirrorTplReading"),
                                    leadingGlyph = ComposeGlyphs.INFO_CIRCLE,
                                    leadingIconSize = 24f,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = null,
                                    backgroundColor = null,
                                )
                            } else if (rows.isEmpty()) {
                                RulesNavRow(
                                    title = env.text("mirrorTplEmpty"),
                                    leadingGlyph = ComposeGlyphs.INFO_CIRCLE,
                                    leadingIconSize = 24f,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = null,
                                    backgroundColor = null,
                                )
                            } else {
                                val row = rows[index]
                                RulesNavRow(
                                    title = row.name,
                                    subtitle = row.template,
                                    leadingGlyph = ComposeGlyphs.FLIP_HORIZONTAL,
                                    leadingIconSize = 20f,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = null,
                                    backgroundColor = null,
                                    trailing = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            ComposePlainIconButton(
                                                glyph = ComposeGlyphs.PENCIL,
                                                colors = env.colors,
                                                textScale = env.textScale,
                                                styles = env.styles,
                                                tooltip = env.text("commonEdit"),
                                                onClick = { templateDialog = TemplateDialogRequest(row) },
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
                                                onClick = { remove(row) },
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
        }
    }
}

@Composable
private fun GlobalMirrorSection(
    templates: List<MirrorTemplate>,
    globalEnabled: Boolean,
    globalTemplate: String?,
    env: RulesEnv,
    onSetEnabled: (Boolean, String?) -> Unit,
    onSelect: (String) -> Unit,
) {
    val selected = templates.firstOrNull { it.template == globalTemplate }
    val showOptions = globalEnabled && templates.isNotEmpty()
    RulesRowsSection(
        title = env.text("mirrorGlobal"),
        count = if (showOptions) 2 else 1,
        env = env,
    ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
        if (index == 0) {
            RulesSwitchRow(
                title = env.text("mirrorDefault"),
                value = globalEnabled && templates.isNotEmpty(),
                onChanged = if (templates.isEmpty()) {
                    null
                } else {
                    { value ->
                        onSetEnabled(
                            value,
                            if (selected == null) templates.first().template else null,
                        )
                    }
                },
                topRadius = topRadius,
                bottomRadius = bottomRadius,
                separatorVisible = separatorVisible,
                env = env,
                leadingGlyph = ComposeGlyphs.FLIP_HORIZONTAL,
                leadingIconSize = 24f,
                onPressedChange = onPressedChange,
                backgroundColor = null,
            )
        } else {
            RulesOptionsRow(
                title = env.text("mirrorTemplate"),
                value = selected ?: templates.first(),
                options = templates,
                optionLabel = { it.name },
                onSelected = { onSelect(it.template) },
                topRadius = topRadius,
                bottomRadius = bottomRadius,
                separatorVisible = separatorVisible,
                env = env,
                subtitle = globalTemplate ?: templates.first().template,
                leadingGlyph = ComposeGlyphs.FLIP_HORIZONTAL,
                leadingIconSize = 24f,
                onPressedChange = onPressedChange,
                backgroundColor = null,
            )
        }
    }
}
