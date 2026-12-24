package com.haoze.diting.othersettings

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
 * Flutter 下发的界面快照经 Intent extras 传给 [OtherSettingsActivity]。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class OtherSettingsActivityTest {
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
            "title" to "其他设置",
            "pageColor" to 0xFFF7F9FC.toInt(),
            "textScale" to 1.2,
            "showBack" to true,
        )
        val intent = OtherSettingsActivity.intent(context, payload)
        assertEquals(OtherSettingsActivity::class.java.name, intent.component?.className)
        val restored = payloadOf(intent)
        assertEquals("其他设置", restored["title"])
        assertEquals(0xFFF7F9FC.toInt(), restored["pageColor"])
        assertEquals(1.2, restored["textScale"])
        assertEquals(true, restored["showBack"])
    }

    @Test
    fun snapshotRoundTripsThroughUiState() {
        val context = RuntimeEnvironment.getApplication()
        val intent = OtherSettingsActivity.intent(
            context,
            mapOf(
                "title" to "Other settings",
                "pageColor" to 0xFF101418.toInt(),
                "cardColor" to 0xFF1C2026.toInt(),
                "insetColor" to 0xFF262A30.toInt(),
                "onSurface" to 0xFFE3E6EA.toInt(),
                "onSurfaceVariant" to 0xFFC1C6CC.toInt(),
                "textScale" to 1.2,
                "fontFamily" to "MyFount",
                "fontPath" to "/fonts/myfount.ttf",
            ),
        )
        val state = OtherSettingsUiState.fromPayload(payloadOf(intent))
        assertEquals("Other settings", state.strings.title)
        assertEquals(Color(0xFF101418).value, state.pageColor.value)
        assertEquals(1.2f, state.textScale)
        assertEquals("MyFount", state.fontFamily)
        assertEquals("/fonts/myfount.ttf", state.fontPath)
    }

    @Test
    fun missingSnapshotFallsBackToDefaults() {
        val context = RuntimeEnvironment.getApplication()
        val state = OtherSettingsUiState.fromPayload(payloadOf(OtherSettingsActivity.intent(context, null)))
        assertEquals("其他设置", state.strings.title)
        assertTrue(state.textScale == 1f)
    }
}
