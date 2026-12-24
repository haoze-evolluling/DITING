package com.haoze.diting.hiddenfeatures

import android.content.Intent
import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class HiddenFeaturesActivityTest {
    private fun payloadOf(intent: Intent): Map<String, Any?> {
        val extras = intent.extras ?: return emptyMap()
        val payload = HashMap<String, Any?>(extras.size())
        for (key in extras.keySet()) payload[key] = extras.get(key)
        return payload
    }

    @Test
    fun intentCarriesSnapshot() {
        val context = RuntimeEnvironment.getApplication()
        val payload = mapOf(
            "title" to "隐藏功能",
            "reset" to "恢复全部显示",
            "pageColor" to 0xFFF7F9FC.toInt(),
            "textScale" to 1.2,
            "showBack" to true,
        )
        val intent = HiddenFeaturesActivity.intent(context, payload)
        assertEquals(HiddenFeaturesActivity::class.java.name, intent.component?.className)
        val restored = payloadOf(intent)
        assertEquals("隐藏功能", restored["title"])
        assertEquals(0xFFF7F9FC.toInt(), restored["pageColor"])
        assertEquals(1.2, restored["textScale"])
        assertEquals(true, restored["showBack"])
    }

    @Test
    fun stateParsesSectionsAndSeedKeys() {
        val sections = JSONArray()
            .put(
                JSONObject()
                    .put("title", "DNS 解析")
                    .put(
                        "items",
                        JSONArray()
                            .put(JSONObject().put("key", "provider_management").put("title", "解析服务商").put("glyph", "upstream"))
                            .put(JSONObject().put("key", "resolution_mode").put("title", "解析策略").put("glyph", "shuffle")),
                    ),
            )
            .put(
                JSONObject()
                    .put("title", "应用与网络")
                    .put(
                        "items",
                        JSONArray()
                            .put(JSONObject().put("key", "network_tools").put("title", "网络工具").put("glyph", "tools")),
                    ),
            )
        val seedKeys = JSONArray().put("flow_view").put("logs")
        val state = HiddenFeaturesUiState.fromPayload(
            mapOf(
                "title" to "Hidden",
                "reset" to "Show all",
                "sections" to sections.toString(),
                "simpleSeedKeys" to seedKeys.toString(),
                "pageColor" to 0xFF101418.toInt(),
                "textScale" to 1.2,
                "topInset" to 32,
                "listTopPadding" to 104,
                "bottomInset" to 72,
                "fontFamily" to "MyFont",
                "fontPath" to "/fonts/my.ttf",
            ),
        )
        assertEquals("Hidden", state.strings.title)
        assertEquals("Show all", state.strings.reset)
        assertEquals(2, state.sections.size)
        assertEquals("DNS 解析", state.sections[0].title)
        assertEquals(2, state.sections[0].items.size)
        assertEquals("provider_management", state.sections[0].items[0].key)
        assertEquals("解析服务商", state.sections[0].items[0].title)
        assertEquals("upstream", state.sections[0].items[0].glyphName)
        assertEquals("network_tools", state.sections[1].items.single().key)
        assertEquals(setOf("flow_view", "logs"), state.simpleSeedKeys)
        assertEquals(Color(0xFF101418).value, state.colors.page.value)
        assertEquals(1.2f, state.textScale)
        assertEquals(32f, state.topInset)
        assertEquals(104f, state.listTopPadding)
        assertEquals(72f, state.bottomInset)
        assertEquals("MyFont", state.fontFamily)
        assertEquals("/fonts/my.ttf", state.fontPath)
    }

    @Test
    fun missingSnapshotFallsBackToDefaults() {
        val context = RuntimeEnvironment.getApplication()
        val state = HiddenFeaturesUiState.fromPayload(
            payloadOf(HiddenFeaturesActivity.intent(context, null)),
        )
        assertEquals("隐藏功能", state.strings.title)
        assertEquals("恢复全部显示", state.strings.reset)
        assertTrue(state.sections.isEmpty())
        assertEquals(HiddenFeaturesUiState.DEFAULT_SIMPLE_SEED_KEYS, state.simpleSeedKeys)
        assertTrue(state.showBack)
        assertEquals(1f, state.textScale)
        assertNull(state.fontFamily)
    }

    @Test
    fun glyphNamesResolveToTablerCodePoints() {
        assertEquals(0xea75, com.haoze.diting.composeshared.ComposeGlyphs.byName("upstream"))
        assertEquals(0xf000, com.haoze.diting.composeshared.ComposeGlyphs.byName("shuffle"))
        assertEquals(0xf075, com.haoze.diting.composeshared.ComposeGlyphs.byName("memory"))
        assertEquals(0xeb20, com.haoze.diting.composeshared.ComposeGlyphs.byName("settings"))
        assertEquals(0xfc78, com.haoze.diting.composeshared.ComposeGlyphs.byName("cloudSync"))
        assertEquals(0xebca, com.haoze.diting.composeshared.ComposeGlyphs.byName("tools"))
        assertEquals(0xede9, com.haoze.diting.composeshared.ComposeGlyphs.byName("export"))
        assertEquals(0xebb8, com.haoze.diting.composeshared.ComposeGlyphs.byName("broom"))
        assertEquals(0xeb01, com.haoze.diting.composeshared.ComposeGlyphs.byName("palette"))
        assertEquals(0xeac5, com.haoze.diting.composeshared.ComposeGlyphs.byName("unknown"))
    }

    @Test
    fun payloadKeysAndBridgeMatchContract() {
        assertEquals("title", HiddenFeaturesUiState.KEY_TITLE)
        assertEquals("reset", HiddenFeaturesUiState.KEY_RESET)
        assertEquals("sections", HiddenFeaturesUiState.KEY_SECTIONS)
        assertEquals("simpleSeedKeys", HiddenFeaturesUiState.KEY_SIMPLE_SEED_KEYS)
        assertEquals("com.haoze.diting/hidden_features", HiddenFeaturesBridge.CHANNEL)
        assertEquals("open", HiddenFeaturesBridge.METHOD_OPEN)
    }
}
