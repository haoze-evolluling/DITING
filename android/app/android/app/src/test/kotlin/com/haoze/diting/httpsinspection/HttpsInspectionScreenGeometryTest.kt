package com.haoze.diting.httpsinspection

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.haoze.diting.composeshared.rememberComposeTextStyles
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
class HttpsInspectionScreenGeometryTest {
    @get:Rule val rule = createComposeRule()

    private fun state(textScale: Float = 1f) = HttpsInspectionUiState.default().copy(
        chrome = HttpsInspectionUiState.default().chrome.copy(
            topInset = 24f,
            listTopPadding = 96f,
            bottomInset = 16f,
            showBack = true,
            textScale = textScale,
        ),
    )

    private fun bounds(text: String, index: Int = 0) =
        rule.onAllNodesWithText(text = text, useUnmergedTree = true)[index].getUnclippedBoundsInRoot()

    private fun assertDp(expected: Float, actual: Float, label: String, tolerance: Float = 0.05f) {
        assertEquals(label, expected, actual, tolerance)
    }

    private fun assertText(text: String, left: Float, centerY: Float, label: String, index: Int = 0) {
        val rect = bounds(text, index)
        assertDp(left, rect.left.value, "$label left")
        assertDp(centerY, (rect.top.value + rect.bottom.value) / 2, "$label center", tolerance = 4f)
    }

    private fun mainActions() = HttpsMainActions({}, {}, {}, {}, {}, {}, {})

    @Test
    fun mainPageGeometryMatchesFlutter() {
        val s = state()
        rule.setContent {
            HttpsInspectionMainScreen(
                state = s,
                settings = HttpsInspectionSettings(),
                ca = CaInfo(available = true, installed = false),
                colors = s.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = mainActions(),
            )
        }
        assertText("HTTPS 检查", 76f, 60f, "title")
        assertText("检查状态", 26f, 129f, "status section label")
        assertText("启用 HTTPS 检查", 72f, 174f, "enable title")
        assertText("证书已生成但未安装到系统信任存储", 72f, 194f, "enable subtitle", index = 0)
        assertText("CA 证书", 72f, 234f, "ca title")
        assertText("已生成，但未装进系统信任存储", 72f, 254f, "ca subtitle")
        assertText("检查设置", 26f, 306f, "settings section label")
        assertText("目标应用", 72f, 351f, "apps title")
        assertText("证书已生成但未安装到系统信任存储", 72f, 371f, "apps subtitle", index = 1)
        assertText("域名范围", 72f, 411f, "host title")
        assertText("沿用默认：检查白名单应用访问的公共 80/443 主机", 72f, 431f, "host subtitle")
        assertText("绕过规则", 72f, 471f, "bypass title")
        assertText("未配置自定义绕过规则", 72f, 491f, "bypass subtitle")
        assertText("高级设置", 72f, 531f, "advanced title")
        assertText("需先启用 HTTPS 检查", 72f, 551f, "advanced subtitle")
    }

    @Test
    fun advancedPageGeometryMatchesFlutter() {
        val s = state()
        rule.setContent {
            HttpsInspectionAdvancedScreen(
                state = s,
                settings = HttpsInspectionSettings(),
                ca = CaInfo(available = true, installed = true),
                colors = s.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = HttpsAdvancedActions({}, {}, {}),
            )
        }
        assertText("高级设置", 76f, 60f, "title")
        assertText("协议与兼容性", 26f, 129f, "section label")
        assertText("拦截 HTTP/3 (QUIC)", 72f, 174f, "http3 title")
        assertText("需先启用 HTTPS 检查", 72f, 194f, "http3 subtitle")
        assertText("阻断加密 DNS (DoT)", 72f, 234f, "dot title")
    }

    @Test
    fun bypassEmptyPageGeometryMatchesFlutter() {
        val s = state()
        rule.setContent {
            HttpsInspectionBypassScreen(
                state = s,
                rules = emptySet(),
                colors = s.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = HttpsBypassActions({}, {}, {}),
            )
        }
        assertText("绕过规则", 76f, 60f, "title")
        assertText("HTTPS 绕过规则（0）", 26f, 129f, "section label")
        assertText("未配置自定义绕过规则", 72f, 181f, "empty title")
    }

    @Test
    fun hostScopeEmptyPageGeometryMatchesFlutter() {
        val s = state()
        rule.setContent {
            HttpsInspectionHostScopeScreen(
                state = s,
                rules = emptyList(),
                feedback = null,
                applying = false,
                colors = s.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = HttpsHostScopeActions({}, {}, {}, { _, _ -> }),
            )
        }
        assertText("域名范围", 76f, 60f, "title")
        assertText("检查域名范围（0）", 26f, 137f, "section label")
        assertText("未配置域名范围", 72f, 182f, "empty title")
        assertText("沿用默认：检查白名单应用访问的公共 80/443 主机", 72f, 202f, "empty subtitle")
    }

    @Test
    fun scaledMainPageGeometryMatchesFlutter() {
        val s = state(textScale = 1.4f)
        rule.setContent {
            HttpsInspectionMainScreen(
                state = s,
                settings = HttpsInspectionSettings(),
                ca = CaInfo(available = true, installed = true),
                colors = s.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = mainActions(),
            )
        }
        assertText("HTTPS 检查", 76f, 60f, "scaled title")
        assertText("检查状态", 26f, 132.5f, "scaled status section label")
    }
}
