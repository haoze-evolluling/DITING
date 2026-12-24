package com.haoze.diting.networkpages

import android.content.Intent
import androidx.compose.ui.graphics.Color
import com.haoze.diting.composeshared.ComposePageChrome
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
class NetworkPagesActivityTest {
    private fun payloadOf(intent: Intent): Map<String, Any?> {
        val extras = intent.extras ?: return emptyMap()
        val payload = HashMap<String, Any?>(extras.size())
        for (key in extras.keySet()) payload[key] = extras.get(key)
        return payload
    }

    @Test
    fun intentsCarrySnapshotToEachActivity() {
        val context = RuntimeEnvironment.getApplication()
        val payload = mapOf(
            "title" to "连接监控",
            "pageColor" to 0xFFF7F9FC.toInt(),
            "textScale" to 1.2,
            "showBack" to true,
        )
        val intents = listOf(
            ConnectionRateLimitActivity.intent(context, payload) to ConnectionRateLimitActivity::class.java,
            PrivacySuiteActivity.intent(context, payload) to PrivacySuiteActivity::class.java,
            ConnectionMonitorActivity.intent(context, payload) to ConnectionMonitorActivity::class.java,
        )
        for ((intent, clazz) in intents) {
            assertEquals(clazz.name, intent.component?.className)
            val restored = payloadOf(intent)
            assertEquals("连接监控", restored["title"])
            assertEquals(0xFFF7F9FC.toInt(), restored["pageColor"])
            assertEquals(1.2, restored["textScale"])
            assertEquals(true, restored["showBack"])
        }
    }

    @Test
    fun rateLimitStateParsesPayloadAndPresets() {
        val payload = mapOf(
            "title" to "Rate limit",
            "sectionSwitch" to "Switch",
            "sectionParameters" to "Params",
            "enable" to "Enable",
            "rate" to "Rate",
            "burst" to "Burst",
            "notifRunningModeTemplate" to "Run [{mode}] {count}",
            "presetProviders" to """[{"id":"p1","name":"Ali","protocol":"DOH","url":"https://a","host":"","port":853}]""",
            "presetBootstrap" to """[{"id":"b1","name":"Ali","ip":"1.1.1.1"}]""",
            "pageColor" to 0xFF101418.toInt(),
            "textScale" to 1.2,
            "topInset" to 32,
            "listTopPadding" to 104,
            "bottomInset" to 72,
            "fontFamily" to "MyFont",
            "fontPath" to "/fonts/my.ttf",
        )
        val state = ConnectionRateLimitUiState.fromPayload(payload)
        assertEquals("Rate limit", state.strings.title)
        assertEquals("Params", state.strings.sectionParameters)
        assertEquals("Run [{mode}] {count}", state.strings.notifRunningModeTemplate)
        assertEquals(Color(0xFF101418).value, state.colors.page.value)
        assertEquals(1.2f, state.textScale)
        assertEquals(32f, state.topInset)
        assertEquals(104f, state.listTopPadding)
        assertEquals(72f, state.bottomInset)
        assertEquals("MyFont", state.fontFamily)
        assertEquals("/fonts/my.ttf", state.fontPath)
        assertEquals("p1", state.presetProviders.single().id)
        assertEquals("DOH", state.presetProviders.single().protocol)
        assertEquals("b1", state.presetBootstrap.single().id)
    }

    @Test
    fun privacyAndMonitorStatesParseStrings() {
        val privacy = PrivacySuiteUiState.fromPayload(
            mapOf(
                "title" to "Privacy",
                "section" to "DNS",
                "blockHttpsSvcb" to "Block",
                "rebinding" to "Rebind",
            ),
        )
        assertEquals("Privacy", privacy.strings.title)
        assertEquals("DNS", privacy.strings.section)
        assertEquals("Block", privacy.strings.blockHttpsSvcb)
        assertEquals("Rebind", privacy.strings.rebinding)

        val monitor = ConnectionMonitorUiState.fromPayload(
            mapOf(
                "title" to "Monitor",
                "liveTab" to "Live",
                "insightsTab" to "Insights",
                "statTemplate" to "{connections}/{blocked}/{bytes}",
                "statusFailed" to "Blocked",
            ),
        )
        assertEquals("Monitor", monitor.strings.title)
        assertEquals("Insights", monitor.strings.insightsTab)
        assertEquals("3/1/1.0KB", monitor.strings.stat(3, 1, "1.0KB"))
        assertEquals("Blocked", monitor.strings.statusFailed)
    }

    @Test
    fun missingSnapshotFallsBackToDefaults() {
        val context = RuntimeEnvironment.getApplication()
        val rate = ConnectionRateLimitUiState.fromPayload(
            payloadOf(ConnectionRateLimitActivity.intent(context, null)),
        )
        assertEquals("连接限速", rate.strings.title)
        assertTrue(rate.textScale == 1f)
        assertTrue(rate.showBack)
        assertTrue(rate.presetProviders.isEmpty())

        val privacy = PrivacySuiteUiState.fromPayload(
            payloadOf(PrivacySuiteActivity.intent(context, null)),
        )
        assertEquals("隐私保护", privacy.strings.title)
        assertTrue(privacy.showBack)

        val monitor = ConnectionMonitorUiState.fromPayload(
            payloadOf(ConnectionMonitorActivity.intent(context, null)),
        )
        assertEquals("连接监控", monitor.strings.title)
        assertEquals("{connections} 连接 · {blocked} 拦截 · {bytes}", monitor.strings.statTemplate)
    }

    @Test
    fun chromeDefaultsMatchFlutterContract() {
        val chrome = ComposePageChrome.fromPayload(null)
        assertNull(chrome.fontFamily)
        assertNull(chrome.fontPath)
        assertTrue(chrome.showBack)
        assertEquals(1f, chrome.textScale)
        assertEquals(72f, chrome.listTopPadding)
        assertEquals(16f, chrome.bottomInset)
    }

    @Test
    fun payloadKeysAndBridgeMatchContract() {
        assertEquals("title", PrivacySuiteUiState.KEY_TITLE)
        assertEquals("blockHttpsSvcb", PrivacySuiteUiState.KEY_BLOCK_HTTPS_SVCB)
        assertEquals("rebinding", PrivacySuiteUiState.KEY_REBINDING)
        assertEquals("sectionSwitch", ConnectionRateLimitUiState.KEY_SECTION_SWITCH)
        assertEquals("sectionParameters", ConnectionRateLimitUiState.KEY_SECTION_PARAMETERS)
        assertEquals("presetProviders", ConnectionRateLimitUiState.KEY_PRESET_PROVIDERS)
        assertEquals("presetBootstrap", ConnectionRateLimitUiState.KEY_PRESET_BOOTSTRAP)
        assertEquals("notifRunningModeTemplate", ConnectionRateLimitUiState.KEY_NOTIF_RUNNING_MODE_TEMPLATE)
        assertEquals("statTemplate", ConnectionMonitorUiState.KEY_STAT_TEMPLATE)
        assertEquals("statusFailed", ConnectionMonitorUiState.KEY_STATUS_FAILED)
        assertEquals("com.haoze.diting/network_pages", NetworkPagesBridge.CHANNEL)
        assertEquals("openRateLimit", NetworkPagesBridge.METHOD_OPEN_RATE_LIMIT)
        assertEquals("openPrivacy", NetworkPagesBridge.METHOD_OPEN_PRIVACY)
        assertEquals("openConnectionMonitor", NetworkPagesBridge.METHOD_OPEN_MONITOR)
    }
}
