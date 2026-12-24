package com.haoze.diting.hiddenfeatures

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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
class HiddenFeaturesInteractionsTest {
    @get:Rule val rule = createComposeRule()

    private fun state() = HiddenFeaturesUiState.default().copy(
        chrome = ComposePageChrome.fromPayload(
            mapOf(
                "topInset" to 24f,
                "listTopPadding" to 96f,
                "bottomInset" to 16f,
                "showBack" to true,
            ),
        ),
        sections = listOf(
            HiddenFeatureSection(
                title = "DNS 解析",
                items = listOf(
                    HiddenFeatureItem("provider_management", "解析服务商", "upstream"),
                    HiddenFeatureItem("resolution_mode", "解析策略", "shuffle"),
                ),
            ),
        ),
    )

    @Test
    fun rowTapAndCheckboxTapToggleHiddenState() {
        var toggled: String? = null
        var visibleKey: String? = null
        var visibleValue: Boolean? = null
        val state = state()
        rule.setContent {
            HiddenFeaturesScreen(
                state = state,
                hidden = emptySet(),
                colors = state.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = HiddenFeaturesActions(
                    onBack = {},
                    onReset = {},
                    onSetVisible = { key, visible ->
                        visibleKey = key
                        visibleValue = visible
                    },
                    onToggle = { toggled = it },
                ),
            )
        }
        // 第一行：y = 153 + 28 = 181；行内空白处点击触发整行切换。
        rule.onRoot().performTouchInput { click(Offset(200f, 181f)) }
        assertEquals("provider_management", toggled)
        assertNull(visibleKey)

        // 复选框中心：内容右缘 368 - 24 = 344。
        rule.onRoot().performTouchInput { click(Offset(344f, 181f)) }
        assertEquals("provider_management", visibleKey)
        assertEquals(false, visibleValue)
    }

    @Test
    fun resetButtonEnabledOnlyWhenHiddenNonEmpty() {
        var resetCount = 0
        val state = state()
        var hidden by androidx.compose.runtime.mutableStateOf(emptySet<String>())
        rule.setContent {
            HiddenFeaturesScreen(
                state = state,
                hidden = hidden,
                colors = state.colors,
                styles = rememberComposeTextStyles(null, null),
                actions = HiddenFeaturesActions(
                    onBack = {},
                    onReset = { resetCount += 1 },
                    onSetVisible = { _, _ -> },
                    onToggle = {},
                ),
            )
        }
        // 顶栏右侧恢复按钮中心：400 - 16 - 22 = 362，y = 24 + 36 = 60。
        rule.onRoot().performTouchInput { click(Offset(362f, 60f)) }
        assertEquals(0, resetCount)

        hidden = setOf("provider_management")
        rule.waitForIdle()
        rule.onRoot().performTouchInput { click(Offset(362f, 60f)) }
        assertEquals(1, resetCount)
    }
}
