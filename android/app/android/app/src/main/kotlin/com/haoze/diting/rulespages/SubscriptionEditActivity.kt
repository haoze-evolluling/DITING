package com.haoze.diting.rulespages

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeBarIconAction
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeSegmentedControl
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.showAppSnack
import com.haoze.diting.platform.RuleFileCache
import kotlinx.coroutines.launch

/** 「新增 / 编辑订阅」页面。 */
class SubscriptionEditActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = RulesUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            val dialogEnv = rememberRulesDialogEnv(ui)
            val ruleCache = remember { RuleFileCache(context) }
            val isEdit = ui.subscriptionId != null
            val entryId = ui.subscriptionId

            var name by remember { mutableStateOf("") }
            var url by remember { mutableStateOf(ui.prefillUrl.orEmpty()) }
            var method by remember { mutableStateOf("remote") }
            var sourceType by remember { mutableStateOf("remote") }
            var picking by remember { mutableStateOf(false) }
            var localUri by remember { mutableStateOf<String?>(null) }
            var localName by remember { mutableStateOf<String?>(null) }
            var formError by remember { mutableStateOf<String?>(null) }
            var localWarning by remember { mutableStateOf<String?>(null) }
            var groupId by remember { mutableStateOf<Int?>(null) }
            var useMirror by remember { mutableStateOf(false) }
            var mirrorTemplate by remember { mutableStateOf<String?>(null) }
            var mirrorFallback by remember { mutableStateOf(true) }
            var submitting by remember { mutableStateOf(false) }
            var loading by remember { mutableStateOf(isEdit) }
            var loadError by remember { mutableStateOf<String?>(null) }
            var groups by remember { mutableStateOf<List<SubscriptionGroup>>(emptyList()) }
            var templates by remember { mutableStateOf<List<MirrorTemplate>>(emptyList()) }
            var preview by remember { mutableStateOf<String?>(null) }
            var otherMode by remember { mutableStateOf<OtherModeState?>(null) }
            var otherModeLoading by remember { mutableStateOf(false) }
            var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
            var groupDialog by remember { mutableStateOf(false) }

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

            val picker = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult(),
            ) { result ->
                picking = false
                val uri = result.data?.data
                if (result.resultCode != Activity.RESULT_OK || uri == null) return@rememberLauncherForActivityResult
                val granted = runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }.isSuccess
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes().toString(Charsets.UTF_8) }
                }.getOrNull()
                if (text == null) {
                    scope.launch {
                        val error = RulesPageChannel.request(
                            "subs.fileError",
                            mapOf("code" to "无法读取该文件"),
                        ).strOrNull("error")
                        formError = error ?: ui.text("subsPickTxt")
                    }
                    return@rememberLauncherForActivityResult
                }
                if (!granted) ruleCache.write(uri, text)
                val displayName = displayNameOf(context, uri) ?: uri.lastPathSegment ?: ""
                if (!displayName.lowercase().endsWith(".txt")) {
                    formError = ui.text("subsPickTxt")
                    return@rememberLauncherForActivityResult
                }
                localUri = uri.toString()
                localName = displayName
                if (name.trim().isEmpty()) name = displayName.dropLast(4)
                if (!granted) localWarning = ui.text("subsNoPersistPermission")
            }

            fun pickFile() {
                if (picking) return
                picking = true
                formError = null
                localWarning = null
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "text/*"
                }
                runCatching { picker.launch(intent) }.onFailure {
                    picking = false
                    scope.launch {
                        val error = RulesPageChannel.request(
                            "subs.fileError",
                            mapOf("code" to "picker_failed"),
                        ).strOrNull("error")
                        formError = error ?: ui.text("subsPickTxt")
                    }
                }
            }

            fun applyEntry(entry: SubscriptionEntry) {
                name = entry.name
                groupId = entry.groupId
                sourceType = entry.sourceType
                mirrorFallback = entry.mirrorFallback
                if (entry.isRemote) {
                    method = "remote"
                    url = entry.url
                    mirrorTemplate = entry.mirrorTemplate
                    useMirror = entry.mirrorTemplate != null
                } else {
                    method = "local"
                    localUri = entry.url
                    localName = subscriptionFileNameOf(entry.url)
                }
            }

            fun refreshGroupsAndTemplates() {
                scope.launch {
                    val result = RulesPageChannel.request(
                        "subs.edit.load",
                        if (entryId == null) emptyMap() else mapOf("subscriptionId" to entryId),
                    )
                    if (result.isNotEmpty()) {
                        val load = SubscriptionEditLoad.from(result)
                        groups = load.groups
                        templates = load.templates
                    }
                }
            }

            fun createGroup() {
                groupDialog = true
            }

            fun submitAdd() {
                val isLocal = method == "local"
                if (isLocal && localUri == null) {
                    formError = ui.text("subsPickRuleFile")
                    return
                }
                scope.launch {
                    if (!isLocal) {
                        val validation = RulesPageChannel.request(
                            "subs.validateUrl",
                            mapOf("url" to url),
                        )
                        val error = validation.strOrNull("error")
                        if (error != null) {
                            formError = error
                            return@launch
                        }
                    }
                    submitting = true
                    formError = null
                    val result = RulesPageChannel.request(
                        "subs.add",
                        mapOf(
                            "name" to name,
                            "url" to if (isLocal) localUri.orEmpty() else url,
                            "groupId" to groupId,
                            "mirrorTemplate" to if (isLocal || !useMirror) null else mirrorTemplate,
                            "mirrorFallback" to mirrorFallback,
                            "sourceType" to if (isLocal) "local" else "remote",
                        ),
                    )
                    if (!result.bool("ok")) {
                        submitting = false
                        showSnack(
                            result.strOrNull("error") ?: ui.text("subscriptionUpdateFailed"),
                            ComposeBannerLevel.INFO,
                            2600L,
                        )
                        return@launch
                    }
                    val id = result.intOrNull("id")
                    RulesPagesTasks.queueUpdateIds(listOfNotNull(id))
                    finish()
                }
            }

            fun submitEdit() {
                val id = entryId ?: return
                val isLocal = sourceType == "local"
                scope.launch {
                    submitting = true
                    formError = null
                    val result = RulesPageChannel.request(
                        "subs.edit",
                        mapOf(
                            "id" to id,
                            "name" to name,
                            "url" to if (isLocal) localUri.orEmpty() else url,
                            "groupId" to groupId,
                            "mirrorTemplate" to if (isLocal || !useMirror) null else mirrorTemplate,
                            "mirrorFallback" to mirrorFallback,
                        ),
                    )
                    if (!result.bool("ok")) {
                        submitting = false
                        showSnack(
                            result.strOrNull("error") ?: ui.text("subscriptionUpdateFailed"),
                            ComposeBannerLevel.INFO,
                            2600L,
                        )
                        return@launch
                    }
                    if (result.bool("needsReimport")) {
                        RulesPagesTasks.queueUpdateIds(listOf(id))
                    }
                    finish()
                }
            }

            fun submitImport() {
                val snapshot = otherMode
                val currentKeys = snapshot?.currentKeys.orEmpty()
                val chosen = snapshot?.entries.orEmpty()
                    .filter { it.url in selectedKeys && it.url !in currentKeys }
                if (chosen.isEmpty()) {
                    formError = ui.text("subsOtherModeNoneSelected")
                    return
                }
                scope.launch {
                    submitting = true
                    formError = null
                    val result = RulesPageChannel.request(
                        "subs.importOtherMode",
                        mapOf("urls" to chosen.map { it.url }),
                    )
                    if (!result.bool("ok")) {
                        submitting = false
                        formError = result.strOrNull("error") ?: ui.text("subsOtherModeNoneSelected")
                        return@launch
                    }
                    val ids = result.list("ids").mapNotNull { (it as? Number)?.toInt() }
                    RulesPagesTasks.queueSnack(
                        ui.template("subsOtherModeImported", mapOf("count" to ids.size)),
                    )
                    if (ids.isNotEmpty()) RulesPagesTasks.queueUpdateIds(ids)
                    finish()
                }
            }

            fun submit() {
                if (submitting) return
                if (isEdit) {
                    submitEdit()
                } else {
                    when (method) {
                        "otherMode" -> submitImport()
                        else -> submitAdd()
                    }
                }
            }

            LaunchedEffect(Unit) {
                val prefill = ui.prefillUrl
                if (!prefill.isNullOrEmpty()) {
                    val result = RulesPageChannel.request("subs.extractName", mapOf("url" to prefill))
                    if (name.isEmpty()) name = result.str("name")
                }
                val result = RulesPageChannel.request(
                    "subs.edit.load",
                    if (entryId == null) emptyMap() else mapOf("subscriptionId" to entryId),
                )
                if (result.isNotEmpty()) {
                    val load = SubscriptionEditLoad.from(result)
                    groups = load.groups
                    templates = load.templates
                    if (isEdit) {
                        val entry = load.entry
                        if (entry == null) {
                            loadError = ui.text("subscriptionNotFound")
                        } else {
                            applyEntry(entry)
                        }
                    }
                } else if (isEdit) {
                    loadError = ui.text("subscriptionNotFound")
                }
                loading = false
            }

            LaunchedEffect(method) {
                if (!isEdit && method == "otherMode") {
                    otherModeLoading = true
                    val result = RulesPageChannel.request("subs.otherMode.load")
                    otherMode = if (result.isEmpty()) {
                        OtherModeState(
                            mode = "normal",
                            entries = emptyList(),
                            currentKeys = emptySet(),
                            error = ui.text("subsOtherModeLoadFailed"),
                        )
                    } else {
                        OtherModeState.from(result)
                    }
                    otherModeLoading = false
                }
            }

            val selectedTemplate = templates.firstOrNull { it.template == mirrorTemplate }
            LaunchedEffect(url, selectedTemplate?.template) {
                val template = selectedTemplate
                val address = url.trim()
                if (template == null || address.isEmpty()) {
                    preview = null
                } else {
                    val result = RulesPageChannel.request(
                        "subs.mirrorPreview",
                        mapOf("template" to template.template, "url" to address),
                    )
                    preview = result.strOrNull("url")
                }
            }

            BackHandler(enabled = true) { finish() }

            val title = if (isEdit) ui.text("subsEdit") else ui.text("subsAdd")
            val isLocal = if (isEdit) sourceType == "local" else method == "local"
            val importing = !isEdit && method == "otherMode"
            val selectedGroup = if (groups.any { it.id == groupId }) groupId else null

            RulesPageShell(
                ui = ui,
                title = title,
                notice = notice,
                onBack = { finish() },
                isLoading = submitting,
                actions = { env ->
                    if (!loading && loadError == null) {
                        RulesTopBarActions(
                            env = env,
                            confirmation = ComposeBarIconAction(
                                glyph = ComposeGlyphs.CHECK,
                                tooltip = env.text("subsSaveTooltip"),
                                enabled = !submitting,
                                onClick = { submit() },
                            ),
                        )
                    }
                },
                overlay = { env ->
                    if (groupDialog) {
                        RulesInputDialog(
                            title = ui.text("subsNewGroupTitle"),
                            initialValue = "",
                            env = dialogEnv,
                            selectAll = false,
                            validate = { value ->
                                if (value.trim().isEmpty()) ui.text("subsGroupNameRequired") else null
                            },
                            onConfirm = { groupName ->
                                groupDialog = false
                                scope.launch {
                                    val result = RulesPageChannel.request(
                                        "subs.createGroup",
                                        mapOf("name" to groupName),
                                    )
                                    val id = result.intOrNull("id")
                                    if (id != null) groupId = id
                                    refreshGroupsAndTemplates()
                                }
                            },
                            onDismiss = { groupDialog = false },
                        )
                    }
                },
            ) { env ->
                if (loading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ComposeCircleLoading(color = env.colors.primary)
                    }
                    return@RulesPageShell
                }
                val error = loadError
                if (error != null) {
                    RulesScrollPage(
                        listTopPadding = env.listTopPadding,
                        bottomSpace = env.bottomSpace,
                    ) {
                        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                            RulesInlineNotice(
                                message = error,
                                env = env,
                                glyph = ComposeGlyphs.ALERT_CIRCLE,
                                backgroundColor = env.colors.errorContainer,
                                foregroundColor = env.colors.onErrorContainer,
                            )
                        }
                    }
                    return@RulesPageShell
                }
                RulesScrollPage(
                    listTopPadding = env.listTopPadding,
                    bottomSpace = env.bottomSpace,
                ) {
                    if (!isEdit) {
                        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                            Column(
                                Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ComposeSegmentedControl(
                                    segments = listOf(
                                        "remote" to env.text("subsMethodRemote"),
                                        "local" to env.text("subsMethodLocal"),
                                        "otherMode" to env.text("subsMethodOtherMode"),
                                    ),
                                    value = method,
                                    onChanged = { next ->
                                        if (next != method) {
                                            method = next
                                            formError = null
                                            localWarning = null
                                        }
                                    },
                                    colors = env.colors,
                                    textScale = env.textScale,
                                    styles = env.styles,
                                )
                                ComposeText(
                                    text = env.text(
                                        when (method) {
                                            "local" -> "subsSourceLocalPick"
                                            "otherMode" -> "subsSourceOtherModePick"
                                            else -> "subsSourceRemoteDownload"
                                        },
                                    ),
                                    style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant),
                                )
                            }
                        }
                    }
                    formError?.let { message ->
                        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                            RulesInlineNotice(
                                message = message,
                                env = env,
                                glyph = ComposeGlyphs.ALERT_CIRCLE,
                                backgroundColor = env.colors.errorContainer,
                                foregroundColor = env.colors.onErrorContainer,
                            )
                        }
                    }
                    localWarning?.let { warning ->
                        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                            RulesInlineNotice(message = warning, env = env)
                        }
                    }
                    if (importing) {
                        OtherModeImportSection(
                            mode = otherMode,
                            loading = otherModeLoading || otherMode == null,
                            selectedKeys = selectedKeys,
                            env = env,
                            onToggle = { key, selected ->
                                selectedKeys = if (selected) selectedKeys + key else selectedKeys - key
                            },
                            onSelectAll = { selected ->
                                val available = otherMode?.entries.orEmpty()
                                    .filter { it.url !in otherMode?.currentKeys.orEmpty() }
                                    .map { it.url }
                                    .toSet()
                                selectedKeys = if (selected) available else emptySet()
                            },
                        )
                    } else {
                        RulesCardSection(title = env.text("subsInfoSection"), env = env) {
                            if (isLocal) {
                                RulesNavRow(
                                    title = localName ?: env.text(
                                        if (isEdit) "subsLocalRuleFile" else "subsPickFile",
                                    ),
                                    leadingGlyph = ComposeGlyphs.FILE_IMPORT,
                                    leadingIconSize = 20f,
                                    topRadius = 0f,
                                    bottomRadius = 0f,
                                    separatorVisible = false,
                                    env = env,
                                    onPressedChange = {},
                                    onClick = if (isEdit || picking) null else ({ pickFile() }),
                                    contentPaddingStart = 16f,
                                    contentPaddingEnd = 16f,
                                    verticalPadding = 8f,
                                    backgroundColor = null,
                                    trailing = if (isEdit) {
                                        null
                                    } else {
                                        {
                                            RulesTonalButton(
                                                label = env.text(
                                                    if (localName == null) "subsChoose" else "subsChange",
                                                ),
                                                env = env,
                                                onClick = if (picking) null else ({ pickFile() }),
                                                compact = true,
                                                background = env.colors.block,
                                            )
                                        }
                                    },
                                )
                                SheetField(label = env.text("subsNameOptional"), env = env) {
                                    RulesFilledField(
                                        value = name,
                                        onValueChange = { name = it },
                                        env = env,
                                        hint = env.text("subsNameEmptyFileName"),
                                        fieldPaddingH = 14f,
                                        imeAction = ImeAction.Done,
                                    )
                                }
                            } else {
                                SheetField(label = env.text("subsUrl"), env = env) {
                                    RulesFilledField(
                                        value = url,
                                        onValueChange = { url = it },
                                        env = env,
                                        hint = "https://example.com/rules.txt",
                                        keyboardType = KeyboardType.Uri,
                                        sensitive = true,
                                        imeAction = ImeAction.Next,
                                        fieldPaddingH = 14f,
                                        textStyle = env.styles.rowTitle(env.textScale, env.colors.onSurface)
                                            .copy(fontFeatureSettings = "tnum"),
                                    )
                                }
                                SheetField(label = env.text("subsNameOptional"), env = env) {
                                    RulesFilledField(
                                        value = name,
                                        onValueChange = { name = it },
                                        env = env,
                                        hint = env.text("subsNameEmptyUrlTail"),
                                        fieldPaddingH = 14f,
                                        imeAction = ImeAction.Done,
                                    )
                                }
                            }
                        }
                        if (!isLocal) {
                            MirrorCard(
                                templates = templates,
                                selected = selectedTemplate,
                                preview = preview,
                                useMirror = useMirror,
                                mirrorFallback = mirrorFallback,
                                env = env,
                                onUseMirrorChange = { value ->
                                    useMirror = value
                                    if (value && mirrorTemplate == null) {
                                        mirrorTemplate = templates.firstOrNull()?.template
                                    }
                                },
                                onTemplateChange = { mirrorTemplate = it },
                                onFallbackChange = { mirrorFallback = it },
                                onAddTemplate = { launchRulesPage("mirrorTemplates") },
                            )
                        }
                        RulesCardSection(title = env.text("subsGroupLabel"), env = env) {
                            Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                RulesChipRow {
                                    RulesFilterPill(
                                        label = env.text("subscriptionUngrouped"),
                                        selected = selectedGroup == null,
                                        env = env,
                                        onClick = { groupId = null },
                                        raisedColor = env.colors.block,
                                    )
                                    for (group in groups) {
                                        RulesFilterPill(
                                            label = group.name,
                                            selected = group.id == selectedGroup,
                                            env = env,
                                            onClick = { groupId = group.id },
                                            raisedColor = env.colors.block,
                                        )
                                    }
                                    RulesTonalChipButton(
                                        label = env.text("subsNewGroupShort"),
                                        env = env,
                                        onClick = { createGroup() },
                                        color = env.colors.block,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

private fun displayNameOf(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}.getOrNull()
