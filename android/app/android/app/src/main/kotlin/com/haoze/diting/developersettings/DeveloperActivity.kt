package com.haoze.diting.developersettings

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeBanner
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeNoticeDialog
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.composeIntent
import com.haoze.diting.composeshared.fillTemplate
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.composeshared.showAppSnack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 「开发者选项」页的独立 Activity：开发者模式开关直接写偏好，实验动作复用 Flutter 侧实现。 */
class DeveloperActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = DeveloperUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(base.colors.page.toArgb()))
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val lightBars = base.colors.page.luminance() > 0.5f
        controller.isAppearanceLightStatusBars = lightBars
        controller.isAppearanceLightNavigationBars = lightBars
        val levelTitles = mapOf(
            ComposeBannerLevel.INFO to base.strings.noticeInfo,
            ComposeBannerLevel.SUCCESS to base.strings.noticeSuccess,
            ComposeBannerLevel.WARNING to base.strings.noticeWarning,
            ComposeBannerLevel.ERROR to base.strings.noticeError,
        )
        setContent {
            val density = LocalDensity.current
            val bars = WindowInsets.systemBars
            val topInset = with(density) { bars.getTop(this).toDp().value }
            val bottomInset = with(density) { bars.getBottom(this).toDp().value }
            val state = remember(base, topInset, bottomInset) {
                base.copy(
                    chrome = base.chrome.copy(
                        topInset = topInset,
                        listTopPadding = topInset + ComposeTokens.PAGE_TOOLBAR_HEIGHT,
                        bottomInset = bottomInset + ComposeTokens.PAGE_BOTTOM_GAP,
                    ),
                )
            }
            val styles = rememberComposeTextStyles(state.fontFamily, state.fontPath, state.locale)
            val notice = remember { ComposeNoticeState() }
            var developerMode by remember {
                mutableStateOf(DeveloperPrefs.read(this@DeveloperActivity))
            }
            var runningAction by remember { mutableStateOf<String?>(null) }
            var storageRevision by remember { mutableIntStateOf(0) }
            var storageBytes by remember { mutableLongStateOf(0L) }
            var restartVisible by remember { mutableStateOf(false) }

            LaunchedEffect(storageRevision) {
                storageBytes = withContext(Dispatchers.IO) {
                    developerDatabaseBytes(this@DeveloperActivity)
                }
            }

            fun startAction(action: DeveloperActionItem) {
                if (runningAction != null) return
                runningAction = action.key
                DeveloperSettingsBridge.performAction(action.key) { result ->
                    runOnUiThread {
                        runningAction = null
                        storageRevision += 1
                        val message = result.getOrElse { it.message ?: "" }
                        if (message.isNotEmpty()) {
                            notice.showAppSnack(
                                message = message,
                                levelTitles = levelTitles,
                                gotItLabel = state.strings.gotIt,
                                level = ComposeBannerLevel.INFO,
                            )
                        }
                        if (action.key == ACTION_CLEAR_ALL_DATA) {
                            restartVisible = true
                        }
                    }
                }
            }

            fun handleAction(action: DeveloperActionItem) {
                if (runningAction != null) return
                if (action.destructive) {
                    notice.showDialog(
                        ComposeNoticeDialog(
                            title = action.title,
                            body = state.strings.confirmBodyTemplate.fillTemplate(
                                mapOf("action" to action.subtitle),
                            ),
                            confirmLabel = state.strings.run,
                            cancelLabel = state.strings.cancel,
                            destructive = true,
                            onConfirm = { startAction(action) },
                        ),
                    )
                    return
                }
                startAction(action)
            }

            BackHandler(enabled = true) {
                when {
                    restartVisible -> restartVisible = false
                    notice.dialog != null -> notice.dialog = null
                    else -> finish()
                }
            }
            DisposableEffect(Unit) {
                onDispose { notice.dialog = null }
            }

            Box(Modifier.fillMaxSize().background(state.colors.page)) {
                DeveloperScreen(
                    state = state,
                    developerMode = developerMode,
                    runningAction = runningAction,
                    storageBytes = storageBytes,
                    colors = state.colors,
                    styles = styles,
                    actions = DeveloperActions(
                        onBack = { finish() },
                        onToggleDeveloperMode = { value ->
                            developerMode = value
                            DeveloperPrefs.write(this@DeveloperActivity, value)
                        },
                        onAction = { action -> handleAction(action) },
                    ),
                )
                ComposeBanner(
                    message = notice.banner,
                    visible = notice.showBanner,
                    colors = state.colors,
                    textScale = state.textScale,
                    styles = styles,
                    topInset = state.topInset,
                    onHidden = { notice.showBanner = false },
                )
                val dialog = notice.dialog
                if (dialog != null) {
                    ComposeAlertDialog(
                        dialog = dialog,
                        colors = state.colors,
                        textScale = state.textScale,
                        styles = styles,
                        onDismiss = { notice.dialog = null },
                    )
                }
                if (restartVisible) {
                    ComposeAlertDialog(
                        dialog = ComposeNoticeDialog(
                            title = state.strings.restartNeeded,
                            body = state.strings.clearAllDone,
                            confirmLabel = state.strings.quitNow,
                            cancelLabel = state.strings.later,
                            destructive = true,
                            onConfirm = { finishAffinity() },
                        ),
                        colors = state.colors,
                        textScale = state.textScale,
                        styles = styles,
                        onDismiss = { restartVisible = false },
                    )
                }
            }
        }
    }

    companion object {
        private const val ACTION_CLEAR_ALL_DATA = "clearAllData"

        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, DeveloperActivity::class.java, payload)
    }
}
