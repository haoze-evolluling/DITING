package com.haoze.diting.othersettings

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class OtherSettingsUiStateTest {
    @Test
    fun emptyPayloadGivesFlutterDefaults() {
        val state = OtherSettingsUiState.fromPayload(null)
        assertEquals("其他设置", state.strings.title)
        assertEquals("开发者选项", state.strings.devOptions)
        assertEquals("运行设置", state.strings.runSection)
        assertEquals("运行模式", state.strings.workMode)
        assertEquals("使用向导", state.strings.guide)
        assertEquals("应用与系统", state.strings.systemSection)
        assertEquals("语言设置", state.strings.language)
        assertEquals(1f, state.textScale)
        assertEquals(false, state.showBack)
    }

    @Test
    fun payloadOverridesEveryField() {
        val payload = mapOf(
            "title" to "Other settings",
            "devOptions" to "Developer options",
            "runSection" to "Run",
            "workMode" to "Work mode",
            "guide" to "Setup guide",
            "systemSection" to "App & system",
            "language" to "Language",
            "pageColor" to 0xFF101418L,
            "cardColor" to 0xFF1C2026L,
            "insetColor" to 0xFF262A30L,
            "onSurface" to 0xFFE3E6EA,
            "onSurfaceVariant" to 0xFFC1C6CC,
            "textScale" to 1.2,
            "topInset" to 32,
            "listTopPadding" to 104,
            "bottomInset" to 72,
            "showBack" to true,
            "fontFamily" to "MyFount",
            "fontPath" to "/fonts/myfount.ttf",
        )
        val state = OtherSettingsUiState.fromPayload(payload)
        assertEquals("Other settings", state.strings.title)
        assertEquals("Language", state.strings.language)
        assertEquals(Color(0xFF101418L.toInt()).value, state.pageColor.value)
        assertEquals(Color(0xFF1C2026L.toInt()).value, state.cardColor.value)
        assertEquals(Color(0xFF262A30L.toInt()).value, state.insetColor.value)
        assertEquals(Color(0xFFE3E6EA.toInt()).value, state.onSurface.value)
        assertEquals(Color(0xFFC1C6CC.toInt()).value, state.onSurfaceVariant.value)
        assertEquals(1.2f, state.textScale)
        assertEquals(32f, state.topInset)
        assertEquals(104f, state.listTopPadding)
        assertEquals(72f, state.bottomInset)
        assertEquals(true, state.showBack)
        assertEquals("MyFount", state.fontFamily)
        assertEquals("/fonts/myfount.ttf", state.fontPath)
    }

    @Test
    fun unknownKeysAreIgnored() {
        val state = OtherSettingsUiState.fromPayload(mapOf("bogus" to "x"))
        assertEquals("其他设置", state.strings.title)
    }

    @Test
    fun payloadKeysMatchTheDocumentedContract() {
        assertEquals("title", OtherSettingsUiState.KEY_TITLE)
        assertEquals("devOptions", OtherSettingsUiState.KEY_DEV_OPTIONS)
        assertEquals("runSection", OtherSettingsUiState.KEY_RUN_SECTION)
        assertEquals("workMode", OtherSettingsUiState.KEY_WORK_MODE)
        assertEquals("guide", OtherSettingsUiState.KEY_GUIDE)
        assertEquals("systemSection", OtherSettingsUiState.KEY_SYSTEM_SECTION)
        assertEquals("language", OtherSettingsUiState.KEY_LANGUAGE)
        assertEquals("pageColor", OtherSettingsUiState.KEY_PAGE_COLOR)
        assertEquals("cardColor", OtherSettingsUiState.KEY_CARD_COLOR)
        assertEquals("insetColor", OtherSettingsUiState.KEY_INSET_COLOR)
        assertEquals("onSurface", OtherSettingsUiState.KEY_ON_SURFACE)
        assertEquals("onSurfaceVariant", OtherSettingsUiState.KEY_ON_SURFACE_VARIANT)
        assertEquals("textScale", OtherSettingsUiState.KEY_TEXT_SCALE)
        assertEquals("topInset", OtherSettingsUiState.KEY_TOP_INSET)
        assertEquals("listTopPadding", OtherSettingsUiState.KEY_LIST_TOP_PADDING)
        assertEquals("bottomInset", OtherSettingsUiState.KEY_BOTTOM_INSET)
        assertEquals("showBack", OtherSettingsUiState.KEY_SHOW_BACK)
        assertEquals("fontFamily", OtherSettingsUiState.KEY_FONT_FAMILY)
        assertEquals("fontPath", OtherSettingsUiState.KEY_FONT_PATH)
    }

    @Test
    fun channelAndActionContract() {
        assertEquals("com.haoze.diting/other_settings", OtherSettingsBridge.CHANNEL)
        assertEquals("open", OtherSettingsBridge.METHOD_OPEN)
        assertEquals("consumeInitialRoute", OtherSettingsBridge.METHOD_CONSUME_INITIAL_ROUTE)
        assertEquals("onRoute", OtherSettingsBridge.METHOD_ON_ROUTE)
        assertEquals("modeSelect", OtherSettingsActions.MODE_SELECT)
        assertEquals("modeOnboarding", OtherSettingsActions.MODE_ONBOARDING)
        assertEquals("language", OtherSettingsActions.LANGUAGE)
        assertEquals("developer", OtherSettingsActions.DEVELOPER)
        assertEquals("back", OtherSettingsActions.BACK)
    }

    @Test
    fun iconCodepointsMatchTablerIcons1430() {
        assertEquals(0xeb40, TablerGlyphs.TOOL)
        assertEquals(0xeef7, TablerGlyphs.STACK_2)
        assertEquals(0xeac5, TablerGlyphs.INFO_CIRCLE)
        assertEquals(0xebbe, TablerGlyphs.LANGUAGE)
        assertEquals(0xea61, TablerGlyphs.CHEVRON_RIGHT)
        assertEquals(0xea60, TablerGlyphs.CHEVRON_LEFT)
    }
}
