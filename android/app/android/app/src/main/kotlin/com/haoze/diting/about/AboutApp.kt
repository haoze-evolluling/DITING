package com.haoze.diting.about

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeBanner
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeDialogAction
import com.haoze.diting.composeshared.ComposeDialogActionKind
import com.haoze.diting.composeshared.ComposeDialogShell
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.fillTemplate
import com.haoze.diting.composeshared.showAppSnack
import kotlinx.coroutines.launch

internal interface AboutUpdateRequester {
    suspend fun request(method: String): Result<Map<String, Any?>>
}

private enum class AboutRoute {
    MAIN,
    UPDATE_SETTINGS,
    CREDITS,
    DISCLAIMER,
    SPONSOR,
    SPONSOR_LIST,
}

internal data class AboutActions(
    val onBack: () -> Unit,
    val onOpenUpdateSettings: () -> Unit,
    val onOpenCredits: () -> Unit,
    val onOpenDisclaimer: () -> Unit,
    val onOpenSponsor: () -> Unit,
    val onOpenSponsorList: () -> Unit,
    val onOpenLink: (String, String) -> Unit,
    val onToggleAutoUpdate: (Boolean) -> Unit,
    val onCheckUpdate: () -> Unit,
    val onDownloadUpdate: () -> Unit,
    val onInstallUpdate: () -> Unit,
    val onRefreshRecognition: () -> Unit,
    val onToggleRecognitionSort: () -> Unit,
    val onShowQr: (String, String) -> Unit,
)

