package com.haoze.diting.modepages

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.haoze.diting.composeshared.rememberComposeTextStyles
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w450dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ModeSelectScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun state() = ModeSelectUiState.fromPayload(
        mapOf(
            "textScale" to 1.0,
            "topInset" to 24,
            "listTopPadding" to 96,
            "bottomInset" to 0,
            "showBack" to true,
            "modes" to MODES_JSON,
        ),
    )

    @Test
    fun geometryAndSelectionCallbacksMatchFlutter() {
        val selected = mutableListOf<String>()
        var confirmed = 0
        val state = state()
        rule.setContent {
            val styles = rememberComposeTextStyles(null, null)
            ModeSelectScreen(
                state = state,
                currentMode = "normal",
                expandedMode = "normal",
                colors = state.colors,
                styles = styles,
                actions = ModeSelectActions(
                    onBack = {},
                    onSelect = { selected.add(it) },
                    onConfirm = { confirmed += 1 },
                ),
            )
        }
        assertCenterY(60f, rule.onNodeWithText("选择工作模式", useUnmergedTree = true).getUnclippedBoundsInRoot(), "title")
        assertCenterY(133f, rule.onNodeWithText("普通模式", useUnmergedTree = true).getUnclippedBoundsInRoot(), "normal card")
        assertCenterY(448f, rule.onNodeWithText("简洁模式", useUnmergedTree = true).getUnclippedBoundsInRoot(), "express card")
        assertCenterY(548f, rule.onNodeWithText("服务器模式", useUnmergedTree = true).getUnclippedBoundsInRoot(), "server card")
        assertCenterY(634f, rule.onNodeWithText("继续", useUnmergedTree = true).getUnclippedBoundsInRoot(), "continue")

        rule.onNodeWithText("简洁模式").performClick()
        rule.waitForIdle()
        assertEquals(listOf("express"), selected)
        rule.onNodeWithText("继续").performClick()
        rule.waitForIdle()
        assertEquals(1, confirmed)
    }

    private fun assertCenterY(expected: Float, bounds: DpRect, label: String) {
        val center = (bounds.top.value + bounds.bottom.value) / 2
        assertEquals(label, expected, center, 1.5f)
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w450dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ModeOnboardingScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun state() = ModeOnboardingUiState.fromPayload(
        mapOf(
            "textScale" to 1.0,
            "topInset" to 24,
            "listTopPadding" to 96,
            "bottomInset" to 0,
            "showBack" to true,
            "changeable" to "之后还能改",
            "changeableBody" to "设置 → 重新选择工作模式，随时可以切换。切换会先停止当前模式的服务。",
            "sharedRules" to "规则与缓存独立",
            "sharedRulesBody" to "两种模式的规则、缓存与日志各存一份，互不影响；功能上完全一致。",
            "exclusive" to "模式互斥",
            "exclusiveBody" to "同一时刻只有一个模式在运行；离开时会先停掉上一个模式。",
            "permNeeded" to "需要这些权限",
            "permAllLocal" to "全部权限只在本机使用，不会上传任何数据。",
            "ready" to "可以开始了",
            "readyBody" to "下面是三条最常用的上手要点。",
            "next" to "下一步",
            "prev" to "上一步",
            "start" to "开始使用",
            "skip" to "跳过引导",
            "modes" to MODES_JSON,
        ),
    )

    @Test
    fun stepGeometryAndPagerFlowMatchFlutter() {
        var finished = 0
        var skipped = 0
        val state = state()
        rule.setContent {
            val styles = rememberComposeTextStyles(null, null)
            ModeOnboardingScreen(
                state = state,
                modeKey = "normal",
                permissionStates = emptyMap(),
                colors = state.colors,
                styles = styles,
                actions = ModeOnboardingActions(
                    onBack = {},
                    onSkip = { skipped += 1 },
                    onFinish = { finished += 1 },
                    onRequestPermission = {},
                ),
            )
        }
        assertCenterY(60f, rule.onNodeWithText("引导", useUnmergedTree = true).getUnclippedBoundsInRoot(), "title")
        assertCenterY(404.5f, rule.onNodeWithText("之后还能改", useUnmergedTree = true).getUnclippedBoundsInRoot(), "tip1 title")
        assertCenterY(498.5f, rule.onNodeWithText("规则与缓存独立", useUnmergedTree = true).getUnclippedBoundsInRoot(), "tip2 title")
        assertCenterY(591.5f, rule.onNodeWithText("模式互斥", useUnmergedTree = true).getUnclippedBoundsInRoot(), "tip3 title")
        assertCenterY(761.5f, rule.onNodeWithText("下一步", useUnmergedTree = true).getUnclippedBoundsInRoot(), "next button")

        rule.onNodeWithText("下一步").performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        rule.onNodeWithText("需要这些权限").assertExists()

        rule.onNodeWithText("下一步").performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        rule.onNodeWithText("可以开始了").assertExists()

        rule.onNodeWithText("开始使用").performClick()
        rule.waitForIdle()
        assertEquals(1, finished)
        assertEquals(0, skipped)
    }

    private fun assertCenterY(expected: Float, bounds: DpRect, label: String) {
        val center = (bounds.top.value + bounds.bottom.value) / 2
        assertEquals(label, expected, center, 1.5f)
    }
}

