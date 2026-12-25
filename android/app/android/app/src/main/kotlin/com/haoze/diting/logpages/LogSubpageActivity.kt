package com.haoze.diting.logpages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 日志子页面（缓存表 / 竞速 / Bootstrap / 订阅拦截 / 命中排行）的独立 Activity。 */
class LogSubpageActivity : ComponentActivity() {
    private val refreshTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = LogSubpageUiState.fromPayload(composeBundlePayload(intent.extras))
        val screen = base.screen
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(base.colors.page.toArgb()))
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val lightBars = base.colors.page.luminance() > 0.5f
        controller.isAppearanceLightStatusBars = lightBars
        controller.isAppearanceLightNavigationBars = lightBars
        setContent {
            val density = LocalDensity.current
            val bars = WindowInsets.systemBars
            val topInset = with(density) { bars.getTop(this).toDp().value }
            val bottomInset = with(density) { bars.getBottom(this).toDp().value }
            var latest by remember { mutableStateOf<LogSubpageUiState?>(null) }
            val notice = remember { ComposeNoticeState() }
            val scope = rememberCoroutineScope()
            val tick = refreshTick.intValue

            LaunchedEffect(tick) {
                if (tick == 0) return@LaunchedEffect
                val snapshot = TabPageChannel.action("logsSubpageSnapshot", mapOf("screen" to screen))
                    ?: return@LaunchedEffect
                val next = LogSubpageUiState.fromPayload(snapshot)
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
            val state = remember(raw, topInset, bottomInset) {
                raw.copy(
                    chrome = raw.chrome.copy(
                        topInset = topInset,
                        listTopPadding = topInset + ComposeTokens.PAGE_TOOLBAR_HEIGHT,
                        bottomInset = bottomInset + ComposeTokens.PAGE_BOTTOM_GAP,
                        showBack = true,
                    ),
                )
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
                        notice.showAppSnack(
                            message = result["message"] as String,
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
                    LogSubpageScreen(
                        state = state,
                        styles = styles,
                        actions = LogSubpageActions(
                            onBack = { finish() },
                            onRefresh = {
                                send("refreshLogs") { refreshTick.intValue += 1 }
                            },
                            onSelectRange = { value ->
                                val target = when (screen) {
                                    "race" -> "race"
                                    "bootstrap" -> "bootstrap"
                                    "subscriptionStats" -> "subscriptionStats"
                                    "hitRanking" -> "hitRanking"
                                    else -> return@LogSubpageActions
                                }
                                send(
                                    "setLogStatsRange",
                                    mapOf("target" to target, "value" to value),
                                ) { refreshTick.intValue += 1 }
                            },
                            onAction = { action, args ->
                                send(action, args) { refreshTick.intValue += 1 }
                            },
                            onCopy = { host, _ ->
                                val clipboard = getSystemService(ClipboardManager::class.java)
                                clipboard?.setPrimaryClip(ClipData.newPlainText("domain", host))
                                val template = state.strings["copiedHost"] ?: "{host}"
                                notice.showAppSnack(
                                    message = template.replace("{host}", host),
                                    levelTitles = composeNoticeLevels(state.strings),
                                    gotItLabel = state.strings["gotIt"] ?: "知道了",
                                )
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
        private const val SNAPSHOT_INTERVAL_MILLIS = 1000L

        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, LogSubpageActivity::class.java, payload)
    }
}

private fun composeNoticeLevels(strings: Map<String, String>): Map<Int, String> = mapOf(
    ComposeBannerLevel.INFO to (strings["noticeInfo"] ?: ""),
    ComposeBannerLevel.SUCCESS to (strings["noticeSuccess"] ?: ""),
    ComposeBannerLevel.WARNING to (strings["noticeWarning"] ?: ""),
    ComposeBannerLevel.ERROR to (strings["noticeError"] ?: ""),
)