@Composable
internal fun AboutApp(
    state: AboutUiState,
    styles: ComposeTextStyles,
    requester: AboutUpdateRequester,
    updateState: MutableState<AboutUpdateState>,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = state.strings
    val colors = state.colors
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
    val stack = remember(state.initialScreen) {
        mutableStateListOf<AboutRoute>().apply {
            add(AboutRoute.MAIN)
            when (state.initialScreen) {
                "update" -> add(AboutRoute.UPDATE_SETTINGS)
                "credits" -> add(AboutRoute.CREDITS)
                "disclaimer" -> add(AboutRoute.DISCLAIMER)
                "sponsor" -> add(AboutRoute.SPONSOR)
                "sponsorList" -> add(AboutRoute.SPONSOR_LIST)
            }
        }
    }
    val saveableStateHolder = rememberSaveableStateHolder()
    var autoUpdate by remember { mutableStateOf(AboutPrefs.readAutoUpdate(context)) }
    val repository = remember(context, state.userAgent) {
        AboutRecognitionRepository(context, state.userAgent)
    }
    var recognition by remember { mutableStateOf(AboutRecognitionState()) }
    var recognitionLoadedOnce by remember { mutableStateOf(false) }
    var newestFirst by remember { mutableStateOf(false) }
    var qrDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    var requestInFlight by remember { mutableStateOf(false) }

    fun refreshRecognition(manual: Boolean) {
        if (recognition.isRefreshing) return
        recognition = recognition.copy(isRefreshing = true, error = null)
        scope.launch {
            val outcome = repository.refresh(strings)
            recognition = when (outcome) {
                is AboutRefreshOutcome.Updated -> recognition.copy(
                    members = outcome.members,
                    updatedAt = System.currentTimeMillis(),
                    isRefreshing = false,
                    error = null,
                    fromCache = false,
                )
                AboutRefreshOutcome.NotModified -> recognition.copy(
                    isRefreshing = false,
                    updatedAt = System.currentTimeMillis(),
                    error = null,
                    fromCache = false,
                )
                is AboutRefreshOutcome.Failed -> recognition.copy(
                    isRefreshing = false,
                    error = outcome.message,
                )
            }
            if (manual) {
                notice.showAppSnack(
                    message = recognition.error ?: strings.recognitionUpdated,
                    levelTitles = levelTitles,
                    gotItLabel = strings.gotIt,
                    durationMillis = 2000L,
                )
            }
        }
    }

    fun ensureRecognitionFresh() {
        if (recognition.isRefreshing) return
        val updatedAt = recognition.updatedAt
        if (recognition.hasMembers &&
            updatedAt != null &&
            System.currentTimeMillis() - updatedAt < 60_000L
        ) {
            return
        }
        refreshRecognition(false)
    }

    LaunchedEffect(stack.lastOrNull()) {
        if (stack.lastOrNull() == AboutRoute.SPONSOR_LIST) {
            if (!recognitionLoadedOnce) {
                recognitionLoadedOnce = true
                recognition = repository.loadInitial()
            }
            ensureRecognitionFresh()
        }
    }

    fun openLink(url: String, fallbackMessage: String) {
        val launched = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
        if (launched) return
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText(null, url))
        }
        notice.showAppSnack(
            message = fallbackMessage,
            levelTitles = levelTitles,
            gotItLabel = strings.gotIt,
            durationMillis = 2000L,
        )
    }

    fun runUpdateRequest(
        method: String,
        failureMessage: String,
        onSuccess: (Map<String, Any?>) -> Unit = {},
    ) {
        if (requestInFlight) return
        requestInFlight = true
        scope.launch {
            val result = requester.request(method)
            requestInFlight = false
            result.onSuccess { map ->
                updateState.value = AboutUpdateState.fromMap(map)
                onSuccess(map)
            }.onFailure {
                notice.showAppSnack(
                    message = failureMessage,
                    levelTitles = levelTitles,
                    gotItLabel = strings.gotIt,
                    durationMillis = 2200L,
                )
            }
        }
    }

    fun goBack() {
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
        } else {
            onFinish()
        }
    }

    val actions = AboutActions(
        onBack = { goBack() },
        onOpenUpdateSettings = { stack.add(AboutRoute.UPDATE_SETTINGS) },
        onOpenCredits = { stack.add(AboutRoute.CREDITS) },
        onOpenDisclaimer = { stack.add(AboutRoute.DISCLAIMER) },
        onOpenSponsor = { stack.add(AboutRoute.SPONSOR) },
        onOpenSponsorList = { stack.add(AboutRoute.SPONSOR_LIST) },
        onOpenLink = { url, fallback -> openLink(url, fallback) },
        onToggleAutoUpdate = { enabled ->
            autoUpdate = enabled
            AboutPrefs.writeAutoUpdate(context, enabled)
        },
        onCheckUpdate = {
            runUpdateRequest(AboutBridge.METHOD_CHECK_UPDATE, strings.genericRetry)
        },
        onDownloadUpdate = {
            runUpdateRequest(AboutBridge.METHOD_DOWNLOAD_UPDATE, strings.genericRetry)
        },
        onInstallUpdate = {
            runUpdateRequest(
                method = AboutBridge.METHOD_INSTALL_UPDATE,
                failureMessage = strings.aboutInstallerFailed,
            ) { map ->
                val ok = map["installOk"] as? Boolean ?: true
                if (!ok) {
                    val reason = (map["installError"] as? String)?.takeIf { it.isNotBlank() }
                        ?: strings.aboutInstallerFailed
                    notice.showAppSnack(
                        message = reason,
                        levelTitles = levelTitles,
                        gotItLabel = strings.gotIt,
                        durationMillis = 2200L,
                    )
                }
            }
        },
        onRefreshRecognition = { refreshRecognition(true) },
        onToggleRecognitionSort = { newestFirst = !newestFirst },
        onShowQr = { asset, label -> qrDialog = asset to label },
    )

    BackHandler(enabled = true) {
        when {
            qrDialog != null -> qrDialog = null
            notice.dialog != null -> notice.dialog = null
            else -> goBack()
        }
    }

    Box(Modifier.fillMaxSize().background(colors.page)) {
        val currentRoute = stack.lastOrNull() ?: AboutRoute.MAIN
        saveableStateHolder.SaveableStateProvider(currentRoute.name) {
            when (currentRoute) {
            AboutRoute.MAIN -> AboutScreen(
                state = state,
                update = updateState.value,
                colors = colors,
                styles = styles,
                actions = actions,
            )
            AboutRoute.UPDATE_SETTINGS -> UpdateSettingsScreen(
                state = state,
                autoUpdate = autoUpdate,
                colors = colors,
                styles = styles,
                actions = actions,
            )
            AboutRoute.CREDITS -> CreditsScreen(
                state = state,
                colors = colors,
                styles = styles,
                actions = actions,
            )
            AboutRoute.DISCLAIMER -> DisclaimerScreen(
                state = state,
                colors = colors,
                styles = styles,
                actions = actions,
            )
            AboutRoute.SPONSOR -> SponsorScreen(
                state = state,
                colors = colors,
                styles = styles,
                actions = actions,
            )
            AboutRoute.SPONSOR_LIST -> SponsorListScreen(
                state = state,
                recognition = recognition,
                newestFirst = newestFirst,
                repository = repository,
                colors = colors,
                styles = styles,
                actions = actions,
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
        val qr = qrDialog
        if (qr != null) {
            val (asset, label) = qr
            ComposeDialogShell(
                title = strings.sponsorQrCodeTemplate.fillTemplate(mapOf("label" to label)),
                hasFields = false,
                colors = colors,
                textScale = state.textScale,
                styles = styles,
                onDismiss = { qrDialog = null },
                actions = listOf(
                    ComposeDialogAction(
                        label = strings.sponsorClose,
                        kind = ComposeDialogActionKind.DEFAULT,
                        onClick = { qrDialog = null },
                    ),
                ),
                width = 320f,
            ) {
                SponsorQrDialogContent(
                    state = state,
                    assetPath = asset,
                    colors = colors,
                    styles = styles,
                )
            }
        }
    }
}
