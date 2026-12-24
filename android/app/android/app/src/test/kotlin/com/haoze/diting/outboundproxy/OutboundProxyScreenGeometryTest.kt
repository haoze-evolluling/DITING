package com.haoze.diting.outboundproxy

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.proxy.ProxyConfig
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 与 Flutter 侧布局公式对照的几何测试（400x900、状态栏 24、字号缩放 1）。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33], qualifiers = "w400dp-h900dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OutboundProxyScreenGeometryTest {
    @get:Rule val rule = createComposeRule()

    private fun state(textScale: Float = 1f) = OutboundProxyUiState.default().copy(
        topInset = 24f,
        listTopPadding = 96f,
        bottomInset = 16f,
        showBack = true,
        textScale = textScale,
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

    private fun setMain(textScale: Float = 1f, config: ProxyConfig = ProxyConfig()) {
        rule.setContent {
            val s = state(textScale)
            OutboundProxyMainScreen(
                state = s,
                config = config,
                appLabel = "Proxy app",
                host = "127.0.0.1",
                port = "7890",
                username = "",
                password = "",
                saving = false,
                validation = null,
                colors = s.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = OutboundProxyMainActions(
                    onBack = {},
                    onHostChange = {},
                    onPortChange = {},
                    onUsernameChange = {},
                    onPasswordChange = {},
                    onToggle = {},
                    onPickApp = {},
                    onScopeChange = {},
                    onProtocolChange = {},
                    onOpenTargets = {},
                    onSave = {},
                    onReset = {},
                    onHostHelper = {},
                ),
            )
        }
    }

    @Test
    fun mainPageGeometryMatchesFlutter() {
        setMain()
        // 顶栏：leading 存在时标题使用 cardTitle 且从 76 起排。
        assertText("出站代理", 76f, 60f, "title")
        // 分组标题胶囊：96 + 15 + (36 - 26) / 2 + 13 = 129。
        assertText("代理", 26f, 129f, "proxy section label")
        // 第一组行：起始 96 + 57 = 153；开关行与导航行为双行 60，选项行为 56。
        assertText("启用出站代理功能", 72f, 174f, "enable row title")
        assertText("未运行", 72f, 194f, "enable row subtitle")
        assertText("代理应用", 72f, 234f, "app row title")
        assertText("未选择", 72f, 254f, "app row subtitle")
        assertText("代理范围", 72f, 301f, "scope row title")
        // 第二组标题：329 + 15 + 5 + 13 = 362。
        assertText("代理服务器", 26f, 362f, "server section label")
        // 第二组行：起始 386，每行 56。
        assertText("协议", 32f, 414f, "protocol row title")
        assertText("地址", 32f, 470f, "host row title")
        assertText("端口", 32f, 526f, "port row title")
        assertText("账号（可选）", 32f, 582f, "username row title")
        assertText("密码（可选）", 32f, 638f, "password row title")
        // 保存按钮：666 + 16 = 682 起，高 36，文字居中于 700。
        val save = bounds("保存")
        assertDp(700f, (save.top.value + save.bottom.value) / 2, "save center", tolerance = 2f)
    }

    @Test
    fun appsScopeAddsTargetsRow() {
        setMain(config = ProxyConfig(scope = com.haoze.diting.proxy.ProxyScope.APPS))
        assertText("走代理的应用", 72f, 350f, "targets row title")
        assertText("尚未选择应用", 72f, 370f, "targets row subtitle")
    }

    @Test
    fun scaledTextGeometryMatchesFlutter() {
        setMain(textScale = 1.4f)
        assertText("出站代理", 76f, 60f, "scaled title")
        // 标题字号缩放上限 1.34 只影响顶栏；分组标签按 1.4 缩放。
        assertText("代理", 26f, 132.5f, "scaled proxy section label")
    }
}
