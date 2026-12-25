package com.haoze.diting.apprules

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.InstalledAppInfo
import com.haoze.diting.composeshared.InstalledAppsLoader
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.composeshared.showAppSnack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class AppRulesScreen { MAIN, BLOCKED, EXCLUDED }

@Composable
internal fun AppRulesApp(
    state: AppRulesUiState,
    store: AppRulesStore,
    gateway: AppRulesRuleGateway,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val colors = state.colors
    val strings = state.strings
    val styles = rememberComposeTextStyles(state.fontFamily, state.fontPath, state.locale)
    val notice = remember { ComposeNoticeState() }
    val levelTitles = remember(strings) {
        mapOf(
            ComposeBannerLevel.INFO to strings.noticeInfo,
            ComposeBannerLevel.SUCCESS to strings.noticeSuccess,
            ComposeBannerLevel.WARNING to strings.noticeWarning,
            ComposeBannerLevel.ERROR to strings.noticeError,
        )
    }
    fun showSnack(message: String, level: Int = ComposeBannerLevel.INFO) {
        notice.showAppSnack(
            message = message,
            levelTitles = levelTitles,
            gotItLabel = strings.gotIt,
            level = level,
        )
    }

    val stack = remember {
        mutableStateListOf<AppRulesScreen>().apply {
            add(
                when (state.initialScreen) {
                    "blockedApps" -> AppRulesScreen.BLOCKED
                    "excludedApps" -> AppRulesScreen.EXCLUDED
                    else -> AppRulesScreen.MAIN
                },
            )
        }
    }

    var draft by remember { mutableStateOf(AppRulesDraft.load(store.readRules())) }
    var selectedPackage by remember { mutableStateOf<String?>(null) }
    var mainQuery by remember { mutableStateOf("") }
    var mainFilter by remember {
        mutableStateOf(AppFilter.fromStorageValue(store.appAllowlistFilterRaw()))
    }
    var mainSort by remember {
        mutableStateOf(AppSort.fromStorageValue(store.appAllowlistSortRaw()))
    }

    var apps by remember { mutableStateOf<List<InstalledAppInfo>?>(null) }
    var appsError by remember { mutableStateOf<String?>(null) }
    var reloadToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadToken) {
        val result = withContext(Dispatchers.IO) {
            runCatching { InstalledAppsLoader.list(context) }
        }
        result.onSuccess { list ->
            if (list.isEmpty()) {
                appsError = "未能读取已安装应用列表，请在系统权限中允许“读取应用列表”"
            } else {
                apps = list
                appsError = null
            }
        }.onFailure { error ->
            appsError = error.message?.takeIf { it.isNotBlank() }
                ?: "未能读取已安装应用列表，请在系统权限中允许“读取应用列表”"
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            reloadToken += 1
        } else {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}"),
                    ),
                )
            }
        }
    }

    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && appsError != null) {
                reloadToken += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun saveDraft() {
        store.writeRules(AppRulesSettings(draft.master, draft.rules))
        draft = draft.commit()
        showSnack(strings.appRulesSaved)
    }

    fun leaveTop() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else onFinish()
    }

    ComposePopupHost {
        Box(Modifier.fillMaxSize().background(colors.page)) {
            when (stack.last()) {
                AppRulesScreen.MAIN -> AppRulesMainHost(
                    state = state,
                    styles = styles,
                    draft = draft,
                    onDraftChange = { draft = it },
                    selectedPackage = selectedPackage,
                    onSelectPackage = { selectedPackage = it },
                    query = mainQuery,
                    onQueryChange = { mainQuery = it },
                    filter = mainFilter,
                    onFilterChange = { value ->
                        mainFilter = value
                        store.setAppAllowlistFilterRaw(value.storageValue)
                    },
                    sort = mainSort,
                    onSortChange = { value ->
                        mainSort = value
                        store.setAppAllowlistSortRaw(value.storageValue)
                    },
                    apps = apps,
                    appsError = appsError,
                    onSave = { saveDraft() },
                    gateway = gateway,
                    onOpenBlocked = { stack.add(AppRulesScreen.BLOCKED) },
                    onOpenExcluded = { stack.add(AppRulesScreen.EXCLUDED) },
                    onRequestPermission = {
                        permissionLauncher.launch("com.android.permission.GET_INSTALLED_APPS")
                    },
                    showSnack = ::showSnack,
                    onFinish = onFinish,
                )
                AppRulesScreen.BLOCKED -> AppRulesSelectionScreen(
                    state = state,
                    styles = styles,
                    kind = AppRulesSelectionKind.BLOCKED,
                    store = store,
                    apps = apps,
                    appsError = appsError,
                    onRequestPermission = {
                        permissionLauncher.launch("com.android.permission.GET_INSTALLED_APPS")
                    },
                    showSnack = ::showSnack,
                    onBack = ::leaveTop,
                )
                AppRulesScreen.EXCLUDED -> AppRulesSelectionScreen(
                    state = state,
                    styles = styles,
                    kind = AppRulesSelectionKind.EXCLUDED,
                    store = store,
                    apps = apps,
                    appsError = appsError,
                    onRequestPermission = {
                        permissionLauncher.launch("com.android.permission.GET_INSTALLED_APPS")
                    },
                    showSnack = ::showSnack,
                    onBack = ::leaveTop,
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

            notice.dialog?.let { dialog ->
                ComposeAlertDialog(
                    dialog = dialog,
                    colors = colors,
                    textScale = state.textScale,
                    styles = styles,
                    onDismiss = { notice.dialog = null },
                )
            }

            BackHandler(enabled = notice.dialog != null) {
                notice.dialog = null
            }
        }
    }
}

@Suppress("unused")
private fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ),
        )
    }
}
