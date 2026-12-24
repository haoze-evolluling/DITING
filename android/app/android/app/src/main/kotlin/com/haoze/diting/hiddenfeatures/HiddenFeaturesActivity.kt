package com.haoze.diting.hiddenfeatures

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

/** 「隐藏功能」页的独立 Activity：隐藏集合直接读写原生 SharedPreferences。 */
class HiddenFeaturesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = HiddenFeaturesUiState.fromPayload(composeBundlePayload(intent.extras))
        val store: HiddenFeaturesStore = PrefsHiddenFeaturesStore(this, base.simpleSeedKeys)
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
            var hidden by remember { mutableStateOf(store.read()) }
            val styles = rememberComposeTextStyles(state.fontFamily, state.fontPath, state.locale)
            BackHandler(enabled = true) { finish() }
            HiddenFeaturesScreen(
                state = state,
                hidden = hidden,
                colors = state.colors,
                styles = styles,
                actions = HiddenFeaturesActions(
                    onBack = { finish() },
                    onReset = { hidden = store.resetAll() },
                    onSetVisible = { key, visible -> hidden = store.setVisible(key, visible) },
                    onToggle = { key -> hidden = store.setVisible(key, key in hidden) },
                ),
            )
        }
    }

    companion object {
        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, HiddenFeaturesActivity::class.java, payload)
    }
}
