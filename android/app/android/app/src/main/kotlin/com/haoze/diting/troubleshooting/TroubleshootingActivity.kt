package com.haoze.diting.troubleshooting

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.remember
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

/** 「故障排查」及其子页面的独立 Activity。 */
class TroubleshootingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = TroubleshootingUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(base.colors.page.toArgb()))
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val lightBars = base.colors.page.luminance() > 0.5f
        controller.isAppearanceLightStatusBars = lightBars
        controller.isAppearanceLightNavigationBars = lightBars
        val initialScreen = when (base.screen) {
            "codeDetail" -> TroubleshootingScreen.CodeDetail(base.code)
            "logContent" -> TroubleshootingScreen.LogContent(base.logKind, base.logName)
            else -> TroubleshootingScreen.Main(base.initialTab)
        }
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
            val styles = rememberComposeTextStyles(state.fontFamily, state.fontPath, state.locale)
            ProvideFontScale(fontScale = 1f) {
                ComposePopupHost {
                    TroubleshootingApp(
                        state = state,
                        styles = styles,
                        initialScreen = initialScreen,
                        onFinish = { finish() },
                    )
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
        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, TroubleshootingActivity::class.java, payload)
    }
}
