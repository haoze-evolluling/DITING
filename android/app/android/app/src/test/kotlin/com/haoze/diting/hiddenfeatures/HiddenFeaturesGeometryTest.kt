package com.haoze.diting.hiddenfeatures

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
class HiddenFeaturesGeometryTest {
    @get:Rule val rule = createComposeRule()

    private fun state(textScale: Float = 1f): HiddenFeaturesUiState {
        val chrome = ComposePageChrome.fromPayload(
            mapOf(
                "topInset" to 24f,
                "listTopPadding" to 96f,
                "bottomInset" to 16f,
                "showBack" to true,
                "textScale" to textScale,
            ),
        )
        return HiddenFeaturesUiState.default().copy(
            chrome = chrome,
            sections = listOf(
                HiddenFeatureSection(
                    title = "DNS 解析",
                    items = listOf(
                        HiddenFeatureItem("provider_management", "解析服务商", "upstream"),
                        HiddenFeatureItem("resolution_mode", "解析策略", "shuffle"),
                        HiddenFeatureItem("cache_settings", "DNS 缓存", "memory"),
                        HiddenFeatureItem("service_display", "服务显示", "eye"),
                    ),
                ),
                HiddenFeatureSection(
                    title = "规则与控制",
                    items = listOf(
                        HiddenFeatureItem("rule_control", "拦截策略", "rules"),
                    ),
                ),
            ),
        )
    }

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
    fun hiddenFeaturesPageGeometryMatchesFlutter() {
        val state = state()
        rule.setContent {
            HiddenFeaturesScreen(
                state = state,
                hidden = emptySet(),
                colors = state.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = HiddenFeaturesActions({}, {}, { _, _ -> }, {}),
            )
        }
        assertText("隐藏功能", 76f, 60f, "title")
        assertText("DNS 解析", 26f, 129f, "first section label")
        assertText("解析服务商", 72f, 181f, "first row title")
        assertText("解析策略", 72f, 237f, "second row title")
        assertText("DNS 缓存", 72f, 293f, "third row title")
        assertText("服务显示", 72f, 349f, "fourth row title")
        // 4 行卡片底部 153 + 4 * 56 = 377；下一分组标题中心 377 + 15 + 18 = 410。
        assertText("规则与控制", 26f, 410f, "second section label")
        assertText("拦截策略", 72f, 462f, "next section first row")
    }

    @Test
    fun scaledTextGeometryMatchesFlutter() {
        val state = state(textScale = 1.4f)
        rule.setContent {
            HiddenFeaturesScreen(
                state = state,
                hidden = emptySet(),
                colors = state.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = HiddenFeaturesActions({}, {}, { _, _ -> }, {}),
            )
        }
        assertText("隐藏功能", 76f, 60f, "scaled title")
        assertText("DNS 解析", 26f, 132.5f, "scaled section label")
        assertText("解析服务商", 72f, 184.5f, "scaled first row")
    }
}
