package com.haoze.diting.networkpages

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.rememberComposeTextStyles
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 与 Flutter 页面（400x900、状态栏 24、字号缩放 1）的布局公式对照。 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w400dp-h900dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NetworkPagesGeometryTest {
    @get:Rule val rule = createComposeRule()

    private fun chrome(textScale: Float = 1f) = ComposePageChrome.fromPayload(
        mapOf(
            "topInset" to 24f,
            "listTopPadding" to 96f,
            "bottomInset" to 16f,
            "showBack" to true,
            "textScale" to textScale,
        ),
    )

    private fun privacyState(textScale: Float = 1f) = PrivacySuiteUiState.default().copy(
        chrome = chrome(textScale),
    )

    private fun rateState(textScale: Float = 1f) = ConnectionRateLimitUiState.default().copy(
        chrome = chrome(textScale),
    )

    private fun monitorState(textScale: Float = 1f) = ConnectionMonitorUiState.default().copy(
        chrome = chrome(textScale),
    )

    private fun bounds(text: String) =
        rule.onNodeWithText(text = text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun assertDp(expected: Float, actual: Float, label: String, tolerance: Float = 0.05f) {
        assertEquals(label, expected, actual, tolerance)
    }

    private fun assertText(text: String, left: Float, centerY: Float, label: String) {
        val rect = bounds(text)
        assertDp(left, rect.left.value, "$label left")
        assertDp(centerY, (rect.top.value + rect.bottom.value) / 2, "$label center", tolerance = 2f)
    }

    @Test
    fun privacyPageGeometryMatchesFlutter() {
        val state = privacyState()
        rule.setContent {
            PrivacySuiteScreen(
                state = state,
                settings = PrivacySettings(),
                colors = state.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = PrivacySuiteActions({}, {}, {}),
            )
        }
        assertText("隐私保护", 76f, 60f, "title")
        assertText("DNS 隐私", 26f, 129f, "section label")
        assertText("阻断 HTTPS / SVCB 记录", 72f, 181f, "first row title")
        assertText("DNS 重绑定保护", 72f, 237f, "second row title")
    }

    @Test
    fun rateLimitPageGeometryMatchesFlutter() {
        val state = rateState()
        rule.setContent {
            ConnectionRateLimitScreen(
                state = state,
                settings = RateLimitSettings(enabled = false, rate = 50, burst = 100),
                colors = state.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = ConnectionRateLimitActions({}, {}, {}, {}),
            )
        }
        assertText("连接限速", 76f, 60f, "title")
        assertText("限速开关", 26f, 129f, "switch section label")
        assertText("启用连接限速", 72f, 181f, "enable row title")
        assertText("速率与突发", 26f, 242f, "parameters section label")
        assertText("每秒请求数", 72f, 294f, "rate row title")
        assertText("突发上限", 72f, 350f, "burst row title")
        // 右侧步进器：48dp 按钮 + 数值 + 48dp 按钮，右端与卡片内容区对齐。
        // 加号按钮固定在内容区右缘（384 - 16 = 368）左侧 48dp，数值右缘为 320。
        val rate = bounds("50")
        assertDp(320f, rate.right.value, "rate value right", tolerance = 2f)
        val burst = bounds("100")
        assertDp(320f, burst.right.value, "burst value right", tolerance = 2f)
    }

    @Test
    fun monitorEmptyGeometryMatchesFlutter() {
        val state = monitorState()
        rule.setContent {
            ConnectionMonitorScreen(
                state = state,
                view = FlowViewState(),
                colors = state.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = ConnectionMonitorActions({}, {}),
            )
        }
        assertText("连接监控", 76f, 60f, "title")
        val live = bounds("实时连接")
        assertDp(132f, (live.top.value + live.bottom.value) / 2, "live label center", tolerance = 2f)
        val insights = bounds("应用洞察")
        assertDp(132f, (insights.top.value + insights.bottom.value) / 2, "insights label center", tolerance = 2f)
    }

    @Test
    fun monitorLiveRowsGeometryMatchesFlutter() {
        val state = monitorState()
        val rows = listOf(
            FlowRow(
                protocol = "tcp",
                srcIp = "10.0.0.2",
                srcPort = 40000,
                dstIp = "198.18.1.21",
                dstPort = 443,
                uid = 9,
                packageName = "com.example",
                domain = "",
                upBytes = 0,
                downBytes = 0,
                status = "active",
                firstSeenMs = 1,
                lastSeenMs = 2,
                seq = 1,
            ),
        )
        rule.setContent {
            ConnectionMonitorScreen(
                state = state,
                view = FlowViewState(rows.associateBy { it.key }, 1),
                colors = state.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = ConnectionMonitorActions({}, {}),
            )
        }
        // 96 + 14 + 44 + 4 + 8 = 166 起为滚动内容；分组标题 57 高，首行 60 高。
        assertText("com.example", 26f, 199f, "group header")
        assertText("198.18.1.21", 72f, 244f, "row title")
        assertText("TCP 198.18.1.21:443 · ↑0B ↓0B", 72f, 264f, "row subtitle")
        assertText("活跃", 344f, 253f, "row status")
    }

    @Test
    fun scaledTextGeometryMatchesFlutter() {
        val state = privacyState(textScale = 1.4f)
        rule.setContent {
            PrivacySuiteScreen(
                state = state,
                settings = PrivacySettings(),
                colors = state.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = PrivacySuiteActions({}, {}, {}),
            )
        }
        assertText("隐私保护", 76f, 60f, "scaled title")
        assertText("DNS 隐私", 26f, 132.5f, "scaled section label")
        // 双行/单行行高与 Flutter 的 listRowExtent 一致。
        assertText("阻断 HTTPS / SVCB 记录", 72f, 184.5f, "scaled first row")
    }
}
