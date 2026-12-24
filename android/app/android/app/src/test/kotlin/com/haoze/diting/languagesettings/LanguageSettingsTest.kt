package com.haoze.diting.languagesettings

import android.content.Context
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.rememberComposeTextStyles
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class LanguageSettingsPrefsTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun readsDefaultsAndPersistsSelection() {
        context.getSharedPreferences(LANGUAGE_PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        assertEquals("system", LanguagePrefs.read(context))
        LanguagePrefs.write(context, "english")
        assertEquals("english", LanguagePrefs.read(context))
        assertEquals(
            "english",
            context.getSharedPreferences(LANGUAGE_PREFS, Context.MODE_PRIVATE)
                .getString(KEY_APP_LANGUAGE_MODE, null),
        )
        LanguagePrefs.write(context, "bogus")
        assertEquals("system", LanguagePrefs.read(context))
    }

    @Test
    fun effectiveLanguageResolvesMode() {
        assertEquals("zh", LanguagePrefs.effectiveLanguage("chinese"))
        assertEquals("en", LanguagePrefs.effectiveLanguage("english"))
        assertEquals(
            LanguagePrefs.systemLanguage(),
            LanguagePrefs.effectiveLanguage("system"),
        )
    }

    @Test
    fun payloadParsesZhAndEnStrings() {
        val fallback = LanguageUiState.fromPayload(null)
        assertEquals("语言设置", fallback.stringsFor("zh").title)
        assertEquals("Language", fallback.stringsFor("en").title)

        val state = LanguageUiState.fromPayload(
            mapOf(
                "stringsZh" to """{"title":"语言","section":"界面","rowTitle":"行","optionSystem":"系统","optionChinese":"中文","optionEnglish":"英文"}""",
                "stringsEn" to """{"title":"Lang","section":"Section","rowTitle":"Row","optionSystem":"System","optionChinese":"Chinese","optionEnglish":"English"}""",
                "textScale" to 1.2,
                "showBack" to true,
            ),
        )
        assertEquals("语言", state.stringsFor("zh").title)
        assertEquals("界面", state.stringsFor("zh").section)
        assertEquals("Lang", state.stringsFor("en").title)
        assertEquals("English", state.stringsFor("en").optionEnglish)
        assertEquals(1.2f, state.textScale)
        assertEquals(true, state.showBack)
    }

    @Test
    fun bridgeContract() {
        assertEquals("com.haoze.diting/language_settings", LanguageSettingsBridge.CHANNEL)
        assertEquals("open", LanguageSettingsBridge.METHOD_OPEN)
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w450dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LanguageScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun state() = LanguageUiState.fromPayload(
        mapOf(
            "textScale" to 1.0,
            "topInset" to 24,
            "listTopPadding" to 96,
            "bottomInset" to 0,
            "showBack" to true,
        ),
    )

    @Test
    fun geometryAndSelectionFlowMatchFlutter() {
        var selected: String? = null
        val state = state()
        rule.setContent {
            val styles = rememberComposeTextStyles(null, null)
            ComposePopupHost {
                LanguageScreen(
                    state = state,
                    strings = state.stringsFor("zh"),
                    selectedMode = "system",
                    colors = state.colors,
                    styles = styles,
                    actions = LanguageActions(
                        onBack = {},
                        onSelect = { selected = it },
                    ),
                )
            }
        }
        assertCenterY(
            130f,
            rule.onNodeWithText("界面语言", useUnmergedTree = true).getUnclippedBoundsInRoot(),
            "section",
        )
        assertCenterY(
            181f,
            rule.onNodeWithText("跟随系统", useUnmergedTree = true).getUnclippedBoundsInRoot(),
            "value",
        )

        rule.onNodeWithText("跟随系统").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("English").performClick()
        rule.waitForIdle()
        assertEquals("english", selected)
    }

    private fun assertCenterY(expected: Float, bounds: DpRect, label: String) {
        val center = (bounds.top.value + bounds.bottom.value) / 2
        assertEquals(label, expected, center, 1.5f)
    }
}
