package com.haoze.diting.traffic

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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeBanner
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeNavigationDock
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.composeDockInset
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.composeIntent
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.composeshared.showAppSnack
import com.haoze.diting.overlay.FloatingLogOverlay
import com.haoze.diting.rootpages.RootPageChannel
import com.haoze.diting.rootpages.parseDock
import com.haoze.diting.rootpages.selectedDockIndex
import com.haoze.diting.rootpages.startRootActivity
import com.haoze.diting.rootpages.str
import com.haoze.diting.rootpages.strings
import com.haoze.diting.rootpages.obj
import com.haoze.diting.tabpages.TabPageKey
import com.haoze.diting.tabpages.openDockDestination
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 「应用流量」页及其子页面（流量总量、全部记录）的独立 Activity。 */
class TrafficActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val baseRaw = composeBundlePayload(intent.extras)
        val screen = baseRaw.str("screen", "main")
        val baseChrome = ComposePageChrome.fromPayload(baseRaw)
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(baseChrome.colors.page.toArgb()))
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val lightBars = baseChrome.colors.page.luminance() > 0.5f
        controller.isAppearanceLightStatusBars = lightBars
        controller.isAppearanceLightNavigationBars = lightBars
        setContent {
            val density = LocalDensity.current
            val bars = WindowInsets.systemBars
            val topInset = with(density) { bars.getTop(this).toDp().value }
            val bottomInset = with(density) { bars.getBottom(this).toDp().value }
            var latest by remember { mutableStateOf<Map<String, Any?>?>(null) }
            val notice = remember { ComposeNoticeState() }
            val scope = rememberCoroutineScope()
            val raw = latest ?: baseRaw
            val chrome = remember(raw, topInset, bottomInset) {
                val parsed = ComposePageChrome.fromPayload(raw)
                parsed.copy(
                    topInset = topInset,
                    listTopPadding = topInset + ComposeTokens.PAGE_TOOLBAR_HEIGHT,
                    bottomInset = if (!baseChrome.showBack && baseRaw["standalone"] != true) composeDockInset(bottomInset) else bottomInset + ComposeTokens.PAGE_BOTTOM_GAP,
                    showBack = screen != "main" || baseChrome.showBack,
                )
            }
            val styles = rememberComposeTextStyles(
                chrome.fontFamily,
                chrome.fontPath,
                chrome.locale,
            )
            val dock = remember(raw) { parseDock(raw["dock"]) }
            val showDock = !baseChrome.showBack && raw["standalone"] != true && dock.isNotEmpty()
            val selectedDock = remember(raw, dock) { selectedDockIndex(dock, raw["selectedKey"]?.toString() ?: "traffic") }
            val strings = raw.strings()
            val levelTitles = mapOf(
                ComposeBannerLevel.INFO to (strings["noticeInfo"] ?: ""),
                ComposeBannerLevel.SUCCESS to (strings["noticeSuccess"] ?: ""),
                ComposeBannerLevel.WARNING to (strings["noticeWarning"] ?: ""),
                ComposeBannerLevel.ERROR to (strings["noticeError"] ?: ""),
            )

            fun applyResult(result: Map<String, Any?>?) {
                val message = result?.get("message") as? String
                if (!message.isNullOrEmpty()) {
                    notice.showAppSnack(
                        message = message,
                        levelTitles = levelTitles,
                        gotItLabel = strings["gotIt"] ?: "知道了",
                    )
                }
            }

            fun refreshNow() {
                scope.launch {
                    val snapshot = RootPageChannel.snapshot("traffic", screen)
                    if (!snapshot.isNullOrEmpty()) latest = snapshot
                }
            }

            fun send(action: String, args: Map<String, Any?>) {
                scope.launch {
                    val result = RootPageChannel.action("traffic", screen, action, args)
                    applyResult(result)
                    val snapshot = RootPageChannel.snapshot("traffic", screen)
                    if (!snapshot.isNullOrEmpty()) latest = snapshot
                }
            }

            fun openSubpage(target: String) {
                scope.launch {
                    val snapshot = RootPageChannel.snapshot("traffic", target)
                        ?: baseRaw
                    val payload = HashMap<String, Any?>(snapshot)
                    payload["screen"] = target
                    startRootSubpage(payload)
                }
            }

            LaunchedEffect(screen) {
                var loops = 0
                while (true) {
                    delay(SNAPSHOT_INTERVAL_MILLIS)
                    val snapshot = RootPageChannel.snapshot("traffic", screen)
                    if (!snapshot.isNullOrEmpty()) latest = snapshot
                    loops += 1
                    if (loops % REFRESH_EVERY_LOOPS == 0) {
                        RootPageChannel.action("traffic", screen, "refresh")
                    }
                }
            }

            ComposePopupHost {
                Box(Modifier.fillMaxSize()) {
                    TrafficScreen(
                        chrome = chrome,
                        payload = raw,
                        styles = styles,
                        actions = TrafficActions(
                            onBack = {
                                if (chrome.showBack || screen != "main") {
                                    finish()
                                } else {
                                    openDockDestination(
                                        this@TrafficActivity,
                                        "traffic",
                                        TabPageKey.HOME,
                                    )
                                }
                            },
                            onAction = { action, args -> send(action, args) },
                            onOpenSubpage = { target -> openSubpage(target) },
                            onSelectDock = { key -> openDockDestination(this@TrafficActivity, "traffic", key) },
                        ),
                    )
                    if (showDock) {
                        ComposeNavigationDock(
                            destinations = dock,
                            selectedIndex = selectedDock,
                            colors = chrome.colors,
                            textScale = chrome.textScale,
                            styles = styles,
                            bottomInset = bottomInset,
                            onSelected = { index ->
                                dock.getOrNull(index)?.let { dest ->
                                    openDockDestination(this@TrafficActivity, "traffic", dest.key)
                                }
                            },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                    ComposeBanner(
                        message = notice.banner,
                        visible = notice.showBanner,
                        colors = chrome.colors,
                        textScale = chrome.textScale,
                        styles = styles,
                        topInset = chrome.topInset,
                        onHidden = { notice.showBanner = false },
                    )
                    notice.dialog?.let { dialog ->
                        ComposeAlertDialog(
                            dialog = dialog,
                            colors = chrome.colors,
                            textScale = chrome.textScale,
                            styles = styles,
                            onDismiss = { notice.dialog = null },
                        )
                    }
                }
            }
        }
    }

    private fun startRootSubpage(payload: Map<String, Any?>) {
        startActivity(intent(this, payload))
        overridePendingTransition(0, 0)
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
        private const val REFRESH_EVERY_LOOPS = 30

        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, TrafficActivity::class.java, payload)
    }
}

