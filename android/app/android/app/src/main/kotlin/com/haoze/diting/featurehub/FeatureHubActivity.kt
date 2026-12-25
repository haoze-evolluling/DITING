package com.haoze.diting.featurehub

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.composeIntent
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.overlay.FloatingLogOverlay
import com.haoze.diting.tabpages.TabPageChannel
import com.haoze.diting.tabpages.TabPageKey
import com.haoze.diting.tabpages.openDockDestination
import kotlinx.coroutines.launch

/** 「功能中心」页的独立 Activity。 */
class FeatureHubActivity : ComponentActivity() {
    private val refreshTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = FeatureHubUiState.fromPayload(composeBundlePayload(intent.extras))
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
                    // 与 Flutter 侧一致：非首页的 tab 返回时回到首页。
                    openDockDestination(this@FeatureHubActivity, TabPageKey.HUB, TabPageKey.HOME)
                }
            },
        )
        setContent {
            val density = LocalDensity.current
            val bars = WindowInsets.systemBars
            val topInset = with(density) { bars.getTop(this).toDp().value }
            val bottomInset = with(density) { bars.getBottom(this).toDp().value }
            val tick = refreshTick.intValue
            var latest by remember { mutableStateOf<FeatureHubUiState?>(null) }
            LaunchedEffect(tick) {
                if (tick == 0) return@LaunchedEffect
                val snapshot = TabPageChannel.snapshot(TabPageKey.HUB) ?: return@LaunchedEffect
                val next = FeatureHubUiState.fromPayload(snapshot)
                if (next.categories.isNotEmpty()) latest = next
            }
            val state = (latest ?: base).withWindowInsets(topInset, bottomInset)
            val styles = rememberComposeTextStyles(state.chrome.fontFamily, state.chrome.fontPath, state.chrome.locale)
            val scope = rememberCoroutineScope()
            ProvideFontScale(fontScale = 1f) {
                ComposePopupHost {
                    FeatureHubScreen(
                        state = state,
                        bottomInset = bottomInset,
                        styles = styles,
                        actions = FeatureHubActions(
                            onOpenRoute = { route, longPress ->
                                scope.launch {
                                    val result = TabPageChannel.action(
                                        ACTION_OPEN_ROUTE,
                                        mapOf("route" to route, "longPress" to longPress),
                                    )
                                    // 目标页由 Flutter 承载时结束本页，露出 Flutter 推入的页面。
                                    if (result?.get("flutter") == true) finish()
                                }
                            },
                            onSelectDock = { key ->
                                openDockDestination(this@FeatureHubActivity, TabPageKey.HUB, key)
                            },
                        ),
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshTick.intValue += 1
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
        const val ACTION_OPEN_ROUTE = "openFeatureRoute"

        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, FeatureHubActivity::class.java, payload)
    }
}

/** 用真实窗口边距覆盖 Flutter 侧下发的快照值（与其它迁移页面一致）。 */
internal fun FeatureHubUiState.withWindowInsets(topInset: Float, bottomInset: Float): FeatureHubUiState =
    copy(
        chrome = chrome.copy(
            topInset = topInset,
            listTopPadding = topInset + ComposeTokens.PAGE_TOOLBAR_HEIGHT,
            bottomInset = bottomInset + ComposeTokens.PAGE_BOTTOM_GAP,
            showBack = false,
        ),
    )
