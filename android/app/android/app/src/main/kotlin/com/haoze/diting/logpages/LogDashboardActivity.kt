package com.haoze.diting.logpages

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeBanner
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.composeIntent
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.composeshared.showAppSnack
import com.haoze.diting.overlay.FloatingLogOverlay
import com.haoze.diting.tabpages.TabPageChannel
import com.haoze.diting.tabpages.TabPageKey
import com.haoze.diting.tabpages.openDockDestination
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 「日志仪表盘」的独立 Activity。 */
class LogDashboardActivity : ComponentActivity() {
    private val refreshTick = mutableIntStateOf(0)
    private val editingState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = LogDashboardUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(base.colors.page.toArgb()))
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val lightBars = base.colors.page.luminance() > 0.5f
        controller.isAppearanceLightStatusBars = lightBars
        controller.isAppearanceLightNavigationBars = lightBars
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (editingState.value) {
                        editingState.value = false
                        return
                    }
                    if (base.standalone) {
                        finish()
                        return
                    }
                    openDockDestination(this@LogDashboardActivity, TabPageKey.LOGS, TabPageKey.HOME)
                }
            },
        )
        setContent {
            val density = LocalDensity.current
            val bars = WindowInsets.systemBars
            val topInset = with(density) { bars.getTop(this).toDp().value }
            val bottomInset = with(density) { bars.getBottom(this).toDp().value }
            var latest by remember { mutableStateOf<LogDashboardUiState?>(null) }
            val notice = remember { ComposeNoticeState() }
            val scope = rememberCoroutineScope()
            val tick = refreshTick.intValue

            LaunchedEffect(tick) {
                if (tick == 0) return@LaunchedEffect
                val snapshot = TabPageChannel.snapshot(TabPageKey.LOGS) ?: return@LaunchedEffect
                val next = LogDashboardUiState.fromPayload(snapshot)
                if (next.title.isEmpty()) return@LaunchedEffect
                latest = next
            }

            LaunchedEffect(Unit) {
                while (true) {
                    delay(SNAPSHOT_INTERVAL_MILLIS)
                    refreshTick.intValue += 1
                }
            }

            val raw = latest ?: base
            val state = raw.withWindowInsets(topInset, bottomInset).let {
                if (it.standalone) {
                    it.copy(chrome = it.chrome.copy(showBack = true))
                } else {
                    it.copy(chrome = it.chrome.copy(showBack = false))
                }
            }
            val styles = rememberComposeTextStyles(
                state.chrome.fontFamily,
                state.chrome.fontPath,
                state.chrome.locale,
            )

            fun send(
                action: String,
                args: Map<String, Any?> = emptyMap(),
                done: () -> Unit = {},
            ) {
                scope.launch {
                    val result = TabPageChannel.action(action, args)
                    done()
                    if (result?.get("message") is String) {
                        val message = result["message"] as String
                        notice.showAppSnack(
                            message = message,
                            levelTitles = composeNoticeLevels(state.strings),
                            gotItLabel = state.strings["gotIt"] ?: "知道了",
                        )
                    }
                    if (result?.get("flutter") == true) finish()
                    refreshTick.intValue += 1
                }
            }

            ComposePopupHost {
                Box(Modifier.fillMaxSize()) {
                    LogDashboardScreen(
                        state = state,
                        editing = editingState.value,
                        bottomInset = bottomInset,
                        styles = styles,
                        actions = LogDashboardActions(
                            onToggleEdit = {
                                editingState.value = !editingState.value
                            },
                            onEdit = { editingState.value = true },
                            onMode = { send(ACTION_OPEN_LOG_MODE) },
                            onRefresh = {
                                send(ACTION_REFRESH_LOGS) { refreshTick.intValue += 1 }
                            },
                            onSelectDock = { key ->
                                openDockDestination(this@LogDashboardActivity, TabPageKey.LOGS, key)
                            },
                            onBack = { finish() },
                            onAction = { action, args ->
                                send(action, args) { refreshTick.intValue += 1 }
                            },
                        ),
                    )
                    ComposeBanner(
                        message = notice.banner,
                        visible = notice.showBanner,
                        colors = state.colors,
                        textScale = state.textScale,
                        styles = styles,
                        topInset = state.chrome.topInset,
                        onHidden = { notice.showBanner = false },
                    )
                    notice.dialog?.let { dialog ->
                        ComposeAlertDialog(
                            dialog = dialog,
                            colors = state.colors,
                            textScale = state.textScale,
                            styles = styles,
                            onDismiss = { notice.dialog = null },
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        FloatingLogOverlay.setAppForeground(this, true)
    }

    override fun onStop() {
        FloatingLogOverlay.setAppForeground(this, false)
        super.onStop()
    }

    companion object {
        const val ACTION_OPEN_LOG_MODE = "openLogMode"
        const val ACTION_REFRESH_LOGS = "refreshLogs"
        private const val SNAPSHOT_INTERVAL_MILLIS = 1000L

        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, LogDashboardActivity::class.java, payload)
    }
}

/** 用真实窗口边距覆盖 Flutter 侧下发的快照值（与其它迁移页面一致）。 */
internal fun LogDashboardUiState.withWindowInsets(
    topInset: Float,
    bottomInset: Float,
): LogDashboardUiState = copy(
    chrome = chrome.copy(
        topInset = topInset,
        listTopPadding = topInset + ComposeTokens.PAGE_TOOLBAR_HEIGHT,
        bottomInset = bottomInset + ComposeTokens.PAGE_BOTTOM_GAP,
        showBack = standalone,
    ),
)

private fun composeNoticeLevels(strings: Map<String, String>): Map<Int, String> = mapOf(
    ComposeBannerLevel.INFO to (strings["noticeInfo"] ?: ""),
    ComposeBannerLevel.SUCCESS to (strings["noticeSuccess"] ?: ""),
    ComposeBannerLevel.WARNING to (strings["noticeWarning"] ?: ""),
    ComposeBannerLevel.ERROR to (strings["noticeError"] ?: ""),
)
