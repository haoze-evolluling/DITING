package com.haoze.diting.outboundproxy

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.InstalledAppInfo
import com.haoze.diting.composeshared.InstalledAppsLoader
import com.haoze.diting.composeshared.ComposeBanner
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeNoticeDialog
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.composeshared.showAppSnack
import com.haoze.diting.proxy.ProxyConfig
import com.haoze.diting.proxy.ProxyConfigStore
import com.haoze.diting.proxy.ProxyScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class OutboundScreen { MAIN, APPS, TARGETS }

@Composable
internal fun OutboundProxyApp(
    state: OutboundProxyUiState,
    store: ProxyConfigStore,
    selfPackage: String,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val styles = rememberComposeTextStyles(state.fontFamily, state.fontPath)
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

    var screen by remember { mutableStateOf(OutboundScreen.MAIN) }
    var config by remember { mutableStateOf<ProxyConfig?>(null) }
    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>?>(null) }
    var installedPackages by remember { mutableStateOf<Set<String>?>(null) }
    var saving by remember { mutableStateOf(false) }

    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var adopted by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) { runCatching { store.read() }.getOrNull() }
        if (loaded != null) {
            config = loaded
            if (!adopted) {
                adopted = true
                host = loaded.host
                port = loaded.port.toString()
                username = loaded.username
                password = loaded.password
            }
        }
        val apps = withContext(Dispatchers.IO) {
            runCatching { InstalledAppsLoader.list(context) }.getOrNull()
        }
        installedApps = apps
        installedPackages = apps?.map { it.packageName }?.toSet()
            ?: withContext(Dispatchers.IO) { InstalledAppsLoader.packageNames(context) }
    }

    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    val fresh = withContext(Dispatchers.IO) { runCatching { store.read() }.getOrNull() }
                    if (fresh != null && config != null) {
                        config = config?.copy(
                            status = fresh.status,
                            statusMessage = fresh.statusMessage,
                        )
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val current = config
    LaunchedEffect(current?.enabled, current?.status) {
        val snapshot = config ?: return@LaunchedEffect
        if (!snapshot.enabled || snapshot.status != "connecting") return@LaunchedEffect
        while (true) {
            delay(1000)
            val fresh = withContext(Dispatchers.IO) { runCatching { store.read() }.getOrNull() } ?: continue
            if (fresh.status != config?.status || fresh.statusMessage != config?.statusMessage) {
                config = config?.copy(
                    status = fresh.status,
                    statusMessage = fresh.statusMessage,
                )
            }
        }
    }

    BackHandler(enabled = true) {
        when {
            notice.dialog != null -> notice.dialog = null
            screen != OutboundScreen.MAIN -> screen = OutboundScreen.MAIN
            else -> onFinish()
        }
    }

    fun showError(error: Throwable) {
        notice.showAppSnack(
            message = error.message ?: error.toString(),
            levelTitles = levelTitles,
            gotItLabel = strings.gotIt,
            level = ComposeBannerLevel.ERROR,
        )
    }

    fun persistConfig(draft: ProxyConfig, status: String?, onDone: () -> Unit = {}) {
        if (status == null) {
            // 选项与选择变化立即回显，与 Flutter 侧先 setState 再写入一致。
            config = draft
        }
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    store.write(draft)
                    if (status != null) store.setStatus(status, "")
                }
                if (status != null) {
                    config = draft.copy(status = status, statusMessage = "")
                }
                onDone()
            } catch (error: Throwable) {
                showError(error)
            }
        }
    }

    fun save() {
        val base = config ?: return
        val draft = base.copy(
            host = host.trim(),
            port = port.toIntOrNull() ?: 0,
            username = username,
            password = password,
        )
        if (draft.enabled) {
            val message = state.validationMessage(draft.validationError(selfPackage, installedPackages))
            if (message != null) {
                notice.showAppSnack(message, levelTitles, strings.gotIt)
                return
            }
        }
        saving = true
        scope.launch {
            try {
                val status = if (draft.enabled) "connecting" else "disabled"
                withContext(Dispatchers.IO) {
                    store.write(draft)
                    store.setStatus(status, "")
                }
                config = draft.copy(status = status, statusMessage = "")
                notice.showAppSnack(strings.saved, levelTitles, strings.gotIt)
            } catch (error: Throwable) {
                showError(error)
            } finally {
                saving = false
            }
        }
    }

    fun reset() {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { store.reset() }
                config = ProxyConfig()
                host = ""
                port = ""
                username = ""
                password = ""
                notice.showAppSnack(strings.resetDone, levelTitles, strings.gotIt)
            } catch (error: Throwable) {
                showError(error)
            }
        }
    }

    ComposePopupHost {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            when (screen) {
                OutboundScreen.MAIN -> {
                    val active = config
                    if (active == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                            com.haoze.diting.composeshared.ComposeCircleLoading(
                                color = colors.primary,
                            )
                        }
                    }
                    if (active != null) {
                        val draft = active.copy(
                            host = host.trim(),
                            port = port.toIntOrNull() ?: 0,
                            username = username,
                            password = password,
                        )
                        val validation = if (draft.enabled) {
                            state.validationMessage(draft.validationError(selfPackage, installedPackages))
                        } else {
                            null
                        }
                        val appLabel = installedApps
                            ?.firstOrNull { it.packageName == active.proxyAppPackage }
                            ?.label ?: active.proxyAppPackage
                        OutboundProxyMainScreen(
                            state = state,
                            config = active,
                            appLabel = appLabel,
                            host = host,
                            port = port,
                            username = username,
                            password = password,
                            saving = saving,
                            validation = validation,
                            colors = colors,
                            styles = styles,
                            actions = OutboundProxyMainActions(
                                onBack = onFinish,
                                onHostChange = { host = it },
                                onPortChange = { port = it },
                                onUsernameChange = { username = it },
                                onPasswordChange = { password = it },
                                onToggle = { value ->
                                    if (!saving) {
                                        val status = if (value) "connecting" else "disabled"
                                        persistConfig(active.copy(enabled = value), status)
                                    }
                                },
                                onPickApp = { screen = OutboundScreen.APPS },
                                onScopeChange = { next ->
                                    if (!saving) persistConfig(active.copy(scope = next), null)
                                },
                                onProtocolChange = { next ->
                                    if (!saving) persistConfig(active.copy(protocol = next), null)
                                },
                                onOpenTargets = { screen = OutboundScreen.TARGETS },
                                onSave = { if (!saving) save() },
                                onReset = {
                                    if (!saving) {
                                        notice.dialog = ComposeNoticeDialog(
                                            title = strings.resetTitle,
                                            body = strings.resetBody,
                                            confirmLabel = strings.reset,
                                            cancelLabel = strings.cancel,
                                            destructive = true,
                                            onConfirm = { reset() },
                                        )
                                    }
                                },
                                onHostHelper = {
                                    notice.showAppSnack(strings.hostHelper, levelTitles, strings.gotIt)
                                },
                            ),
                        )
                    }
                }
                OutboundScreen.APPS -> {
                    OutboundProxyAppsScreen(
                        state = state,
                        selectedPackage = current?.proxyAppPackage.orEmpty(),
                        apps = installedApps,
                        colors = colors,
                        styles = styles,
                        onBack = { screen = OutboundScreen.MAIN },
                        onPick = { packageName ->
                            val base = config ?: return@OutboundProxyAppsScreen
                            persistConfig(base.copy(proxyAppPackage = packageName), null) {
                                screen = OutboundScreen.MAIN
                            }
                        },
                    )
                }
                OutboundScreen.TARGETS -> {
                    val base = config
                    val excluded = remember(state.excludedPackages, base?.proxyAppPackage, selfPackage) {
                        buildSet {
                            add(selfPackage)
                            if (!base?.proxyAppPackage.isNullOrEmpty()) add(base!!.proxyAppPackage)
                            addAll(state.excludedPackages)
                        }
                    }
                    val apps = remember(installedApps, excluded) {
                        installedApps?.filter { it.packageName !in excluded }
                    }
                    OutboundProxyTargetsScreen(
                        state = state,
                        apps = apps,
                        selected = base?.targetPackages ?: emptySet(),
                        colors = colors,
                        styles = styles,
                        onBack = { screen = OutboundScreen.MAIN },
                        onSelectionChange = { next ->
                            val latest = config ?: return@OutboundProxyTargetsScreen
                            persistConfig(latest.copy(targetPackages = next), null)
                        },
                    )
                }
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

            val dialog = notice.dialog
            if (dialog != null) {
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
