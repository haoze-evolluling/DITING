package com.haoze.diting.networkpages

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.rememberComposeTextStyles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w400dp-h900dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NetworkPagesInteractionsTest {
    @get:Rule val rule = createComposeRule()

    private fun chrome() = ComposePageChrome.fromPayload(
        mapOf(
            "topInset" to 24f,
            "listTopPadding" to 96f,
            "bottomInset" to 16f,
            "showBack" to true,
        ),
    )

    @Test
    fun privacySwitchTogglesReportChange() {
        var block: Boolean? = null
        val state = PrivacySuiteUiState.default().copy(chrome = chrome())
        rule.setContent {
            PrivacySuiteScreen(
                state = state,
                settings = PrivacySettings(),
                colors = state.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = PrivacySuiteActions(
                    onBack = {},
                    onBlockHttpsSvcbChange = { block = it },
                    onRebindingChange = {},
                ),
            )
        }
        // 开关轨道位于第一行右侧：内容右边缘 384 - 16 - 4 - 52/2 = 338。
        rule.onRoot().performTouchInput { click(Offset(338f, 181f)) }
        assertEquals(true, block)
    }

    @Test
    fun rateLimitStepperRespectsEnabledAndBounds() {
        var rate: Int? = null
        val state = ConnectionRateLimitUiState.default().copy(chrome = chrome())
        rule.setContent {
            ConnectionRateLimitScreen(
                state = state,
                settings = RateLimitSettings(enabled = true, rate = 50, burst = 100),
                colors = state.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = ConnectionRateLimitActions(
                    onBack = {},
                    onEnabledChange = {},
                    onRateChange = { rate = it },
                    onBurstChange = {},
                ),
            )
        }
        rule.onNodeWithContentDescription("每秒请求数 +").performClick()
        assertEquals(55, rate)
        rate = null
        rule.onNodeWithContentDescription("每秒请求数 −").performClick()
        assertEquals(45, rate)
    }

    @Test
    fun rateLimitStepperDisabledDoesNotChange() {
        var rate: Int? = null
        val state = ConnectionRateLimitUiState.default().copy(chrome = chrome())
        rule.setContent {
            ConnectionRateLimitScreen(
                state = state,
                settings = RateLimitSettings(enabled = false, rate = 5, burst = 100),
                colors = state.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = ConnectionRateLimitActions(
                    onBack = {},
                    onEnabledChange = {},
                    onRateChange = { rate = it },
                    onBurstChange = {},
                ),
            )
        }
        rule.onNodeWithContentDescription("每秒请求数 −").performClick()
        rule.onNodeWithContentDescription("每秒请求数 +").performClick()
        assertNull(rate)
    }

    @Test
    fun segmentedControlSwitchesToInsightsTab() {
        val state = ConnectionMonitorUiState.default().copy(chrome = chrome())
        val rows = listOf(
            FlowRow(
                protocol = "tcp",
                srcIp = "10.0.0.2",
                srcPort = 40000,
                dstIp = "1.1.1.1",
                dstPort = 443,
                uid = 9,
                packageName = "com.example",
                domain = "example.com",
                upBytes = 0,
                downBytes = 1024,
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
        rule.onNodeWithText("example.com").assertExists()
        rule.onNodeWithText("应用洞察").performClick()
        rule.onNodeWithText("应用报告卡").assertExists()
        rule.onAllNodesWithText("1 连接 · 0 拦截 · 1.0KB").assertCountEquals(2)
    }

    @Test
    fun monitorRefreshButtonCallsAction() {
        var refreshed = false
        val state = ConnectionMonitorUiState.default().copy(chrome = chrome())
        rule.setContent {
            ConnectionMonitorScreen(
                state = state,
                view = FlowViewState(),
                colors = state.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = ConnectionMonitorActions({}, { refreshed = true }),
            )
        }
        // 顶栏右侧按钮中心：400 - 16 - 22 = 362，垂直 24 + 36 = 60。
        rule.onRoot().performTouchInput { click(Offset(362f, 60f)) }
        assertEquals(true, refreshed)
    }

    @Test
    fun backButtonsReportBack() {
        var back = false
        val state = PrivacySuiteUiState.default().copy(chrome = chrome())
        rule.setContent {
            PrivacySuiteScreen(
                state = state,
                settings = PrivacySettings(),
                colors = state.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = PrivacySuiteActions({ back = true }, {}, {}),
            )
        }
        rule.onRoot().performTouchInput { click(Offset(38f, 60f)) }
        assertEquals(true, back)
    }
}
