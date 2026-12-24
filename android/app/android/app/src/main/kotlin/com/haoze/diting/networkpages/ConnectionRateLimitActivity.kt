package com.haoze.diting.networkpages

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
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 「连接限速」页的独立 Activity：参数直接读写原生 SharedPreferences，运行中热应用 DNS 配置。 */
class ConnectionRateLimitActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = ConnectionRateLimitUiState.fromPayload(composeBundlePayload(intent.extras))
        val store: RateLimitStore = PrefsRateLimitStore(this)
        val applier: RateLimitApplier = NativeRateLimitApplier(
            this,
            base.presetProviders,
            base.presetBootstrap,
            base.strings.notificationStrings(),
        )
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
            var settings by remember { mutableStateOf(store.read()) }
            val styles = rememberComposeTextStyles(state.fontFamily, state.fontPath, state.locale)
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            val levelTitles = remember(state.strings) {
                mapOf(
                    ComposeBannerLevel.INFO to state.strings.noticeError,
                    ComposeBannerLevel.SUCCESS to state.strings.noticeError,
                    ComposeBannerLevel.WARNING to state.strings.noticeError,
                    ComposeBannerLevel.ERROR to state.strings.noticeError,
                )
            }

            fun apply() {
                scope.launch {
                    val error = withContext(Dispatchers.IO) { applier.applyIfRunning() }
                    if (error != null && error.isNotEmpty()) {
                        notice.showAppSnack(
                            message = error,
                            levelTitles = levelTitles,
                            gotItLabel = state.strings.gotIt,
                            level = ComposeBannerLevel.ERROR,
                        )
                    }
                }
            }

            BackHandler(enabled = true) {
                if (notice.dialog != null) notice.dialog = null else finish()
            }
            DisposableEffect(Unit) { onDispose { notice.dialog = null } }

            ComposePopupHost {
                Box(Modifier.fillMaxSize().background(state.colors.page)) {
                    ConnectionRateLimitScreen(
                        state = state,
                        settings = settings,
                        colors = state.colors,
                        styles = styles,
                        actions = ConnectionRateLimitActions(
                            onBack = { finish() },
                            onEnabledChange = { value ->
                                settings = settings.copy(enabled = value)
                                store.setEnabled(value)
                                apply()
                            },
                            onRateChange = { value ->
                                val next = RateLimitSettings.clampRate(value)
                                settings = settings.copy(rate = next)
                                store.setRate(next)
                                apply()
                            },
                            onBurstChange = { value ->
                                val next = RateLimitSettings.clampBurst(value)
                                settings = settings.copy(burst = next)
                                store.setBurst(next)
                                apply()
                            },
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
                }
            }
        }
    }

    companion object {
        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, ConnectionRateLimitActivity::class.java, payload)
    }
}
