package com.haoze.diting.othersettings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [33],
    qualifiers = "w400dp-h900dp-mdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OtherSettingsInteractionsTest {
    @get:Rule val rule = createComposeRule()

    private fun state(showBack: Boolean = false) = OtherSettingsUiState.default().copy(
        topInset = 24f,
        listTopPadding = 96f,
        showBack = showBack,
    )

    @Test
    fun clickingWorkModeReportsModeSelect() {
        var action: String? = null
        rule.setContent {
            OtherSettingsScreen(state = state(), onAction = { action = it })
        }
        rule.onNodeWithText("运行模式").performClick()
        assertEquals(OtherSettingsActions.MODE_SELECT, action)
    }

    @Test
    fun clickingGuideReportsModeOnboarding() {
        var action: String? = null
        rule.setContent {
            OtherSettingsScreen(state = state(), onAction = { action = it })
        }
        rule.onNodeWithText("使用向导").performClick()
        assertEquals(OtherSettingsActions.MODE_ONBOARDING, action)
    }

    @Test
    fun clickingLanguageReportsLanguage() {
        var action: String? = null
        rule.setContent {
            OtherSettingsScreen(state = state(), onAction = { action = it })
        }
        rule.onNodeWithText("语言设置").performClick()
        assertEquals(OtherSettingsActions.LANGUAGE, action)
    }
}
