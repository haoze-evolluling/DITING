package com.haoze.diting.configtransfer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeBanner
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeNoticeDialog
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.showAppSnack
import kotlinx.coroutines.launch

internal interface ConfigTransferRequester {
    suspend fun request(
        method: String,
        args: Map<String, Any?> = emptyMap(),
    ): Result<Map<String, Any?>>
}

private enum class ConfigTransferRoute { MAIN, IO, AUTO, HISTORY, WEBDAV }

/**
 * 「备份与迁移」及其全部子页面的 Compose 容器：维护子页面栈、忙碌状态、
 * 提示条与对话框；真正的导出/导入/备份/恢复/WebDAV 操作通过 [requester]
 * 交回 Flutter 侧既有实现。
 */
@Composable
internal fun ConfigTransferApp(
    state: ConfigTransferUiState,
    styles: ComposeTextStyles,
    requester: ConfigTransferRequester,
    onFinish: () -> Unit,
) {
    ProvideFontScale(fontScale = 1f) {
        val strings = state.strings
        val colors = state.colors
        val textScale = state.textScale
        val scope = rememberCoroutineScope()
        val notice = remember { ComposeNoticeState() }
        val levelTitles = remember(
            strings.noticeInfo,
            strings.noticeSuccess,
            strings.noticeWarning,
            strings.noticeError,
        ) {
            mapOf(
                ComposeBannerLevel.INFO to strings.noticeInfo,
                ComposeBannerLevel.SUCCESS to strings.noticeSuccess,
                ComposeBannerLevel.WARNING to strings.noticeWarning,
                ComposeBannerLevel.ERROR to strings.noticeError,
            )
        }
        val holder = rememberSaveableStateHolder()
        val stack = remember {
            mutableStateListOf(ConfigTransferRoute.MAIN).apply {
                when (state.initialScreen) {
                    "io" -> add(ConfigTransferRoute.IO)
                    "auto" -> add(ConfigTransferRoute.AUTO)
                    "history" -> add(ConfigTransferRoute.HISTORY)
                    "webdav" -> add(ConfigTransferRoute.WEBDAV)
                }
            }
        }
        var busy by remember { mutableStateOf<String?>(null) }
        var inFlight by remember { mutableStateOf(false) }
        var davBusy by remember { mutableStateOf(false) }
        var selectedGroups by remember {
            mutableStateOf(ConfigTransferGroups.allKeys.toSet())
        }
        var restoringName by remember { mutableStateOf<String?>(null) }
        var numberDialog by remember { mutableStateOf<ConfigTransferNumberDialog?>(null) }
        var importDialog by remember { mutableStateOf<ConfigTransferImportDialog?>(null) }
        // WebDAV 输入使用本地副本即时回显，避免每次按键等待 Dart 往返；重置时清空。
        var davServer by remember { mutableStateOf(state.state.davServer) }
        var davUsername by remember { mutableStateOf(state.state.davUsername) }
        var davPassword by remember { mutableStateOf(state.state.davPassword) }
        var davPath by remember { mutableStateOf(state.state.davPath) }

        fun showSnack(message: String) {
            if (message.isEmpty()) return
            notice.showAppSnack(
                message = message,
                levelTitles = levelTitles,
                gotItLabel = strings.gotIt,
                durationMillis = 4000L,
            )
        }

        fun applyDialog(map: Map<String, Any?>) {
            ConfigTransferImportDialog.fromMap(map["dialog"] as? Map<*, *>)?.let {
                importDialog = it
            }
        }

        fun launchRequest(
            method: String,
            args: Map<String, Any?> = emptyMap(),
            busyLabel: String? = null,
            onSuccess: (Map<String, Any?>) -> Unit = {},
        ) {
            if (inFlight) return
            inFlight = true
            if (busyLabel != null) busy = busyLabel
            scope.launch {
                val result = requester.request(method, args)
                inFlight = false
                if (busyLabel != null) busy = null
                result
                    .onSuccess { onSuccess(it) }
                    .onFailure { showSnack(strings.genericRetry) }
            }
        }

        fun sendSilently(method: String, args: Map<String, Any?> = emptyMap()) {
            scope.launch { requester.request(method, args) }
        }

        fun goBack() {
            if (stack.size > 1) {
                stack.removeAt(stack.lastIndex)
                busy = null
                restoringName = null
            } else {
                onFinish()
            }
        }

        val onBack: () -> Unit = { goBack() }

        val mainActions = ConfigTransferMainActions(
            onBack = onBack,
            onOpenIo = {
                selectedGroups = ConfigTransferGroups.allKeys.toSet()
                stack.add(ConfigTransferRoute.IO)
            },
            onOpenAuto = {
                busy = null
                stack.add(ConfigTransferRoute.AUTO)
            },
            onOpenHistory = {
                restoringName = null
                stack.add(ConfigTransferRoute.HISTORY)
            },
            onOpenWebdav = {
                davBusy = false
                stack.add(ConfigTransferRoute.WEBDAV)
            },
        )
        val ioActions = ConfigTransferIoActions(
            onBack = onBack,
            onToggleGroup = { key ->
                selectedGroups = if (key in selectedGroups) {
                    selectedGroups - key
                } else {
                    selectedGroups + key
                }
            },
            onToggleAll = {
                selectedGroups = if (
                    selectedGroups.size == ConfigTransferGroups.allKeys.size
                ) {
                    emptySet()
                } else {
                    ConfigTransferGroups.allKeys.toSet()
                }
            },
            onExport = { groups ->
                launchRequest(
                    method = "export",
                    args = mapOf("groups" to groups.toList()),
                    busyLabel = strings.ioBusyExporting,
                ) { map ->
                    showSnack(map["message"] as? String ?: "")
                }
            },
            onImport = {
                launchRequest(
                    method = "import",
                    busyLabel = strings.ioBusyPickingImport,
                ) { map ->
                    if (map["cancelled"] == true) {
                        showSnack(strings.ioImportCancelled)
                    } else {
                        applyDialog(map)
                    }
                }
            },
        )
        val autoActions = ConfigTransferAutoActions(
            onBack = onBack,
            onToggleEnabled = { value ->
                sendSilently("setAutoEnabled", mapOf("value" to value))
            },
            onEditInterval = {
                numberDialog = ConfigTransferNumberDialog(
                    title = strings.autoIntervalDialogTitle,
                    initial = state.state.autoIntervalHours.toString(),
                    suffix = strings.autoHoursUnit,
                    min = state.state.intervalMin,
                    max = state.state.intervalMax,
                    invalidMessage = strings.autoIntervalInvalid,
                    submitLabel = strings.submit,
                    cancelLabel = strings.cancel,
                    onConfirm = { value ->
                        sendSilently("setAutoInterval", mapOf("value" to value))
                    },
                )
            },
            onEditRetention = {
                numberDialog = ConfigTransferNumberDialog(
                    title = strings.autoRetentionDialogTitle,
                    initial = state.state.autoRetentionDays.toString(),
                    suffix = strings.autoDaysUnit,
                    min = state.state.retentionMin,
                    max = state.state.retentionMax,
                    invalidMessage = strings.autoRetentionInvalid,
                    submitLabel = strings.submit,
                    cancelLabel = strings.cancel,
                    onConfirm = { value ->
                        sendSilently("setAutoRetention", mapOf("value" to value))
                    },
                )
            },
            onBackupNow = {
                launchRequest(
                    method = "backupNow",
                    busyLabel = strings.autoBusy,
                ) { map ->
                    showSnack(map["message"] as? String ?: "")
                }
            },
            onRestoreLatest = {
                val time = state.state.autoLatestTime
                if (time.isEmpty()) {
                    showSnack(strings.autoRestoreNoBackup)
                } else {
                    notice.showDialog(
                        ComposeNoticeDialog(
                            title = strings.autoRestoreConfirmTitle,
                            body = strings.autoRestoreConfirmBodyTemplate.replace("{time}", time),
                            confirmLabel = strings.restore,
                            cancelLabel = strings.cancel,
                            onConfirm = {
                                launchRequest(
                                    method = "restoreLatest",
                                    busyLabel = strings.autoRestoreBusy,
                                ) { map -> applyDialog(map) }
                            },
                        ),
                    )
                }
            },
        )
        val historyActions = ConfigTransferHistoryActions(
            onBack = onBack,
            onRestore = { item ->
                notice.showDialog(
                    ComposeNoticeDialog(
                        title = strings.historyRestoreTitle,
                        body = strings.historyRestoreBodyTemplate.replace("{time}", item.title),
                        confirmLabel = strings.restore,
                        cancelLabel = strings.cancel,
                        onConfirm = {
                            if (restoringName == null) {
                                restoringName = item.name
                                scope.launch {
                                    val result = requester.request(
                                        "restoreHistory",
                                        mapOf("name" to item.name),
                                    )
                                    restoringName = null
                                    result
                                        .onSuccess { applyDialog(it) }
                                        .onFailure { showSnack(strings.genericRetry) }
                                }
                            }
                        },
                    ),
                )
            },
        )
        val webdavActions = ConfigTransferWebdavActions(
            onBack = onBack,
            onServerChange = { value ->
                davServer = value
                sendSilently("davUpdate", mapOf("field" to "server", "value" to value))
            },
            onUsernameChange = { value ->
                davUsername = value
                sendSilently("davUpdate", mapOf("field" to "username", "value" to value))
            },
            onPasswordChange = { value ->
                davPassword = value
                sendSilently("davUpdate", mapOf("field" to "password", "value" to value))
            },
            onPathChange = { value ->
                davPath = value
                sendSilently("davUpdate", mapOf("field" to "path", "value" to value))
            },
            onTest = { sendSilently("davTest") },
            onUpload = {
                if (!davBusy) {
                    davBusy = true
                    scope.launch {
                        val result = requester.request("davUpload")
                        davBusy = false
                        result
                            .onSuccess { showSnack(it["message"] as? String ?: "") }
                            .onFailure { showSnack(strings.genericRetry) }
                    }
                }
            },
            onDownload = {
                if (!davBusy) {
                    davBusy = true
                    scope.launch {
                        val result = requester.request("davDownload")
                        davBusy = false
                        result
                            .onSuccess { map ->
                                if (map["dialog"] != null) {
                                    applyDialog(map)
                                } else {
                                    showSnack(map["message"] as? String ?: "")
                                }
                            }
                            .onFailure { showSnack(strings.genericRetry) }
                    }
                }
            },
            onReset = {
                davServer = ""
                davUsername = ""
                davPassword = ""
                davPath = ""
                sendSilently("davReset")
            },
        )

        BackHandler(enabled = true) {
            when {
                numberDialog != null -> numberDialog = null
                importDialog != null -> importDialog = null
                notice.dialog != null -> notice.dialog = null
                else -> goBack()
            }
        }

        Box(Modifier.fillMaxSize().background(colors.page)) {
            val currentRoute = stack.lastOrNull() ?: ConfigTransferRoute.MAIN
            holder.SaveableStateProvider(currentRoute.name) {
                when (currentRoute) {
                    ConfigTransferRoute.MAIN -> ConfigTransferMainScreen(
                        state = state,
                        colors = colors,
                        styles = styles,
                        actions = mainActions,
                    )
                    ConfigTransferRoute.IO -> ConfigTransferIoScreen(
                        state = state,
                        selectedGroups = selectedGroups,
                        busy = busy,
                        colors = colors,
                        styles = styles,
                        actions = ioActions,
                    )
                    ConfigTransferRoute.AUTO -> ConfigTransferAutoScreen(
                        state = state,
                        busy = busy,
                        colors = colors,
                        styles = styles,
                        actions = autoActions,
                    )
                    ConfigTransferRoute.HISTORY -> ConfigTransferHistoryScreen(
                        state = state,
                        restoringName = restoringName,
                        colors = colors,
                        styles = styles,
                        actions = historyActions,
                    )
                    ConfigTransferRoute.WEBDAV -> ConfigTransferWebdavScreen(
                        state = state,
                        busy = davBusy,
                        server = davServer,
                        username = davUsername,
                        password = davPassword,
                        path = davPath,
                        colors = colors,
                        styles = styles,
                        actions = webdavActions,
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
            )
            val dialog = notice.dialog
            if (dialog != null) {
                ComposeAlertDialog(
                    dialog = dialog,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onDismiss = { notice.dialog = null },
                )
            }
            val resultDialog = importDialog
            if (resultDialog != null) {
                ConfigTransferImportResultDialog(
                    dialog = resultDialog,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onDismiss = { importDialog = null },
                )
            }
            val inputDialog = numberDialog
            if (inputDialog != null) {
                ConfigTransferNumberInputDialog(
                    dialog = inputDialog,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onDismiss = { numberDialog = null },
                )
            }
        }
    }
}
