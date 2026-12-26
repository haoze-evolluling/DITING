package com.haoze.diting.rulespages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeBarIconAction
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeLinearProgress
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeNullStatus
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposeStatItem
import com.haoze.diting.composeshared.ComposeSwitch
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.showAppSnack
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class SubscriptionConfirmRequest(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val onConfirm: () -> Unit,
)

private data class GroupDialogRequest(
    val title: String,
    val initialValue: String,
    val groupId: Int?,
)

/** 「订阅列表」页面。 */
class SubscriptionsActivity : ComponentActivity() {
    private var largeConfirmState by mutableStateOf<RulesConfirmRequest?>(null)

    private fun installConfirmHandler() {
        RulesPagesHost.installConfirmHandler { byteLength, callback ->
            largeConfirmState = RulesConfirmRequest(byteLength, callback)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = RulesUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        installConfirmHandler()
        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            val dialogEnv = rememberRulesDialogEnv(ui)
            var entries by remember { mutableStateOf<List<SubscriptionEntry>?>(null) }
            var groups by remember { mutableStateOf<List<SubscriptionGroup>?>(null) }
            var groupFilter by remember { mutableStateOf<Int?>(null) }
            var update by remember { mutableStateOf(SubscriptionUpdateState.idle) }
            var pendingPrefill by remember { mutableStateOf(ui.prefillUrl) }
            var qrSheet by remember { mutableStateOf<Pair<String, String>?>(null) }
            var groupSheet by remember { mutableStateOf(false) }
            var groupDialog by remember { mutableStateOf<GroupDialogRequest?>(null) }
            var groupConfirm by remember { mutableStateOf<SubscriptionConfirmRequest?>(null) }
            var renameEntry by remember { mutableStateOf<SubscriptionEntry?>(null) }
            var confirm by remember { mutableStateOf<SubscriptionConfirmRequest?>(null) }
            var pollJob by remember { mutableStateOf<Job?>(null) }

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

            fun applyLoad(result: Map<String, Any?>) {
                entries = result.mapList("entries").map { SubscriptionEntry.from(it) }
                groups = result.mapList("groups").map { SubscriptionGroup.from(it) }
                groupFilter = result.intOrNull("groupFilter")
                update = SubscriptionUpdateState.from(result.map("update"))
            }

            fun load() {
                scope.launch {
                    val result = RulesPageChannel.request("subs.load")
                    if (result.isNotEmpty()) applyLoad(result)
                }
            }

            fun startUpdate(
                method: String,
                args: Map<String, Any?>,
                showLastMessage: Boolean,
            ) {
                if (pollJob?.isActive == true) return
                pollJob = scope.launch {
                    val poller = launch {
                        while (isActive) {
                            val stateResult = RulesPageChannel.request("subs.updateState")
                            if (stateResult.isNotEmpty()) {
                                update = SubscriptionUpdateState.from(stateResult)
                            }
                            delay(200L)
                        }
                    }
                    val result = RulesPageChannel.request(method, args)
                    poller.cancel()
                    val finalUpdate = result.map("update")?.let { SubscriptionUpdateState.from(it) }
                    if (finalUpdate != null) {
                        update = finalUpdate
                    } else {
                        val stateResult = RulesPageChannel.request("subs.updateState")
                        if (stateResult.isNotEmpty()) update = SubscriptionUpdateState.from(stateResult)
                    }
                    if (result.bool("empty")) {
                        showSnack(
                            result.strOrNull("lastMessage") ?: ui.text("subsNothingToUpdate"),
                            ComposeBannerLevel.INFO,
                            1600L,
                        )
                    } else if (showLastMessage) {
                        val message = result.strOrNull("lastMessage") ?: update.lastMessage
                        if (!message.isNullOrEmpty()) {
                            showSnack(message, ComposeBannerLevel.INFO, 2400L)
                        }
                    }
                    load()
                }
            }

            fun updateAll() {
                val current = entries.orEmpty()
                val targets = current.filter { it.enabled && it.isRemote }
                if (targets.isEmpty()) {
                    showSnack(ui.text("subsNothingToUpdate"), ComposeBannerLevel.INFO, 1600L)
                    return
                }
                startUpdate("subs.updateAll", emptyMap(), showLastMessage = true)
            }

            fun updateOne(entry: SubscriptionEntry) {
                startUpdate("subs.updateOne", mapOf("id" to entry.id), showLastMessage = false)
            }

            fun toggleEntry(entry: SubscriptionEntry, enabled: Boolean) {
                entries = entries?.map { if (it.id == entry.id) it.copy(enabled = enabled) else it }
                scope.launch {
                    RulesPageChannel.request(
                        "subs.setEnabled",
                        mapOf("id" to entry.id, "enabled" to enabled),
                    )
                    load()
                }
            }

            fun deleteEntry(entry: SubscriptionEntry) {
                confirm = SubscriptionConfirmRequest(
                    title = ui.text("subsDeleteTitle"),
                    message = ui.template("subsDeleteMessage", mapOf("name" to entry.name)),
                    confirmLabel = ui.text("commonDelete"),
                    onConfirm = {
                        scope.launch {
                            RulesPageChannel.request("subs.remove", mapOf("id" to entry.id))
                            load()
                        }
                    },
                )
            }

            fun createGroup() {
                groupDialog = GroupDialogRequest(
                    title = ui.text("subsNewGroupTitle"),
                    initialValue = "",
                    groupId = null,
                )
            }

            fun handlePendingTasks() {
                val tasks = RulesPagesTasks.take()
                tasks.snack?.let { showSnack(it, ComposeBannerLevel.INFO, 2400L) }
                if (tasks.updateAll) {
                    updateAll()
                } else if (tasks.updateIds.isNotEmpty()) {
                    startUpdate(
                        "subs.updateIds",
                        mapOf("ids" to tasks.updateIds),
                        showLastMessage = false,
                    )
                }
            }

            LaunchedEffect(Unit) {
                load()
                val prefill = pendingPrefill
                if (!prefill.isNullOrEmpty()) {
                    pendingPrefill = null
                    launchRulesPage("subscriptionEdit", prefillUrl = prefill)
                }
            }
            RulesOnResume {
                load()
                handlePendingTasks()
            }
            DisposableEffect(Unit) {
                onDispose { pollJob?.cancel() }
            }
            BackHandler(enabled = true) {
                when {
                    qrSheet != null -> qrSheet = null
                    groupSheet -> groupSheet = false
                    else -> finish()
                }
            }

            val currentEntries = entries.orEmpty()
            val currentGroups = groups.orEmpty()
            val selectedEntries = currentEntries.filter {
                groupFilter == null || it.groupId == groupFilter
            }
            val enabledCount = currentEntries.count { it.enabled }
            val lineCount = currentEntries.sumOf { it.ruleCount }
            val failedCount = currentEntries.count { it.isFailed }
            val cachedCount = currentEntries.count { it.health == "cached" }
            val updateBusy = update.isBusy
            val updatingAll = update.updatingAll

            RulesPageShell(
                ui = ui,
                title = ui.text("subsTitle"),
                notice = notice,
                onBack = { finish() },
                largeConfirm = largeConfirmState,
                onResolveLargeConfirm = { confirmed ->
                    val request = largeConfirmState
                    largeConfirmState = null
                    request?.callback(confirmed)
                },
                actions = { env ->
                    RulesTopBarActions(
                        env = env,
                        iconActions = listOf(
                            ComposeBarIconAction(
                                glyph = ComposeGlyphs.REFRESH,
                                tooltip = env.text("subsUpdateAll"),
                                enabled = !updatingAll,
                                loading = updatingAll,
                                onClick = { updateAll() },
                            ),
                            ComposeBarIconAction(
                                glyph = ComposeGlyphs.PLUS,
                                tooltip = env.text("subsAdd"),
                                onClick = { launchRulesPage("subscriptionEdit") },
                            ),
                            ComposeBarIconAction(
                                glyph = ComposeGlyphs.CLOCK,
                                tooltip = env.text("ruleVersionsTitle"),
                                onClick = { launchRulesPage("subscriptionVersions") },
                            ),
                        ),
                    )
                },
                overlay = { env ->
                    if (groupSheet) {
                        RulesGroupManageSheet(
                            groups = groups,
                            entries = currentEntries,
                            env = env,
                            onDismiss = { groupSheet = false },
                            onCreate = { createGroup() },
                            onRename = { group ->
                                groupDialog = GroupDialogRequest(
                                    title = ui.text("subsGroupRenameTitle"),
                                    initialValue = group.name,
                                    groupId = group.id,
                                )
                            },
                            onDelete = { group ->
                                groupConfirm = SubscriptionConfirmRequest(
                                    title = ui.text("subsGroupDeleteTitle"),
                                    message = ui.template(
                                        "subsGroupDeleteMessage",
                                        mapOf("name" to group.name),
                                    ),
                                    confirmLabel = ui.text("commonDelete"),
                                    onConfirm = {
                                        scope.launch {
                                            RulesPageChannel.request(
                                                "subs.deleteGroup",
                                                mapOf("id" to group.id),
                                            )
                                            if (groupFilter == group.id) groupFilter = null
                                            load()
                                        }
                                    },
                                )
                            },
                        )
                    }
                    qrSheet?.let { (name, url) ->
                        RulesQrSheet(
                            name = name,
                            url = url,
                            env = env,
                            onDismiss = { qrSheet = null },
                            onCopy = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("url", url))
                                showSnack(
                                    ui.template("commonCopied", mapOf("text" to url)),
                                    ComposeBannerLevel.INFO,
                                    4000L,
                                )
                            },
                        )
                    }
                    groupDialog?.let { request ->
                        RulesInputDialog(
                            title = request.title,
                            initialValue = request.initialValue,
                            env = dialogEnv,
                            selectAll = false,
                            validate = { value ->
                                if (value.trim().isEmpty()) ui.text("subsGroupNameRequired") else null
                            },
                            onConfirm = { name ->
                                groupDialog = null
                                scope.launch {
                                    if (request.groupId == null) {
                                        RulesPageChannel.request(
                                            "subs.createGroup",
                                            mapOf("name" to name),
                                        )
                                    } else {
                                        val result = RulesPageChannel.request(
                                            "subs.renameGroup",
                                            mapOf("id" to request.groupId, "name" to name),
                                        )
                                        if (!result.bool("ok", true)) {
                                            showSnack(ui.text("subsGroupDuplicate"), ComposeBannerLevel.INFO, 4000L)
                                        }
                                    }
                                    load()
                                }
                            },
                            onDismiss = { groupDialog = null },
                        )
                    }
                    groupConfirm?.let { request ->
                        RulesConfirmDialog(
                            title = request.title,
                            message = request.message,
                            confirmLabel = request.confirmLabel,
                            env = dialogEnv,
                            onConfirm = {
                                groupConfirm = null
                                request.onConfirm()
                            },
                            onDismiss = { groupConfirm = null },
                        )
                    }
                    renameEntry?.let { entry ->
                        RulesInputDialog(
                            title = ui.text("subsRenameTitle"),
                            initialValue = entry.name,
                            env = dialogEnv,
                            selectAll = false,
                            validate = { value ->
                                if (value.trim().isEmpty()) ui.text("subsNameRequired") else null
                            },
                            onConfirm = { name ->
                                renameEntry = null
                                scope.launch {
                                    RulesPageChannel.request(
                                        "subs.rename",
                                        mapOf("id" to entry.id, "name" to name),
                                    )
                                    load()
                                }
                            },
                            onDismiss = { renameEntry = null },
                        )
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
                },
            ) { env ->
                RulesLazyPage(
                    listTopPadding = env.listTopPadding,
                    bottomSpace = env.bottomSpace,
                ) {
                    item {
                        Column(Modifier.fillMaxWidth()) {
                            RulesStatCard(
                                stats = buildList {
                                    add(
                                        ComposeStatItem(
                                            label = env.text("subsCount"),
                                            value = currentEntries.size.toString(),
                                        ),
                                    )
                                    add(
                                        ComposeStatItem(
                                            label = env.text("commonEnabled"),
                                            value = enabledCount.toString(),
                                            color = env.colors.success,
                                        ),
                                    )
                                    add(
                                        ComposeStatItem(
                                            label = env.text("subsRuleCount"),
                                            value = formatCount(lineCount),
                                        ),
                                    )
                                    if (failedCount > 0) {
                                        add(
                                            ComposeStatItem(
                                                label = env.text("subsAbnormal"),
                                                value = failedCount.toString(),
                                                color = env.colors.destructive,
                                            ),
                                        )
                                    }
                                    if (cachedCount > 0) {
                                        add(
                                            ComposeStatItem(
                                                label = env.text("subscriptionHealthCached"),
                                                value = cachedCount.toString(),
                                                color = env.colors.warning,
                                            ),
                                        )
                                    }
                                },
                                env = env,
                            )
                            if (entries == null && !updatingAll) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 16.dp, top = 16.dp),
                                ) {
                                    ComposeLinearProgress(
                                        value = null,
                                        colors = env.colors,
                                        minHeight = 3f,
                                    )
                                }
                            }
                            val percent = kotlin.math.round(update.progress * 100f).toInt().coerceIn(0, 100)
                            val progressValue = if (update.totalCount > 1) {
                                "${update.currentIndex}/${update.totalCount} · $percent%"
                            } else {
                                "$percent%"
                            }
                            RulesUpdateProgressBar(
                                progress = update.progress,
                                visible = update.progressVisible,
                                text = env.text("subsUpdating"),
                                value = progressValue,
                                padding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp),
                                env = env,
                            )
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                            ) {
                                RulesGroupChips(
                                    groups = currentGroups,
                                    value = groupFilter,
                                    totalCount = currentEntries.size,
                                    env = env,
                                    onSelect = { groupFilter = it },
                                    onCreate = { createGroup() },
                                    onManage = { groupSheet = true },
                                )
                            }
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                val groupName = currentGroups.firstOrNull { it.id == groupFilter }?.name
                                    ?: env.text("subscriptionUngrouped")
                                ComposeText(
                                    text = if (groupFilter == null) {
                                        env.template("subsTotal", mapOf("count" to currentEntries.size))
                                    } else {
                                        env.template(
                                            "subsGroupTotal",
                                            mapOf("groupName" to groupName, "count" to selectedEntries.size),
                                        )
                                    },
                                    style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant),
                                )
                            }
                        }
                    }
                    if (entries != null && currentEntries.isEmpty()) {
                        item {
                            Box(Modifier.fillMaxWidth().heightIn(min = 300.dp)) {
                                ComposeNullStatus(
                                    label = env.text("subsEmptyLabel"),
                                    description = env.text("subsEmptyDescription"),
                                    colors = env.colors,
                                    textScale = env.textScale,
                                    styles = env.styles,
                                    illustration = ComposeEmptyIllustration.RULES,
                                    minHeight = 300f,
                                    action = {
                                        RulesFilledButton(
                                            label = env.text("subsAdd"),
                                            env = env,
                                            onClick = { launchRulesPage("subscriptionEdit") },
                                        )
                                    },
                                )
                            }
                        }
                    } else if (selectedEntries.isNotEmpty()) {
                        item {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                for (entry in selectedEntries) {
                                    SubscriptionCard(
                                        entry = entry,
                                        isUpdating = update.updatingIds.contains(entry.id),
                                        busy = updateBusy,
                                        update = update,
                                        env = env,
                                        onToggle = { toggleEntry(entry, it) },
                                        onUpdate = { updateOne(entry) },
                                        onDelete = { deleteEntry(entry) },
                                        onRename = { renameEntry = entry },
                                        onConfigure = {
                                            launchRulesPage("subscriptionEdit", subscriptionId = entry.id)
                                        },
                                        onQr = { qrSheet = entry.name to entry.url },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        RulesRowsSection(
                            title = env.text("hubModuleMore"),
                            count = 3,
                            env = env,
                        ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            when (index) {
                                0 -> RulesNavRow(
                                    title = env.text("autoUpdateTitle"),
                                    leadingGlyph = ComposeGlyphs.REFRESH,
                                    leadingIconSize = 24f,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = { launchRulesPage("autoUpdate") },
                                )
                                1 -> RulesNavRow(
                                    title = env.text("mirrorTplTitle"),
                                    leadingGlyph = ComposeGlyphs.FLIP_HORIZONTAL,
                                    leadingIconSize = 24f,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = { launchRulesPage("mirrorTemplates") },
                                )
                                else -> RulesNavRow(
                                    title = env.text("customResourcesTitle"),
                                    leadingGlyph = ComposeGlyphs.USER,
                                    leadingIconSize = 24f,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    env = env,
                                    onPressedChange = onPressedChange,
                                    onClick = {
                                        com.haoze.diting.rootpages.openFlutterRoute(
                                            this@SubscriptionsActivity,
                                            "/config/user-agents",
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        installConfirmHandler()
    }

    override fun onPause() {
        RulesPagesHost.installConfirmHandler(null)
        largeConfirmState?.let { it.callback(false) }
        largeConfirmState = null
        super.onPause()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubscriptionCard(
    entry: SubscriptionEntry,
    isUpdating: Boolean,
    busy: Boolean,
    update: SubscriptionUpdateState,
    env: RulesEnv,
    onToggle: (Boolean) -> Unit,
    onUpdate: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onConfigure: () -> Unit,
    onQr: () -> Unit,
) {
    val hasError = entry.isFailed
    val mirror = entry.mirrorTemplate
    RulesCard(
        colors = env.colors,
        error = hasError,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.fillMaxWidth().alpha(if (entry.enabled) 1f else 0.6f),
        ) {
            ComposeListRow(
                title = entry.name,
                subtitle = "${entry.groupKey} · " + env.text(
                    if (entry.sourceType == "local") "subscriptionSourceLocal" else "subscriptionSourceRemote",
                ),
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
                topRadius = 0f,
                bottomRadius = 0f,
                separatorVisible = false,
                leadingGlyph = if (entry.isRemote) ComposeGlyphs.CLOUD_NETWORK else ComposeGlyphs.FILE_IMPORT,
                leadingColor = if (hasError) env.colors.error else env.colors.primary,
                backgroundColor = null,
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (isUpdating || entry.isImporting) {
                            Box(Modifier.padding(end = 4.dp)) {
                                ComposeCircleLoading(
                                    color = env.colors.primary,
                                    size = 16f,
                                )
                            }
                        }
                        ComposeSwitch(
                            value = entry.enabled,
                            colors = env.colors,
                            onChanged = onToggle,
                        )
                        ComposePopupMenuBox(
                            items = buildList {
                                add(
                                    ComposeMenuItem(
                                        label = env.text(
                                            if (entry.isRemote) "subsUpdateNow" else "subsReimport",
                                        ),
                                        glyph = ComposeGlyphs.REFRESH,
                                        onPressed = if (busy) null else ({ onUpdate() }),
                                    ),
                                )
                                add(
                                    ComposeMenuItem(
                                        label = env.text("subsEdit"),
                                        glyph = ComposeGlyphs.ADJUSTMENTS,
                                        onPressed = if (busy) null else ({ onConfigure() }),
                                    ),
                                )
                                add(
                                    ComposeMenuItem(
                                        label = env.text("subsRename"),
                                        glyph = ComposeGlyphs.PENCIL,
                                        onPressed = { onRename() },
                                    ),
                                )
                                if (entry.isRemote) {
                                    add(
                                        ComposeMenuItem(
                                            label = env.text("subsQrCode"),
                                            glyph = ComposeGlyphs.QRCODE,
                                            onPressed = if (busy) null else ({ onQr() }),
                                        ),
                                    )
                                }
                                add(
                                    ComposeMenuItem(
                                        label = env.text("subsDeleteTitle"),
                                        glyph = ComposeGlyphs.TRASH,
                                        danger = true,
                                        onPressed = { onDelete() },
                                    ),
                                )
                            },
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
                },
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RulesMetaChip(
                        label = env.template(
                            "subsRuleCountValue",
                            mapOf("count" to formatCount(entry.ruleCount)),
                        ),
                        env = env,
                    )
                    RulesMetaChip(
                        label = if (entry.lastUpdated <= 0) {
                            env.text("subsNeverUpdated")
                        } else {
                            formatTimestamp(entry.lastUpdated)
                        },
                        env = env,
                    )
                    if (entry.health != "ok") {
                        RulesMetaChip(
                            label = env.text(
                                when (entry.health) {
                                    "unchanged" -> "subscriptionHealthUnchanged"
                                    "cached" -> "subscriptionHealthCached"
                                    "failed" -> "subscriptionHealthFailed"
                                    else -> "subscriptionHealthOk"
                                },
                            ),
                            env = env,
                        )
                    }
                    if (entry.consecutiveFailureCount > 0) {
                        RulesMetaChip(
                            label = env.template(
                                "subsConsecutiveFailures",
                                mapOf("count" to entry.consecutiveFailureCount),
                            ),
                            env = env,
                        )
                    }
                    if (!entry.isRemote) {
                        RulesMetaChip(label = env.text("subsLocalFileSubscription"), env = env)
                    }
                    if (mirror != null) {
                        RulesMetaChip(
                            label = env.text(
                                if (entry.mirrorFallback) "subsMirrorFallbackShort" else "subsMirrorNoFallback",
                            ),
                            env = env,
                        )
                    }
                }
                ComposeText(
                    text = if (entry.isRemote) entry.url else subscriptionFileNameOf(entry.url),
                    style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant)
                        .copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (mirror != null) {
                    ComposeText(
                        text = env.template("subsMirrorName", mapOf("mirror" to mirror)),
                        style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant)
                            .copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (hasError) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        com.haoze.diting.composeshared.TablerIcon(
                            glyph = ComposeGlyphs.ALERT_CIRCLE,
                            size = 16f,
                            color = env.colors.error,
                            styles = env.styles,
                        )
                        Box(Modifier.weight(1f)) {
                            ComposeText(
                                text = entry.importError ?: env.text("subsLastUpdateFailed"),
                                style = env.styles.supporting(env.textScale, env.colors.error),
                            )
                        }
                    }
                }
                ComposeText(
                    text = env.template(
                        "subsRulesStored",
                        mapOf(
                            "action" to formatCount(entry.ruleCount),
                            "ruleCount" to env.text(
                                if (entry.isRemote) "subsActionRemote" else "subsActionLocal",
                            ),
                        ),
                    ),
                    style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant),
                )
            }
            val cardProgress = if (update.cardProgressId == entry.id) update.cardProgress else 0f
            val cardVisible = update.cardProgressId == entry.id && update.cardProgressVisible
            val percent = kotlin.math.round(cardProgress * 100f).toInt().coerceIn(0, 100)
            RulesUpdateProgressBar(
                progress = cardProgress,
                visible = cardVisible,
                text = env.text("subsUpdating"),
                value = "$percent%",
                padding = PaddingValues(start = 16.dp, top = 0.dp, end = 16.dp, bottom = 12.dp),
                env = env,
            )
        }
    }
}
