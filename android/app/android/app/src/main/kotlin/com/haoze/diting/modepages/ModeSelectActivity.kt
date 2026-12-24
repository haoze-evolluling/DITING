package com.haoze.diting.modepages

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
import com.haoze.diting.composeshared.composeJsonPayload
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.composeshared.rememberComposeTextStyles

/** 「运行模式」页的独立 Activity：模式选择直接写入 `diting_settings` 偏好。 */
class ModeSelectActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = ModeSelectUiState.fromPayload(composeBundlePayload(intent.extras))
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
            val styles = rememberComposeTextStyles(state.fontFamily, state.fontPath, state.locale)
            var currentMode by remember { mutableStateOf(ModePrefs.workMode(this@ModeSelectActivity)) }
            var expandedMode by remember { mutableStateOf(currentMode) }

            fun confirm() {
                ModePrefs.setWorkMode(this@ModeSelectActivity, expandedMode)
                ModePrefs.setWorkModeSelected(this@ModeSelectActivity, true)
                if (ModePrefs.isOnboardingCompleted(this@ModeSelectActivity)) {
                    finish()
                    return
                }
                val onboarding = composeJsonPayload(state.onboardingPayload).orEmpty().toMutableMap()
                onboarding["showBack"] = state.showBack
                startActivity(ModeOnboardingActivity.intent(this@ModeSelectActivity, onboarding))
                finish()
            }

            fun handleBack() {
                val selected = workModeSelected()
                if (!state.showBack && !selected) {
                    finishAffinity()
                } else {
                    finish()
                }
            }

            BackHandler(enabled = true) { handleBack() }
            ModeSelectScreen(
                state = state,
                currentMode = currentMode,
                expandedMode = expandedMode,
                colors = state.colors,
                styles = styles,
                actions = ModeSelectActions(
                    onBack = { handleBack() },
                    onSelect = { key ->
                        if (expandedMode == key && currentMode == key) {
                            confirm()
                        } else {
                            expandedMode = key
                            currentMode = key
                            ModePrefs.setWorkMode(this@ModeSelectActivity, key)
                        }
                    },
                    onConfirm = { confirm() },
                ),
            )
        }
    }

    private fun workModeSelected(): Boolean =
        getSharedPreferences(MODE_PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_WORK_MODE_SELECTED, false)

    companion object {
        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, ModeSelectActivity::class.java, payload)
    }
}
