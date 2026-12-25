package com.haoze.diting.troubleshooting

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeBanner
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeNoticeDialog
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeOverflowMenuButton
import com.haoze.diting.composeshared.ComposeSegmentedControl
import com.haoze.diting.composeshared.ComposeSheet
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.showAppSnack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface TroubleshootingScreen {
    data class Main(val tab: String = "issues") : TroubleshootingScreen
    data class CodeDetail(val code: String) : TroubleshootingScreen
    data class LogContent(val kind: String, val name: String) : TroubleshootingScreen
}

private data class ReportSheetRequest(val selectedCode: String?)

@Composable
internal fun TroubleshootingApp(
    state: TroubleshootingUiState,
    styles: ComposeTextStyles,
    initialScreen: TroubleshootingScreen,
    onFinish: () -> Unit,
) {
    ProvideFontScale(fontScale = 1f) {
        val context = LocalContext.current
        val colors = state.colors
        val textScale = state.textScale
        val strings = state.strings
        val scope = rememberCoroutineScope()
        val stack = remember {
            mutableStateListOf<TroubleshootingScreen>().apply { add(initialScreen) }
        }
        val notice = remember { ComposeNoticeState() }
        val levelTitles = remember(strings) {
            mapOf(
                ComposeBannerLevel.INFO to strings.infoTitle,
                ComposeBannerLevel.SUCCESS to strings.successTitle,
                ComposeBannerLevel.WARNING to strings.warningTitle,
                ComposeBannerLevel.ERROR to strings.errorTitle,
            )
        }
        var tab by remember {
            mutableStateOf((initialScreen as? TroubleshootingScreen.Main)?.tab ?: "issues")
        }
        var level by remember { mutableStateOf(IssueLevelFilter.ALL) }
        var module by remember { mutableStateOf<String?>(null) }
        var events by remember { mutableStateOf<List<RuntimeEvent>?>(null) }
        var logs by remember { mutableStateOf<List<TroubleshootLogEntry>?>(null) }
        var status by remember { mutableStateOf<RuntimeLogStatus?>(null) }
        var health by remember { mutableStateOf<DbHealthSnapshot?>(null) }
        var busy by remember { mutableStateOf(false) }
        var logSheet by remember { mutableStateOf<TroubleshootLogEntry?>(null) }
        var sheetBusy by remember { mutableStateOf(false) }
        var reportSheet by remember { mutableStateOf<ReportSheetRequest?>(null) }

        fun snack(message: String, level: Int = ComposeBannerLevel.INFO) {
            notice.showAppSnack(message, levelTitles, strings.gotIt, level = level)
        }
        fun loadEvents() {
            scope.launch {
                val next = withContext(Dispatchers.IO) { TroubleshootingNative.readEvents(500) }
                events = next
            }
        }
        fun loadLogs() {
            scope.launch {
                val next = withContext(Dispatchers.IO) { TroubleshootingNative.listLogs(context) }
                logs = next
            }
        }
        fun refreshStatus() {
            scope.launch {
                val next = withContext(Dispatchers.IO) { TroubleshootingNative.runtimeStatus(context) }
                status = next
            }
        }
        fun refreshHealth() {
            scope.launch {
                val next = withContext(Dispatchers.IO) { TroubleshootingNative.dbHealth(context) }
                health = next
            }
        }

        LaunchedEffect(Unit) {
            loadEvents()
            loadLogs()
            refreshStatus()
            refreshHealth()
        }
        LaunchedEffect(tab) {
            if (tab == "logs") loadLogs()
        }
        LaunchedEffect(status?.capturing) {
            if (status?.capturing == true) {
                while (true) {
                    delay(2000)
                    val next = withContext(Dispatchers.IO) { TroubleshootingNative.runtimeStatus(context) }
                    status = next
                }
            }
        }
        val lifecycleOwner = context as? LifecycleOwner
        DisposableEffect(lifecycleOwner) {
            if (lifecycleOwner == null) return@DisposableEffect onDispose {}
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    refreshStatus()
                    loadEvents()
                    loadLogs()
                    refreshHealth()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        fun leaveTop() {
            if (stack.size > 1) stack.removeAt(stack.lastIndex) else onFinish()
        }

        fun exportFilteredEvents() {
            if (busy) return
            val filtered = filterIssueEvents(events.orEmpty(), level, module)
            if (filtered.isEmpty()) return
            busy = true
            scope.launch {
                val text = filtered.joinToString("\n") { it.raw }
                val shared = withContext(Dispatchers.IO) {
                    TroubleshootingNative.shareText(context, text, "runtime-events.txt")
                }
                busy = false
                snack(if (shared) strings.logsShared else strings.logsShareFailed)
            }
        }
        fun shareAllLogs() {
            if (busy) return
            busy = true
            scope.launch {
                val shared = withContext(Dispatchers.IO) { TroubleshootingNative.shareAllLogs(context) }
                busy = false
                snack(if (shared) strings.logsShared else strings.logsShareFailed)
            }
        }
        fun downloadAllLogs() {
            if (busy) return
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) { TroubleshootingNative.downloadAllLogs(context) }
                busy = false
                snack(
                    if (result.ok) {
                        strings.logsDownloadedCountText(result.saved)
                    } else {
                        strings.logsDownloadFailed
                    },
                )
            }
        }
        fun clearAllLogs() {
            if (busy) return
            notice.showDialog(
                ComposeNoticeDialog(
                    title = strings.logsClearAllTitle,
                    body = strings.logsClearAllBody,
                    confirmLabel = strings.commonDelete,
                    cancelLabel = strings.commonCancel,
                    destructive = true,
                    onConfirm = {
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                TroubleshootingNative.clearAllLogs(context)
                            }
                            val next = withContext(Dispatchers.IO) { TroubleshootingNative.listLogs(context) }
                            logs = next
                            busy = false
                            snack(
                                if (result.total > 0) {
                                    strings.logsClearedAllText(result.runtime, result.crash)
                                } else {
                                    strings.logsEmpty
                                },
                            )
                        }
                    },
                ),
            )
        }

        fun menuItems(): List<ComposeMenuItem> = when (tab) {
            "issues" -> listOf(
                ComposeMenuItem(
                    label = strings.menuRefresh,
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.REFRESH,
                    onPressed = {
                        loadEvents()
                        refreshStatus()
                        refreshHealth()
                    },
                ),
                ComposeMenuItem(
                    label = strings.menuExportEvents,
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.SEND,
                    onPressed = if (!events.isNullOrEmpty() && !busy) ({ exportFilteredEvents() }) else null,
                ),
                ComposeMenuItem(
                    label = strings.menuExportReport,
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.FILE_EXPORT,
                    onPressed = { reportSheet = ReportSheetRequest(null) },
                ),
            )
            "codes" -> listOf(
                ComposeMenuItem(
                    label = strings.menuExportReport,
                    glyph = com.haoze.diting.composeshared.ComposeGlyphs.FILE_EXPORT,
                    onPressed = { reportSheet = ReportSheetRequest(null) },
                ),
            )
            else -> {
                val canAct = !logs.isNullOrEmpty() && !busy
                listOf(
                    ComposeMenuItem(
                        label = strings.menuRefresh,
                        glyph = com.haoze.diting.composeshared.ComposeGlyphs.REFRESH,
                        onPressed = { loadLogs() },
                    ),
                    ComposeMenuItem(
                        label = strings.menuShareAll,
                        glyph = com.haoze.diting.composeshared.ComposeGlyphs.SEND,
                        onPressed = if (canAct) ({ shareAllLogs() }) else null,
                    ),
                    ComposeMenuItem(
                        label = strings.menuDownloadAll,
                        glyph = com.haoze.diting.composeshared.ComposeGlyphs.CLOUD_DOWNLOAD,
                        onPressed = if (canAct) ({ downloadAllLogs() }) else null,
                    ),
                    ComposeMenuItem(
                        label = strings.menuClearAll,
                        glyph = com.haoze.diting.composeshared.ComposeGlyphs.TRASH,
                        danger = true,
                        onPressed = if (canAct) ({ clearAllLogs() }) else null,
                    ),
                )
            }
        }

        BackHandler(onBack = { leaveTop() })
        Box(Modifier.fillMaxSize().background(colors.page)) {
            when (val screen = stack.last()) {
                is TroubleshootingScreen.Main -> {
                    Box(Modifier.fillMaxSize()) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .padding(top = state.listTopPadding.dp),
                        ) {
                            Box(Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 4.dp)) {
                                ComposeSegmentedControl(
                                    segments = listOf(
                                        "issues" to strings.tabEvents,
                                        "codes" to strings.tabCodes,
                                        "logs" to strings.tabLogs,
                                    ),
                                    value = tab,
                                    onChanged = { tab = it },
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                )
                            }
                            when (tab) {
                                "issues" -> TroubleshootingIssuesView(
                                    state = state,
                                    styles = styles,
                                    events = events,
                                    level = level,
                                    module = module,
                                    onLevelChanged = { level = it },
                                    onModuleChanged = { module = it },
                                    status = status,
                                    busyStatus = busy,
                                    onRefreshStatus = { refreshStatus() },
                                    onToggleCapturing = { value ->
                                        if (!value) {
                                            scope.launch {
                                                busy = true
                                                withContext(Dispatchers.IO) {
                                                    TroubleshootingNative.stopRuntimeLog(context)
                                                }
                                                refreshStatus()
                                                busy = false
                                                snack(strings.stoppedToast)
                                            }
                                        } else {
                                            val detailed = status?.detailed ?: false
                                            notice.showDialog(
                                                ComposeNoticeDialog(
                                                    title = strings.startTitle,
                                                    body = strings.startBody,
                                                    confirmLabel = strings.confirmStart,
                                                    cancelLabel = strings.commonCancel,
                                                    onConfirm = {
                                                        scope.launch {
                                                            busy = true
                                                            val started = withContext(Dispatchers.IO) {
                                                                TroubleshootingNative.startRuntimeLog(context, detailed)
                                                            }
                                                            refreshStatus()
                                                            busy = false
                                                            snack(
                                                                if (started) strings.startedToast else strings.startFailedToast,
                                                            )
                                                        }
                                                    },
                                                ),
                                            )
                                        }
                                    },
                                    onSetMode = { detailed ->
                                        scope.launch {
                                            busy = true
                                            val next = withContext(Dispatchers.IO) {
                                                TroubleshootingNative.setRuntimeLogMode(context, detailed)
                                            }
                                            status = next
                                            busy = false
                                        }
                                    },
                                    health = health,
                                    onRefreshHealth = { refreshHealth() },
                                    onOpenCode = { code ->
                                        stack.add(TroubleshootingScreen.CodeDetail(code))
                                    },
                                )
                                "codes" -> TroubleshootingCodesView(
                                    state = state,
                                    styles = styles,
                                    recentCount = errorRecordsFromEvents(events.orEmpty()).size,
                                    onOpenCode = { code ->
                                        stack.add(TroubleshootingScreen.CodeDetail(code))
                                    },
                                )
                                else -> TroubleshootingLogsView(
                                    state = state,
                                    styles = styles,
                                    logs = logs,
                                    onOpen = { entry -> logSheet = entry },
                                )
                            }
                        }
                        ComposeTopBar(
                            title = strings.title,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topInset = state.topInset,
                            modifier = Modifier.align(Alignment.TopCenter),
                            showBack = true,
                            onBack = { leaveTop() },
                            actions = {
                                ComposeOverflowMenuButton(
                                    items = menuItems(),
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                )
                            },
                        )
                    }
                }
                is TroubleshootingScreen.CodeDetail -> ErrorCodeDetailScreen(
                    state = state,
                    styles = styles,
                    code = screen.code,
                    onBack = { leaveTop() },
                    onCopyCode = { code ->
                        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("error-code", code))
                        snack(strings.codeCopied)
                    },
                    onExportReport = { code -> reportSheet = ReportSheetRequest(code) },
                )
                is TroubleshootingScreen.LogContent -> TroubleshootingLogContentScreen(
                    state = state,
                    styles = styles,
                    kind = screen.kind,
                    name = screen.name,
                    onBack = { leaveTop() },
                    onShared = { shared -> snack(if (shared) strings.logsShared else strings.logsShareFailed) },
                )
            }

            logSheet?.let { entry ->
                ComposeSheet(
                    onDismiss = { logSheet = null },
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    title = entry.name,
                    topInset = state.topInset,
                    onClose = { logSheet = null },
                ) {
                    LogDetailSheetContent(
                        state = state,
                        styles = styles,
                        entry = entry,
                        busy = sheetBusy,
                        onOpenContent = {
                            logSheet = null
                            stack.add(TroubleshootingScreen.LogContent(entry.kind, entry.name))
                        },
                        onShare = {
                            if (sheetBusy) return@LogDetailSheetContent
                            sheetBusy = true
                            scope.launch {
                                val shared = withContext(Dispatchers.IO) {
                                    TroubleshootingNative.shareLog(context, entry.kind, entry.name)
                                }
                                sheetBusy = false
                                if (shared) {
                                    logSheet = null
                                    loadLogs()
                                    snack(strings.logsShared)
                                } else {
                                    snack(strings.logsShareFailed, ComposeBannerLevel.ERROR)
                                }
                            }
                        },
                        onDownload = {
                            if (sheetBusy) return@LogDetailSheetContent
                            sheetBusy = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    TroubleshootingNative.downloadLog(context, entry.kind, entry.name)
                                }
                                sheetBusy = false
                                if (result.ok) {
                                    logSheet = null
                                    loadLogs()
                                    snack(
                                        strings.logsDownloadedText(result.path ?: strings.logsDownloadsDir),
                                    )
                                } else {
                                    snack(strings.logsDownloadFailed, ComposeBannerLevel.ERROR)
                                }
                            }
                        },
                        onDelete = {
                            if (sheetBusy) return@LogDetailSheetContent
                            notice.showDialog(
                                ComposeNoticeDialog(
                                    title = strings.logsDeleteTitle,
                                    body = strings.logsDeleteBodyText(entry.name),
                                    confirmLabel = strings.commonDelete,
                                    cancelLabel = strings.commonCancel,
                                    destructive = true,
                                    onConfirm = {
                                        sheetBusy = true
                                        scope.launch {
                                            val deleted = withContext(Dispatchers.IO) {
                                                TroubleshootingNative.deleteLog(context, entry.kind, entry.name)
                                            }
                                            sheetBusy = false
                                            if (deleted) {
                                                logSheet = null
                                                loadLogs()
                                                snack(strings.logsDeleted)
                                            } else {
                                                snack(strings.logsDeleteFailed, ComposeBannerLevel.ERROR)
                                            }
                                        }
                                    },
                                ),
                            )
                        },
                    )
                }
            }

            reportSheet?.let { request ->
                ComposeSheet(
                    onDismiss = { reportSheet = null },
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    topInset = state.topInset,
                ) {
                    ErrorReportSheetContent(
                        state = state,
                        styles = styles,
                        onExport = { description, includeEvents, onDone ->
                            TroubleshootingBridge.exportReport(
                                selectedCode = request.selectedCode,
                                description = description,
                                includeEvents = includeEvents,
                            ) { shared ->
                                onDone(shared)
                                if (shared) reportSheet = null
                                snack(
                                    if (shared) strings.reportExported else strings.reportFailed,
                                    if (shared) ComposeBannerLevel.INFO else ComposeBannerLevel.ERROR,
                                )
                            }
                        },
                    )
                }
            }

            ComposeBanner(
                message = notice.banner,
                visible = notice.showBanner,
                colors = colors,
                textScale = textScale,
                styles = styles,
                topInset = state.topInset,
                onHidden = { notice.showBanner = false },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
        notice.dialog?.let { dialog ->
            ComposeAlertDialog(
                dialog = dialog,
                colors = colors,
                textScale = textScale,
                styles = styles,
                onDismiss = { notice.dialog = null },
            )
        }
    }
}
