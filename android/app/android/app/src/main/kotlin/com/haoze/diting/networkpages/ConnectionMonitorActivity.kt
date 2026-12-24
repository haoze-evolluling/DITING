package com.haoze.diting.networkpages

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.composeIntent
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.composeshared.rememberComposeTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 「连接监控」页的独立 Activity：直接向数据面查询连接快照并按应用聚合。 */
class ConnectionMonitorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = ConnectionMonitorUiState.fromPayload(composeBundlePayload(intent.extras))
        val source: FlowSource = DataPlaneFlowSource(this)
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
            val state = remember(base, topInset, bottomInset) {
                base.copy(
                    chrome = base.chrome.copy(
                        topInset = topInset,
                        listTopPadding = topInset + ComposeTokens.PAGE_TOOLBAR_HEIGHT,
                        bottomInset = bottomInset + ComposeTokens.PAGE_BOTTOM_GAP,
                        showBack = true,
                    ),
                )
            }
            var view by remember { mutableStateOf(FlowViewState()) }
            var manualRefresh by remember { mutableStateOf(0) }
            val mutex = remember { Mutex() }
            val styles = rememberComposeTextStyles(state.fontFamily, state.fontPath, state.locale)

            LaunchedEffect(Unit) {
                view = withContext(Dispatchers.IO) {
                    mutex.withLock { refreshFlowState(source, view, full = true) }
                }
                while (true) {
                    delay(2000)
                    view = withContext(Dispatchers.IO) {
                        mutex.withLock { refreshFlowState(source, view, full = false) }
                    }
                }
            }
            LaunchedEffect(manualRefresh) {
                if (manualRefresh == 0) return@LaunchedEffect
                view = withContext(Dispatchers.IO) {
                    mutex.withLock { refreshFlowState(source, view, full = true) }
                }
            }
            BackHandler(enabled = true) { finish() }
            ConnectionMonitorScreen(
                state = state,
                view = view,
                colors = state.colors,
                styles = styles,
                actions = ConnectionMonitorActions(
                    onBack = { finish() },
                    onRefresh = { manualRefresh += 1 },
                ),
            )
        }
    }

    companion object {
        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, ConnectionMonitorActivity::class.java, payload)
    }
}