private val MODES_JSON = """
[
  {
    "key": "normal",
    "title": "普通模式",
    "badge": "推荐",
    "summary": "全隧道接管全部流量，规则、HTTPS 检查、分应用管控与流量统计齐全",
    "glyph": "stack2",
    "features": [
      {"glyph":"shieldLock","title":"全隧道接管","detail":"Rust 引擎接管全部流量，可按应用分流"},
      {"glyph":"listDetails","title":"全功能规则","detail":"黑白名单、覆写、HTTPS 检查全部可用"},
      {"glyph":"rosetteDiscountCheck","title":"可选 HTTPS 检查","detail":"需要安装并信任本地 CA 证书"},
      {"glyph":"chartPie","title":"应用流量统计","detail":"按应用记录上下行与查询数"}
    ],
    "chosenTitle": "你选择了普通模式",
    "tips": ["点首页的大圆钮启动服务，第一次会弹出系统 VPN 授权。","黑名单 / 白名单在「功能中心 → 规则与订阅」里维护。","首页句子和透明度都能在设置里改。"],
    "vpnBody": "建立本地隧道接管流量；拒绝则无法启动",
    "hasVpn": true
  },
  {
    "key": "express",
    "title": "简洁模式",
    "badge": "简洁",
    "summary": "只过滤 DNS 查询，其余流量直连；规则与日志独立存放，功能中心默认更精简",
    "glyph": "bolt",
    "features": [
      {"glyph":"bolt","title":"纯 DNS 过滤","detail":"只接管 DNS 查询，其余流量直连，不做全隧道转发"},
      {"glyph":"arrowsSplit","title":"独立数据存储","detail":"规则、缓存、日志与偏好单独保存，与普通模式互不影响"},
      {"glyph":"cpu2","title":"默认更精简的功能中心","detail":"流量、连接、HTTPS 检查与出站代理等依赖隧道的入口直接移除"}
    ],
    "chosenTitle": "你选择了简洁模式",
    "tips": ["只接管 DNS 查询，其余流量直连。","规则、缓存与日志独立存放。","功能中心默认更精简。"],
    "vpnBody": "建立仅接管 DNS 的本地通道；拒绝则无法启动",
    "hasVpn": true
  },
  {
    "key": "server",
    "title": "服务器模式",
    "badge": "服务器",
    "summary": "应用内 DNS 内核，为局域网提供过滤、缓存与查询日志",
    "glyph": "server2",
    "features": [
      {"glyph":"server2","title":"局域网 DNS 服务","detail":"应用内 DNS 内核监听 53 或 1053，为局域网设备提供解析"},
      {"glyph":"wifi","title":"多设备共享","detail":"手机、电脑和智能设备共用同一套过滤与缓存"},
      {"glyph":"listDetails","title":"规则与缓存","detail":"支持 AdGuard 规则订阅、自定义规则和 DNS 缓存"},
      {"glyph":"logs","title":"查询日志","detail":"记录局域网设备的查询日志"}
    ],
    "chosenTitle": "你选择了服务器模式",
    "tips": ["为局域网提供 DNS 过滤与缓存。","可在设置里查看服务地址。","离开时会先停掉上一个模式。"],
    "vpnBody": "",
    "hasVpn": false
  }
]
""".trimIndent()
