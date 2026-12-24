package com.haoze.diting.httpsinspection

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
 * Flutter 下发的 HTTPS 检查界面快照、Intent extras 与本地化模板。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class HttpsInspectionActivityTest {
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
            "title" to "HTTPS 检查",
            "pageColor" to 0xFFF7F9FC.toInt(),
            "textScale" to 1.2,
            "showBack" to true,
            "initialScreen" to "ca",
        )
        val intent = HttpsInspectionActivity.intent(context, payload)
        assertEquals(HttpsInspectionActivity::class.java.name, intent.component?.className)
        val restored = payloadOf(intent)
        assertEquals("HTTPS 检查", restored["title"])
        assertEquals(0xFFF7F9FC.toInt(), restored["pageColor"])
        assertEquals(1.2, restored["textScale"])
        assertEquals(true, restored["showBack"])
        assertEquals("ca", restored["initialScreen"])
    }

    @Test
    fun snapshotRoundTripsThroughUiStateAndStrings() {
        val context = RuntimeEnvironment.getApplication()
        val intent = HttpsInspectionActivity.intent(
            context,
            mapOf(
                "title" to "HTTPS inspection",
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
                "fontFamily" to "MyFont",
                "fontPath" to "/fonts/myfont.ttf",
                "initialScreen" to "hostScope",
                "groupStatus" to "Status",
                "caRequiredBody" to "problem={problem}",
                "selectedApps" to "{count} apps",
                "appsCount" to "{selected}/{visible}",
            ),
        )
        val state = HttpsInspectionUiState.fromPayload(payloadOf(intent))
        assertEquals("HTTPS inspection", state.strings.title)
        assertEquals("Status", state.strings.groupStatus)
        assertEquals("hostScope", state.initialScreen)
        assertEquals(Color(0xFF101418).value, state.colors.page.value)
        assertEquals(Color(0xFF1C2026).value, state.colors.card.value)
        assertEquals(Color(0xFF4C8DFF).value, state.colors.primary.value)
        assertEquals(1.2f, state.textScale)
        assertEquals(32f, state.topInset)
        assertEquals(104f, state.listTopPadding)
        assertEquals(72f, state.bottomInset)
        assertEquals("MyFont", state.fontFamily)
        assertEquals("/fonts/myfont.ttf", state.fontPath)
        assertEquals("problem=证书已就绪", state.strings.caRequiredBody("证书已就绪"))
        assertEquals("3 apps", state.strings.selectedApps(3))
        assertEquals("2/5", state.strings.appsCount(2, 5))
        assertEquals("检查域名范围（4）", state.strings.hostScopeTitle(4))
        assertEquals("HTTPS 绕过规则（2）", state.strings.bypassTitle(2))
        assertEquals("2 条规则", state.strings.ruleCount(2))
        assertEquals("引擎已接受 2 条规则", state.strings.hostScopeAccepted(2))
        assertEquals("3 条规则无法解析：bad", state.strings.hostScopeRejected(3, "bad"))
        assertEquals("主机范围未能下发：timeout", state.strings.hostScopeApplyFailed("timeout"))
        assertEquals("证书文件保存失败（disk）。", state.strings.caSaveFailed("disk"))
        assertEquals("已启用 URL 规则", state.strings.advancedSummary("URL 规则"))
    }

    @Test
    fun missingSnapshotFallsBackToDefaults() {
        val context = RuntimeEnvironment.getApplication()
        val state = HttpsInspectionUiState.fromPayload(
            payloadOf(HttpsInspectionActivity.intent(context, null)),
        )
        val defaults = HttpsInspectionUiState.Strings()
        assertEquals("HTTPS 检查", state.strings.title)
        assertEquals("main", state.initialScreen)
        assertTrue(state.textScale == 1f)
        assertTrue(state.showBack)
        assertEquals("添加", defaults.hostScopeAdd)
        assertEquals("该规则已存在", defaults.hostScopeDuplicate)
        assertEquals("已选择 2 个应用（可见 3）", defaults.appsCount(2, 3))
        assertEquals("HTTPS 绕过规则（0）", defaults.bypassTitle(0))
    }

    @Test
    fun payloadKeysMatchTheComposeContract() {
        assertEquals("initialScreen", HttpsInspectionUiState.KEY_INITIAL_SCREEN)
        assertEquals("title", HttpsInspectionUiState.KEY_TITLE)
        assertEquals("caRequiredBody", HttpsInspectionUiState.KEY_CA_REQUIRED_BODY)
        assertEquals("hostScopeAdd", HttpsInspectionUiState.KEY_HOST_SCOPE_ADD)
        assertEquals("appsCount", HttpsInspectionUiState.KEY_APPS_COUNT)
        assertEquals("com.haoze.diting/https_inspection_page", HttpsInspectionBridge.CHANNEL)
        assertEquals("open", HttpsInspectionBridge.METHOD_OPEN)
    }
}
