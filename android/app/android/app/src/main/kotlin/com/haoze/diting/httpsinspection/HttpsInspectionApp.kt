package com.haoze.diting.httpsinspection

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.haoze.diting.composeshared.AppFilter
import com.haoze.diting.composeshared.AppSort
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeBanner
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeCopyTextDialog
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeNoticeDialog
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.ComposeTextInputDialog
import com.haoze.diting.composeshared.InstalledAppInfo
import com.haoze.diting.composeshared.InstalledAppsLoader
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.composeshared.showAppSnack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal interface HttpsCaGateway {
    suspend fun inspect(regenerate: Boolean): Map<String, Any?>?
    suspend fun saveToDownloads(): Map<String, Any?>?
}

internal interface HttpsHostScopeGateway {
    fun isTunnelRunning(): Boolean
    suspend fun apply(content: String): String
}

private enum class HttpsScreen { MAIN, CA, CA_GUIDE, ADVANCED, BYPASS, HOST_SCOPE, APPS }

private data class CopyDialogState(
    val title: String,
    val text: String,
    val copiedMessage: String,
    val scrollable: Boolean,
)

@Composable
internal fun HttpsInspectionApp(
    state: HttpsInspectionUiState,
    store: HttpsInspectionStore,
    caGateway: HttpsCaGateway,
    hostScopeGateway: HttpsHostScopeGateway,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val styles = rememberComposeTextStyles(state.fontFamily, state.fontPath, state.locale)
    val colors = state.colors
    val strings = state.strings
    val scope = rememberCoroutineScope()
    val notice = remember { ComposeNoticeState() }
    val levelTitles = remember(strings) {
        mapOf(
            ComposeBannerLevel.INFO to strings.noticeInfo,
            ComposeBannerLevel.SUCCESS to strings.noticeSuccess,
            ComposeBannerLevel.WARNING to strings.noticeWarning,
            ComposeBannerLevel.ERROR to strings.noticeError,
        )
    }
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val caMutex = remember { Mutex() }

    var settings by remember { mutableStateOf(store.read()) }
    var ca by remember { mutableStateOf<CaInfo?>(null) }
    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>?>(null) }
    var copyDialog by remember { mutableStateOf<CopyDialogState?>(null) }
    var bypassDialog by remember { mutableStateOf(false) }
    var hostDialog by remember { mutableStateOf(false) }
    var hostFeedback by remember { mutableStateOf<HttpsHostFeedback?>(null) }
    var applyingHostScope by remember { mutableStateOf(false) }

    val stack = remember {
        mutableStateListOf<HttpsScreen>().apply {
            add(HttpsScreen.MAIN)
            when (state.initialScreen) {
                "apps" -> add(HttpsScreen.APPS)
                "ca" -> add(HttpsScreen.CA)
                "caGuide" -> {
                    add(HttpsScreen.CA)
                    add(HttpsScreen.CA_GUIDE)
                }
                "advanced" -> add(HttpsScreen.ADVANCED)
                "bypass" -> add(HttpsScreen.BYPASS)
                "hostScope" -> add(HttpsScreen.HOST_SCOPE)
            }
        }
    }

    fun push(screen: HttpsScreen) {
        stack.add(screen)
    }

    fun back() {
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
        } else {
            onFinish()
        }
    }

    suspend fun inspectCa(regenerate: Boolean) {
        caMutex.withLock {
            val raw = runCatching { caGateway.inspect(regenerate) }.getOrNull()
            val next = CaInfo.fromMap(raw, strings.caOperationError)
                ?: CaInfo(available = false, installed = false, error = strings.caOperationError)
            ca = next
            val current = store.read()
            if (current.inspectionReady != next.ready) {
                store.setHttpsInspectionReady(next.ready)
            }
            if (!next.ready && current.httpInspectionEnabled) {
                store.setHttpInspectionApps(current.packages, false)
            }
            settings = store.read()
        }
    }

    LaunchedEffect(Unit) {
        installedApps = withContext(Dispatchers.IO) {
            runCatching { InstalledAppsLoader.list(context) }.getOrNull()
        }
    }
    LaunchedEffect(Unit) {
        inspectCa(false)
    }

    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch { inspectCa(false) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun showError(message: String, level: Int = ComposeBannerLevel.INFO) {
        notice.showAppSnack(
            message = message,
            levelTitles = levelTitles,
            gotItLabel = strings.gotIt,
            level = level,
        )
    }

    fun explainCaMissing() {
        val current = ca
        if (current == null) {
            notice.showDialog(
                ComposeNoticeDialog(
                    title = strings.caRequiredTitle,
                    body = strings.caReadingBody,
                    confirmLabel = strings.later,
                ),
            )
            return
        }
        notice.showDialog(
            ComposeNoticeDialog(
                title = strings.caRequiredTitle,
                body = strings.caRequiredBody(caProblem(strings, current)),
                confirmLabel = strings.goInstall,
                cancelLabel = strings.later,
                onConfirm = { push(HttpsScreen.CA) },
            ),
        )
    }

    fun showNeedDomainRulesDialog() {
        notice.showDialog(
            ComposeNoticeDialog(
                title = strings.needDomainRulesTitle,
                body = strings.needDomainRulesBody,
                confirmLabel = strings.enableAll,
                cancelLabel = strings.cancel,
                onConfirm = {
                    store.setDomainRulesEnabled(true)
                    store.setHttpInspectionApps(store.read().packages, true)
                    settings = store.read()
                },
            ),
        )
    }

    fun feedbackOfRaw(result: Result<String>): HttpsHostFeedback {
        if (result.isFailure) {
            return HttpsHostFeedback(
                text = strings.hostScopeApplyFailed(strings.hostScopeTransportError),
                tone = HttpsNoteTone.ERROR,
                glyph = ComposeGlyphs.ALERT_CIRCLE,
            )
        }
        val parsed = parseHostScopeAnswer(result.getOrNull().orEmpty())
        if (parsed == null) {
            return HttpsHostFeedback(
                text = strings.hostScopeApplyFailed(strings.hostScopeMalformedError),
                tone = HttpsNoteTone.ERROR,
                glyph = ComposeGlyphs.ALERT_CIRCLE,
            )
        }
        val error = parsed.error
        if (error != null) {
            return HttpsHostFeedback(
                text = strings.hostScopeApplyFailed(error),
                tone = HttpsNoteTone.ERROR,
                glyph = ComposeGlyphs.ALERT_CIRCLE,
            )
        }
        if (parsed.errors.isNotEmpty()) {
            return HttpsHostFeedback(
                text = strings.hostScopeRejected(parsed.errors.size, parsed.errors.joinToString("；")),
                tone = HttpsNoteTone.WARNING,
                glyph = ComposeGlyphs.ALERT_TRIANGLE,
            )
        }
        return HttpsHostFeedback(
            text = strings.hostScopeAccepted(parsed.accepted),
            tone = HttpsNoteTone.SUCCESS,
            glyph = ComposeGlyphs.CIRCLE_CHECK,
        )
    }

    fun commitHostScope(next: List<String>) {
        store.setHostScopeRules(next)
        settings = store.read()
        val savedRules = settings.hostScopeRules
        if (!hostScopeGateway.isTunnelRunning()) {
            hostFeedback = HttpsHostFeedback(
                text = strings.hostScopeSavedOnly,
                tone = HttpsNoteTone.NEUTRAL,
                glyph = ComposeGlyphs.PLUG_OFF,
            )
            return
        }
        applyingHostScope = true
        scope.launch {
            val result = runCatching { hostScopeGateway.apply(savedRules.joinToString("\n")) }
            applyingHostScope = false
            hostFeedback = feedbackOfRaw(result)
        }
    }

    fun toggleInspectionEnabled(value: Boolean) {
        val current = ca
        if (current?.ready != true) {
            explainCaMissing()
            return
        }
        if (value && !settings.domainRulesEnabled) {
            showNeedDomainRulesDialog()
            return
        }
        store.setHttpInspectionApps(settings.packages, value)
        settings = store.read()
    }

    fun downloadCa() {
        val current = ca
        if (current == null || !current.available || current.pem == null) {
            showError(strings.caNoCertificate)
            return
        }
        scope.launch {
            val result = runCatching { caGateway.saveToDownloads() }.getOrNull()
            val saved = result?.get("saved") == true
            val name = result?.get("name") as? String
            val hasError = result == null || result["error"] is String
            val message = if (saved) {
                strings.caSavedHint(name ?: strings.caDownloadsDir)
            } else {
                strings.caSaveFailed(
                    if (hasError) strings.caOperationError else strings.unknownReason,
                )
            }
            showError(message)
        }
    }

    fun regenerateCa() {
        scope.launch {
            inspectCa(true)
            val next = ca
            showError(
                if (next?.error != null) {
                    strings.caGenerateFailed(next.error)
                } else {
                    strings.caGenerated
                },
            )
        }
    }

    BackHandler(enabled = true) {
        when {
            copyDialog != null -> copyDialog = null
            bypassDialog -> bypassDialog = false
            hostDialog -> hostDialog = false
            notice.dialog != null -> notice.dialog = null
            stack.size > 1 -> stack.removeAt(stack.lastIndex)
            else -> onFinish()
        }
    }

    ComposePopupHost {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            when (stack.last()) {
                HttpsScreen.MAIN -> HttpsInspectionMainScreen(
                    state = state,
                    settings = settings,
                    ca = ca,
                    colors = colors,
                    styles = styles,
                    actions = HttpsMainActions(
                        onBack = { back() },
                        onToggleEnabled = { toggleInspectionEnabled(it) },
                        onOpenCa = { push(HttpsScreen.CA) },
                        onOpenApps = {
                            if (ca?.ready == true) push(HttpsScreen.APPS) else explainCaMissing()
                        },
                        onOpenHostScope = { push(HttpsScreen.HOST_SCOPE) },
                        onOpenBypass = { push(HttpsScreen.BYPASS) },
                        onOpenAdvanced = { push(HttpsScreen.ADVANCED) },
                    ),
                )
                HttpsScreen.ADVANCED -> HttpsInspectionAdvancedScreen(
                    state = state,
                    settings = settings,
                    ca = ca,
                    colors = colors,
                    styles = styles,
                    actions = HttpsAdvancedActions(
                        onBack = { back() },
                        onToggleHttp3 = { value ->
                            if (ca?.ready == true && settings.httpInspectionEnabled) {
                                store.setHttpInspectionToggles(
                                    http3 = value,
                                    encryptedDns = settings.encryptedDnsBlockingEnabled,
                                    addressRules = settings.addressRulesEnabled,
                                )
                                settings = store.read()
                            }
                        },
                        onToggleDot = { value ->
                            if (ca?.ready == true && settings.httpInspectionEnabled) {
                                store.setHttpInspectionToggles(
                                    http3 = settings.http3Enabled,
                                    encryptedDns = value,
                                    addressRules = settings.addressRulesEnabled,
                                )
                                settings = store.read()
                            }
                        },
                    ),
                )
                HttpsScreen.BYPASS -> HttpsInspectionBypassScreen(
                    state = state,
                    rules = settings.bypassRules,
                    colors = colors,
                    styles = styles,
                    actions = HttpsBypassActions(
                        onBack = { back() },
                        onAdd = { bypassDialog = true },
                        onDelete = { rule ->
                            store.setBypassRules(settings.bypassRules - rule)
                            settings = store.read()
                        },
                    ),
                )
                HttpsScreen.HOST_SCOPE -> HttpsInspectionHostScopeScreen(
                    state = state,
                    rules = settings.hostScopeRules,
                    feedback = hostFeedback,
                    applying = applyingHostScope,
                    colors = colors,
                    styles = styles,
                    actions = HttpsHostScopeActions(
                        onBack = { back() },
                        onAdd = { hostDialog = true },
                        onDelete = { rule ->
                            commitHostScope(settings.hostScopeRules.filterNot { it == rule })
                        },
                        onReorder = { from, to ->
                            val next = settings.hostScopeRules.toMutableList()
                            if (from in next.indices && to in next.indices) {
                                val moved = next.removeAt(from)
                                next.add(to, moved)
                                commitHostScope(next)
                            }
                        },
                    ),
                )
                HttpsScreen.CA -> HttpsInspectionCaScreen(
                    state = state,
                    ca = ca,
                    colors = colors,
                    styles = styles,
                    actions = HttpsCaActions(
                        onBack = { back() },
                        onOpenGuide = { push(HttpsScreen.CA_GUIDE) },
                        onShowFingerprint = { fingerprint ->
                            copyDialog = CopyDialogState(
                                title = strings.caFingerprintTitle,
                                text = fingerprint,
                                copiedMessage = strings.caFingerprintCopied,
                                scrollable = false,
                            )
                        },
                        onShowPem = { pem ->
                            copyDialog = CopyDialogState(
                                title = strings.caPemTitle,
                                text = pem,
                                copiedMessage = strings.caPemCopied,
                                scrollable = true,
                            )
                        },
                        onDownload = { downloadCa() },
                        onRegenerate = {
                            notice.showDialog(
                                ComposeNoticeDialog(
                                    title = strings.caRegenerateTitle,
                                    body = strings.caRegenerateBody,
                                    confirmLabel = strings.caRegenerateAction,
                                    cancelLabel = strings.cancel,
                                    destructive = true,
                                    onConfirm = { regenerateCa() },
                                ),
                            )
                        },
                    ),
                )
                HttpsScreen.CA_GUIDE -> HttpsInspectionCaGuideScreen(
                    state = state,
                    colors = colors,
                    styles = styles,
                    onBack = { back() },
                )
                HttpsScreen.APPS -> HttpsInspectionAppsScreen(
                    state = state,
                    selected = settings.packages,
                    apps = installedApps,
                    filter = AppFilter.fromStorageValue(settings.filterRaw),
                    sort = AppSort.fromStorageValue(settings.sortRaw),
                    colors = colors,
                    styles = styles,
                    actions = HttpsAppsActions(
                        onBack = { back() },
                        onFilterChange = { value ->
                            store.setFilterRaw(value.storageValue)
                            settings = store.read()
                        },
                        onSortChange = { value ->
                            store.setSortRaw(value.storageValue)
                            settings = store.read()
                        },
                        onSelectionChange = { next ->
                            store.writeHttpInspectionPackages(next)
                            settings = store.read()
                        },
                    ),
                )
            }

            ComposeBanner(
                message = notice.banner,
                visible = notice.showBanner,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                topInset = state.topInset,
                onHidden = { notice.showBanner = false },
            )

            if (bypassDialog) {
                ComposeTextInputDialog(
                    title = strings.bypassAddTitle,
                    label = strings.bypassSuffix,
                    hint = "example.com",
                    helper = strings.bypassSuffixBody,
                    confirmLabel = strings.add,
                    cancelLabel = strings.cancel,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    onConfirm = { value ->
                        store.setBypassRules(settings.bypassRules + value)
                        settings = store.read()
                        bypassDialog = false
                    },
                    onDismiss = { bypassDialog = false },
                )
            }

            if (hostDialog) {
                ComposeTextInputDialog(
                    title = strings.hostScopeAddTitle,
                    label = strings.hostScopeField,
                    hint = "*.example.com",
                    helper = strings.hostScopeHelper,
                    helperMaxLines = 3,
                    confirmLabel = strings.hostScopeAdd,
                    cancelLabel = strings.cancel,
                    note = strings.hostScopeOrderHint,
                    maxLength = 1024,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    validate = { text ->
                        if (settings.hostScopeRules.contains(text)) strings.hostScopeDuplicate else null
                    },
                    onConfirm = { rule ->
                        hostDialog = false
                        commitHostScope(settings.hostScopeRules + rule)
                    },
                    onDismiss = { hostDialog = false },
                )
            }

            copyDialog?.let { dialog ->
                ComposeCopyTextDialog(
                    title = dialog.title,
                    text = dialog.text,
                    copyLabel = strings.copy,
                    closeLabel = strings.close,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    scrollable = dialog.scrollable,
                    onCopy = {
                        clipboard?.setPrimaryClip(ClipData.newPlainText(dialog.title, dialog.text))
                        copyDialog = null
                        showError(dialog.copiedMessage)
                    },
                    onDismiss = { copyDialog = null },
                )
            }

            notice.dialog?.let { dialog ->
                ComposeAlertDialog(
                    dialog = dialog,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    onDismiss = { notice.dialog = null },
                )
            }
        }
    }
}

internal data class ParsedHostScopeAnswer(
    val accepted: Int,
    val errors: List<String>,
    val error: String?,
)

internal fun parseHostScopeAnswer(text: String): ParsedHostScopeAnswer? {
    if (text.trim().isEmpty()) return null
    val obj = runCatching { JSONObject(text) }.getOrNull() ?: return null
    val rawErrors = obj.optJSONArray("errors")
    val errors = buildList {
        if (rawErrors != null) {
            for (index in 0 until rawErrors.length()) {
                val item = rawErrors.opt(index)
                if (item is String && item.trim().isNotEmpty()) add(item.trim())
            }
        }
    }
    val rawError = obj.opt("error")
    val error = (rawError as? String)?.trim()?.takeIf { it.isNotEmpty() }
    val accepted = (obj.opt("accepted") as? Number)?.toInt() ?: 0
    return ParsedHostScopeAnswer(accepted = accepted, errors = errors, error = error)
}
