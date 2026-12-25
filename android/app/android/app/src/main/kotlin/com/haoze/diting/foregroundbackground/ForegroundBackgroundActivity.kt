package com.haoze.diting.foregroundbackground

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.composeIntent
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.platform.BatteryOptimizationProbe

/**
 * 「前后台行为」及其子页面（IPv6 模式、自定义路由、排除路由）的独立 Activity。
 * 动态偏好直接读写 `dns_vpn_prefs` 与当前工作模式的数据集容器。
 */
class ForegroundBackgroundActivity : ComponentActivity() {
    private var batteryPending = false
    private val batteryLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        if (!batteryPending) return@registerForActivityResult
        batteryPending = false
        BatteryOptimizationProbe.awaitSettled(this) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = ForegroundBackgroundUiState.fromPayload(composeBundlePayload(intent.extras))
        val store: ForegroundBehaviorStore = PrefsForegroundBehaviorStore(this)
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
                    ),
                )
            }
            ProvideFontScale(fontScale = 1f) {
                ComposePopupHost {
                    Box(Modifier.fillMaxSize()) {
                        ForegroundBackgroundApp(
                            state = state,
                            store = store,
                            onRequestIgnoreBattery = ::requestIgnoreBatteryOptimization,
                            onFinish = { finish() },
                        )
                    }
                }
            }
        }
    }

    private fun requestIgnoreBatteryOptimization() {
        if (batteryPending) return
        if (BatteryOptimizationProbe.isIgnoring(this)) return
        batteryPending = true
        runCatching { batteryLauncher.launch(BatteryOptimizationProbe.requestIntent(this)) }
            .onFailure { batteryPending = false }
    }

    companion object {
        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, ForegroundBackgroundActivity::class.java, payload)
    }
}
