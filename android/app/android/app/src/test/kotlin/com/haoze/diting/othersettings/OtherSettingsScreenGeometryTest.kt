package com.haoze.diting.othersettings

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 与 Flutter 侧实测几何对照的布局测试（400x900、状态栏 24、字号缩放 1）。
 *
 * 期望值取自原 Flutter 页面（CommonScaffold + PageBody + generateSection + NavEntryRow）
 * 的 render box 位置，用于保证 Compose 迁移后像素级一致。
 *
 * 说明：Android StaticLayout 会为 CJK 回退字体保留最小行高，因此文本 *行盒* 比 Flutter
 * 的强制行高略高（30 → 36），但行盒上下对称扩展且各文本均居中放置，
 * 所以文本中心与基线与 Flutter 的偏差在 1px 内（见断言中的容差）。
 */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [33],
    qualifiers = "w400dp-h900dp-mdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OtherSettingsScreenGeometryTest {
    @get:Rule val rule = createComposeRule()

    private fun state(textScale: Float = 1f, showBack: Boolean = false): OtherSettingsUiState =
        OtherSettingsUiState.default().copy(
            textScale = textScale,
            topInset = 24f,
            listTopPadding = 96f,
            showBack = showBack,
        )

    private fun Int.toCharAsString(): String = String(Character.toChars(this))

    private fun bounds(text: String) =
        rule.onNodeWithText(text = text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun assertDp(expected: Float, actual: Float, label: String, tolerance: Float = 0.05f) {
        assertEquals(label, expected, actual, tolerance)
    }

    private fun assertBounds(
        text: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        label: String,
    ) {
        val rect = bounds(text)
        assertDp(left, rect.left.value, "$label left")
        assertDp(top, rect.top.value, "$label top")
        assertDp(right, rect.right.value, "$label right")
        assertDp(bottom, rect.bottom.value, "$label bottom")
    }

    /** 文本行盒中心（与 Flutter 对齐的判定方式，回退字体造成的行盒差异被抵消）。 */
    private fun assertText(
        text: String,
        left: Float,
        centerY: Float,
        label: String,
    ) {
        val rect = bounds(text)
        assertDp(left, rect.left.value, "$label left")
        assertDp(centerY, (rect.top.value + rect.bottom.value) / 2, "$label center", tolerance = 1f)
    }

    @Test
    fun rootPageGeometryMatchesFlutter() {
        rule.setContent {
            OtherSettingsScreen(state = state(), onAction = {})
        }
        assertText("其他设置", 16f, 60f, "title")
        assertText("运行设置", 26f, 129f, "run section label")
        assertText("运行模式", 72f, 181f, "work mode row")
        assertText("使用向导", 72f, 237f, "guide row")
        assertText("应用与系统", 26f, 298f, "system section label")
        assertText("语言设置", 72f, 350f, "language row")

        // 图标几何与 Flutter 侧完全一致
        assertBounds(TablerGlyphs.TOOL.toCharAsString(), 350f, 48f, 374f, 72f, "tool icon")
        assertBounds(TablerGlyphs.STACK_2.toCharAsString(), 34f, 171f, 54f, 191f, "work mode icon")
        assertBounds(TablerGlyphs.INFO_CIRCLE.toCharAsString(), 34f, 227f, 54f, 247f, "guide icon")
        assertBounds(TablerGlyphs.LANGUAGE.toCharAsString(), 34f, 340f, 54f, 360f, "language icon")
    }

    @Test
    fun pushedPageGeometryMatchesFlutter() {
        rule.setContent {
            OtherSettingsScreen(state = state(showBack = true), onAction = {})
        }
        assertText("其他设置", 76f, 60f, "compacted title")
        assertBounds(TablerGlyphs.CHEVRON_LEFT.toCharAsString(), 26f, 48f, 50f, 72f, "back icon")
        assertBounds(TablerGlyphs.TOOL.toCharAsString(), 350f, 48f, 374f, 72f, "tool icon")
        assertText("运行模式", 72f, 181f, "work mode row")
    }

    @Test
    fun scaledTextGeometryMatchesFlutter() {
        rule.setContent {
            OtherSettingsScreen(state = state(textScale = 1.4f), onAction = {})
        }
        assertText("其他设置", 16f, 60f, "scaled title")
        assertText("运行设置", 26f, 132.5f, "scaled run section label")
        assertText("运行模式", 72f, 184.5f, "scaled work mode row")
        assertBounds(TablerGlyphs.TOOL.toCharAsString(), 350f, 48f, 374f, 72f, "scaled tool icon")
        val leading = bounds(TablerGlyphs.STACK_2.toCharAsString())
        assertDp(34f, leading.left.value, "scaled work mode icon left")
        assertDp(174.5f, leading.top.value, "scaled work mode icon top", tolerance = 1f)
    }
}
