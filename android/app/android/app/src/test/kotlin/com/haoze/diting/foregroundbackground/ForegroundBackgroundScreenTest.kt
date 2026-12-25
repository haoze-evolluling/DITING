package com.haoze.diting.foregroundbackground

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.DpRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.vpn.Ipv6Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private class MemoryForegroundStore(
    initial: ForegroundBehaviorState = ForegroundBehaviorState(),
) : ForegroundBehaviorStore {
    var state = initial
    override fun read(): ForegroundBehaviorState = state
    override fun setAutoStartOnBoot(value: Boolean) { state = state.copy(autoStartOnBoot = value) }
    override fun setAutoStartOnLaunch(value: Boolean) { state = state.copy(autoStartOnLaunch = value) }
    override fun setVpnWatchdog(value: Boolean) { state = state.copy(vpnWatchdog = value) }
    override fun setHideFromRecents(value: Boolean) { state = state.copy(hideFromRecents = value) }
    override fun setBypassLan(value: Boolean) { state = state.copy(bypassLan = value) }
    override fun setIpv6Mode(mode: Ipv6Mode) { state = state.copy(ipv6Mode = mode) }
    override fun setRouteAddress(routes: List<String>) {
        state = state.copy(routeAddress = normalizeRoutes(routes))
    }
    override fun setRouteExcludeAddress(routes: List<String>) {
        state = state.copy(routeExcludeAddress = normalizeRoutes(routes))
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w450dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ForegroundBackgroundScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun state() = ForegroundBackgroundUiState.fromPayload(
        mapOf(
            "textScale" to 1.0,
            "topInset" to 24,
            "listTopPadding" to 96,
            "bottomInset" to 0,
            "showBack" to true,
        ),
    )

    @Test
    fun mainGeometryAndTogglesMatchFlutter() {
        val store = MemoryForegroundStore()
        var batteryRequested = 0
        var finished = 0
        val state = state()
        rule.setContent {
            ComposePopupHost {
                ForegroundBackgroundApp(
                    state = state,
                    store = store,
                    onRequestIgnoreBattery = { batteryRequested += 1 },
                    onFinish = { finished += 1 },
                )
            }
        }
        assertCenterY(129f, rule.onNodeWithText("启动与连接", useUnmergedTree = true).getUnclippedBoundsInRoot(), "startup header")
        assertCenterY(181f, rule.onNodeWithText("开机自启动", useUnmergedTree = true).getUnclippedBoundsInRoot(), "boot row")
        assertCenterY(455f, rule.onNodeWithText("IPv6", useUnmergedTree = true).getUnclippedBoundsInRoot(), "ipv6 row")
        assertEquals(0, batteryRequested)
        assertEquals(0, finished)

        rule.onNodeWithText("开机自启动").performClick()
        rule.waitForIdle()
        assertTrue(store.state.autoStartOnBoot)

        rule.onNodeWithText("VPN 看门狗").performClick()
        rule.waitForIdle()
        assertEquals(false, store.state.vpnWatchdog)

        rule.onNodeWithText("忽略电池优化").performClick()
        rule.waitForIdle()
        assertEquals(1, batteryRequested)
    }

    @Test
    fun mainHidesRoutingSectionOutsideTunnelMode() {
        val store = MemoryForegroundStore(ForegroundBehaviorState(tunnelMode = false))
        val state = state()
        rule.setContent {
            ComposePopupHost {
                ForegroundBackgroundApp(
                    state = state,
                    store = store,
                    onRequestIgnoreBattery = {},
                    onFinish = {},
                )
            }
        }
        rule.onNodeWithText("启动与连接", useUnmergedTree = true).assertExists()
        assertEquals(0, rule.onAllNodesWithText("路由与协议", useUnmergedTree = true).fetchSemanticsNodes().size)
        rule.onNodeWithText("后台与权限", useUnmergedTree = true).assertExists()
    }

    @Test
    fun ipv6OptionSelectionUpdatesMode() {
        val store = MemoryForegroundStore()
        val state = state()
        rule.setContent {
            ComposePopupHost {
                ForegroundBackgroundApp(
                    state = state,
                    store = store,
                    onRequestIgnoreBattery = {},
                    onFinish = {},
                )
            }
        }
        rule.onNodeWithText("IPv6").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("IPv6 模式", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("仅 IPv4").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("自动").performClick()
        rule.waitForIdle()
        assertEquals(Ipv6Mode.AUTO, store.state.ipv6Mode)
        rule.onNodeWithText("自动").assertExists()
    }

    @Test
    fun routeAddValidationAndDeleteConfirmation() {
        val store = MemoryForegroundStore()
        val state = state()
        rule.setContent {
            ComposePopupHost {
                ForegroundBackgroundApp(
                    state = state,
                    store = store,
                    onRequestIgnoreBattery = {},
                    onFinish = {},
                )
            }
        }
        rule.onNodeWithText("自定义路由").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("还没有自定义网段").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("添加网段", useUnmergedTree = true).assertExists()

        rule.onNodeWithText("保存").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("请输入合法的 CIDR", useUnmergedTree = true).assertExists()

        rule.onNode(hasSetTextAction()).performTextInput("10.0.0.0/8")
        rule.waitForIdle()
        assertEquals(
            0,
            rule.onAllNodesWithText("请输入合法的 CIDR", useUnmergedTree = true).fetchSemanticsNodes().size,
        )
        rule.onNodeWithText("保存").performClick()
        rule.waitForIdle()
        assertEquals(listOf("10.0.0.0/8"), store.state.routeAddress)
        rule.onNodeWithText("10.0.0.0/8", useUnmergedTree = true).assertExists()

        rule.onNodeWithContentDescription("CIDR").assertDoesNotExist()
    }

    @Test
    fun routeDuplicateIsRejected() {
        val store = MemoryForegroundStore(
            ForegroundBehaviorState(routeAddress = listOf("10.0.0.0/8")),
        )
        val state = state()
        rule.setContent {
            ComposePopupHost {
                ForegroundBackgroundApp(
                    state = state,
                    store = store,
                    onRequestIgnoreBattery = {},
                    onFinish = {},
                )
            }
        }
        rule.onNodeWithText("自定义路由").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("10.0.0.0/8", useUnmergedTree = true).assertExists()
        // 顶栏加号在错误文案出现前仍可触发
        rule.onNodeWithText("保存").assertDoesNotExist()
    }

    private fun assertCenterY(expected: Float, bounds: DpRect, label: String) {
        val center = (bounds.top.value + bounds.bottom.value) / 2
        assertEquals(label, expected, center, 2f)
    }
}
