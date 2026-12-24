package com.haoze.diting.outboundproxy

import android.content.Intent
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Flutter 下发的界面快照经 Intent extras 传给 [OutboundProxyActivity]。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class OutboundProxyActivityTest {
    private fun payloadOf(intent: Intent): Map<String, Any?> {
        val extras = intent.extras ?: return emptyMap()
        val payload = HashMap<String, Any?>(extras.size())
        for (key in extras.keySet()) {
            payload[key] = extras.get(key)
        }
        return payload
    }

    @Test
    fun intentCarriesTheSnapshotToTheActivity() {
        val context = RuntimeEnvironment.getApplication()
        val payload = mapOf(
            "title" to "出站代理",
            "pageColor" to 0xFFF7F9FC.toInt(),
            "textScale" to 1.2,
            "showBack" to true,
        )
        val intent = OutboundProxyActivity.intent(context, payload)
        assertEquals(OutboundProxyActivity::class.java.name, intent.component?.className)
        val restored = payloadOf(intent)
        assertEquals("出站代理", restored["title"])
        assertEquals(0xFFF7F9FC.toInt(), restored["pageColor"])
        assertEquals(1.2, restored["textScale"])
        assertEquals(true, restored["showBack"])
    }

    @Test
    fun snapshotRoundTripsThroughUiState() {
        val context = RuntimeEnvironment.getApplication()
        val intent = OutboundProxyActivity.intent(
            context,
            mapOf(
                "title" to "Outbound proxy",
                "enable" to "Enable proxy",
                "pageColor" to 0xFF101418.toInt(),
                "cardColor" to 0xFF1C2026.toInt(),
                "insetColor" to 0xFF262A30.toInt(),
                "onSurface" to 0xFFE3E6EA.toInt(),
                "onSurfaceVariant" to 0xFFC1C6CC.toInt(),
                "primary" to 0xFF4C8DFF.toInt(),
                "textScale" to 1.2,
                "topInset" to 32,
                "listTopPadding" to 104,
                "bottomInset" to 72,
                "fontFamily" to "MyFount",
                "fontPath" to "/fonts/myfount.ttf",
                "excludedPackages" to "com.a\ncom.b",
            ),
        )
        val state = OutboundProxyUiState.fromPayload(payloadOf(intent))
        assertEquals("Outbound proxy", state.strings.title)
        assertEquals("Enable proxy", state.strings.enable)
        assertEquals(Color(0xFF101418).value, state.colors.page.value)
        assertEquals(Color(0xFF1C2026).value, state.colors.card.value)
        assertEquals(Color(0xFF4C8DFF).value, state.colors.primary.value)
        assertEquals(1.2f, state.textScale)
        assertEquals(32f, state.topInset)
        assertEquals(104f, state.listTopPadding)
        assertEquals(72f, state.bottomInset)
        assertEquals("MyFount", state.fontFamily)
        assertEquals("/fonts/myfount.ttf", state.fontPath)
        assertEquals(listOf("com.a", "com.b"), state.excludedPackages)
    }

    @Test
    fun missingSnapshotFallsBackToDefaults() {
        val context = RuntimeEnvironment.getApplication()
        val state = OutboundProxyUiState.fromPayload(
            payloadOf(OutboundProxyActivity.intent(context, null)),
        )
        assertEquals("出站代理", state.strings.title)
        assertTrue(state.textScale == 1f)
        assertTrue(state.showBack)
        assertTrue(state.excludedPackages.isEmpty())
    }

    @Test
    fun payloadKeysMatchTheComposeContract() {
        assertEquals("title", OutboundProxyUiState.KEY_TITLE)
        assertEquals("resetMenu", OutboundProxyUiState.KEY_RESET_MENU)
        assertEquals("targetsCount", OutboundProxyUiState.KEY_TARGETS_COUNT)
        assertEquals("targetsTitle", OutboundProxyUiState.KEY_TARGETS_TITLE)
        assertEquals("pageColor", OutboundProxyUiState.KEY_PAGE_COLOR)
        assertEquals("blockColor", OutboundProxyUiState.KEY_BLOCK_COLOR)
        assertEquals("floatingColor", OutboundProxyUiState.KEY_FLOATING_COLOR)
        assertEquals("brightnessDark", OutboundProxyUiState.KEY_BRIGHTNESS_DARK)
        assertEquals("excludedPackages", OutboundProxyUiState.KEY_EXCLUDED_PACKAGES)
        assertEquals("com.haoze.diting/outbound_proxy", com.haoze.diting.proxy.OutboundProxyBridge.CHANNEL)
        assertEquals("open", com.haoze.diting.proxy.OutboundProxyBridge.METHOD_OPEN)
    }
}
