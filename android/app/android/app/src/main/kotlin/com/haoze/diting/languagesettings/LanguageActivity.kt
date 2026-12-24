package com.haoze.diting.languagesettings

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
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.composeIntent
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.composeshared.rememberComposeTextStyles

/** 「语言设置」页的独立 Activity：语言模式直接写入 `dns_vpn_prefs`。 */
class LanguageActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = LanguageUiState.fromPayload(composeBundlePayload(intent.extras))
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
            var selectedMode by remember {
                mutableStateOf(LanguagePrefs.read(this@LanguageActivity))
            }
            val language = LanguagePrefs.effectiveLanguage(selectedMode)
            val strings = state.stringsFor(language)
            val styles = rememberComposeTextStyles(state.fontFamily, state.fontPath, language)
            BackHandler(enabled = true) { finish() }
            ComposePopupHost {
                Box(Modifier.fillMaxSize().background(state.colors.page)) {
                    LanguageScreen(
                        state = state,
                        strings = strings,
                        selectedMode = selectedMode,
                        colors = state.colors,
                        styles = styles,
                        actions = LanguageActions(
                            onBack = { finish() },
                            onSelect = { option ->
                                selectedMode = option
                                LanguagePrefs.write(this@LanguageActivity, option)
                            },
                        ),
                    )
                }
            }
        }
    }

    companion object {
        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, LanguageActivity::class.java, payload)
    }
}
