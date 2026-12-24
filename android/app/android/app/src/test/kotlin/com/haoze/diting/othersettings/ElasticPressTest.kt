package com.haoze.diting.othersettings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ElasticPressState
import com.haoze.diting.composeshared.elasticPress
import com.haoze.diting.composeshared.pressGrowth
import com.haoze.diting.composeshared.pressTransform
import com.haoze.diting.composeshared.rememberElasticPressState
import com.haoze.diting.composeshared.rubberBand
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 弹性按压与 Flutter 侧 `ElasticPress`（`navigation_dock_press.dart`）的对照。
 */
@RunWith(AndroidJUnit4::class)
@Config(
    sdk = [33],
    qualifiers = "w400dp-h900dp-mdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ElasticPressTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun pressGrowthIsCappedAtOneQuarter() {
        // 顶栏按钮 44dp：16 / 44 > 0.25，取上限 0.25。
        assertEquals(0.25f, pressGrowth(44f, 16f), 1e-6f)
        // 面板足够大时按 maxGrowth / side 计算。
        assertEquals(0.08f, pressGrowth(200f, 16f), 1e-6f)
        assertEquals(0f, pressGrowth(0f, 16f), 1e-6f)
    }

    @Test
    fun rubberBandSaturatesAtLimit() {
        assertEquals(0f, rubberBand(0f, 9.625f), 1e-6f)
        val small = rubberBand(1f, 9.625f)
        val large = rubberBand(100f, 9.625f)
        assertTrue(small > 0f && small < large)
        assertTrue(large < 9.625f)
        // 反向位移只改符号。
        assertEquals(-small, rubberBand(-1f, 9.625f), 1e-6f)
        assertEquals(0f, rubberBand(4f, 0f), 1e-6f)
    }

    @Test
    fun restTransformIsIdentity() {
        val transform = pressTransform(
            lift = 0f,
            pull = Offset.Zero,
            panel = Size(44f, 44f),
            maxGrowth = 16f,
        )
        assertEquals(1f, transform.scaleX, 1e-6f)
        assertEquals(1f, transform.scaleY, 1e-6f)
        assertEquals(0f, transform.translationX, 1e-6f)
        assertEquals(0f, transform.translationY, 1e-6f)
    }

    @Test
    fun pressSwellsQuarterAndKeepsCenter() {
        val panel = Size(44f, 44f)
        val transform = pressTransform(lift = 1f, pull = Offset.Zero, panel = panel, maxGrowth = 16f)
        assertEquals(1.25f, transform.scaleX, 1e-6f)
        assertEquals(1.25f, transform.scaleY, 1e-6f)
        // graphicsLayer 绕层心缩放，平移不再补层心项，否则按钮会朝左上飘。
        assertEquals(0f, transform.translationX, 1e-6f)
        assertEquals(0f, transform.translationY, 1e-6f)
    }

    @Test
    fun dragStretchesAlongThePullAxis() {
        val panel = Size(44f, 44f)
        val transform = pressTransform(
            lift = 1f,
            pull = Offset(10f, 0f),
            panel = panel,
            maxGrowth = 16f,
        )
        // 水平方向按位移比例拉伸，垂直方向不变。
        assertEquals(1.25f * (1f + 10f / 44f * 0.5f), transform.scaleX, 1e-6f)
        assertEquals(1.25f, transform.scaleY, 1e-6f)
        // 平移就是跟手位移，与原位同向同量。
        assertEquals(10f, transform.translationX, 1e-6f)
        assertEquals(0f, transform.translationY, 1e-6f)
    }

    @Test
    fun pointerPressSwellingAndDragFollow() {
        lateinit var state: ElasticPressState
        rule.setContent {
            val elastic = rememberElasticPressState()
            state = elastic
            Box(
                Modifier
                    .size(44.dp)
                    .testTag("button")
                    .elasticPress(elastic),
            )
        }
        rule.waitForIdle()
        assertEquals(0f, state.liftValue, 1e-3f)

        rule.onNodeWithTag("button").performTouchInput { down(center) }
        rule.waitForIdle()
        assertEquals(1f, state.liftValue, 1e-2f)

        // 按住拖动：跟随指针并被橡皮筋限制在面板最短边的 7/32 内。
        rule.onNodeWithTag("button").performTouchInput { moveBy(Offset(30f, 0f)) }
        rule.waitForIdle()
        val limit = 44f * OtherSettingsTokens.PULL_LIMIT
        assertEquals(rubberBand(30f, limit), state.pull.x, 0.05f)
        assertEquals(0f, state.pull.y, 1e-3f)

        rule.onNodeWithTag("button").performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(0f, state.liftValue, 1e-2f)
        assertEquals(0f, state.pull.x, 1e-2f)
    }
}
