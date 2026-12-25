package com.haoze.diting.dnspages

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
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

/** 「解析策略」及其模式配置子页的独立 Activity。 */
class DnsResolutionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = DnsResolutionUiState.fromPayload(composeBundlePayload(intent.extras))
        val prefs = DnsPrefs(this)
        val applier = buildApplier(this, base)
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
            val styles = rememberComposeTextStyles(state.fontFamily, state.fontPath, state.locale)
            val notice = remember { ComposeNoticeState() }
            val levelTitles = remember(state.strings) {
                mapOf(
                    ComposeBannerLevel.INFO to state.strings.noticeInfo,
                    ComposeBannerLevel.SUCCESS to state.strings.noticeSuccess,
                    ComposeBannerLevel.WARNING to state.strings.noticeWarning,
                    ComposeBannerLevel.ERROR to state.strings.noticeError,
                )
            }
            fun showSnack(message: String, level: Int) {
                notice.showAppSnack(
                    message = message,
                    levelTitles = levelTitles,
                    gotItLabel = state.strings.gotIt,
                    level = level,
                )
            }
            var modeId by remember { mutableStateOf(base.initialModeId) }
            val actions = DnsResolutionActions(
                onBack = { finish() },
                onOpenMode = { modeId = it },
                onOpenDns64 = { openFlutterRoute(this, ROUTE_DNS64) },
                onError = { message -> showSnack(message, ComposeBannerLevel.ERROR) },
            )
            BackHandler(enabled = modeId != null) { modeId = null }
            BackHandler(enabled = modeId == null) { finish() }
            ComposePopupHost {
                Box(Modifier.fillMaxSize().background(state.colors.page)) {
                    if (modeId == null) {
                        DnsResolutionScreen(
                            state = state,
                            prefs = prefs,
                            styles = styles,
                            applier = applier,
                            actions = actions,
                        )
                    } else {
                        DnsResolutionConfigScreen(
                            state = state,
                            prefs = prefs,
                            styles = styles,
                            modeId = modeId,
                            applier = applier,
                            actions = actions,
                        )
                    }
                    ComposeBanner(
                        message = notice.banner,
                        visible = notice.showBanner,
                        colors = state.colors,
                        textScale = state.textScale,
                        styles = styles,
                        topInset = state.topInset,
                        onHidden = { notice.showBanner = false },
                    )
                }
            }
        }
    }

    companion object {
        private const val ROUTE_DNS64 = "/network/dns64"

        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, DnsResolutionActivity::class.java, payload)
    }
}
