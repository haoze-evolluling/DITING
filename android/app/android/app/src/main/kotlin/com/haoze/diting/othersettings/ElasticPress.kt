package com.haoze.diting.othersettings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign

/**
 * Flutter 侧 `ElasticPress`（`lib/ui/navigation_dock_press.dart`）的 Compose 复刻。
 *
 * 按下时按面板最长边做弹簧膨胀，按住拖动时按钮跟随指针并被橡皮筋与拉伸限制，
 * 松手后回弹；轻点松手时仍会先膨胀到 `LIFT_SNAP` 再回弹，与 Flutter 的 `_settle` 一致。
 * 这里直接用原始指针事件驱动（不走 `clickable` 的按下状态），因此拖拽出按钮边界时
 * 动效不会提前中断。
 */
@Stable
internal class ElasticPressState(private val scope: CoroutineScope) {
    private val lift = Animatable(0f)
    private val pullX = Animatable(0f)
    private val pullY = Animatable(0f)

    /** 面板尺寸（px），由 `onSizeChanged` 写入。 */
    var panelSize: Size = Size.Zero

    private var origin = Offset.Zero
    private var releasing = false
    private var settle: Job? = null

    val liftValue: Float get() = lift.value

    val pull: Offset get() = Offset(pullX.value, pullY.value)

    fun press(position: Offset) {
        origin = position
        releasing = false
        settle?.cancel()
        scope.launch { lift.animateTo(1f, PRESS_SPRING) }
    }

    fun drag(position: Offset) {
        val panel = panelSize
        if (panel.isEmpty()) {
            return
        }
        val limit = panel.minDimension * OtherSettingsTokens.PULL_LIMIT
        val delta = position - origin
        val target = Offset(rubberBand(delta.x, limit), rubberBand(delta.y, limit))
        scope.launch { pullX.animateTo(target.x, TRACK_SPRING) }
        scope.launch { pullY.animateTo(target.y, TRACK_SPRING) }
    }

    fun release() {
        scope.launch { pullX.animateTo(0f, PRESS_SPRING) }
        scope.launch { pullY.animateTo(0f, PRESS_SPRING) }
        releasing = true
        settle?.cancel()
        settle = scope.launch {
            // `_settle`：膨胀尚未到 LIFT_SNAP 时先等它长满，再回弹。
            if (lift.value < OtherSettingsTokens.LIFT_SNAP) {
                snapshotFlow { lift.value }.first { it >= OtherSettingsTokens.LIFT_SNAP }
            }
            if (releasing) {
                releasing = false
                lift.animateTo(0f, PRESS_SPRING)
            }
        }
    }

    private companion object {
        /** `_pressSpring`：mass 1、stiffness 311、ratio 0.593。 */
        val PRESS_SPRING = spring<Float>(
            dampingRatio = OtherSettingsTokens.PRESS_SPRING_DAMPING,
            stiffness = OtherSettingsTokens.PRESS_SPRING_STIFFNESS,
        )

        /** `_trackSpring`：`withDurationAndBounce(duration: 120ms, bounce: 0)`。 */
        val TRACK_SPRING: SpringSpec<Float> = spring(
            dampingRatio = OtherSettingsTokens.TRACK_SPRING_DAMPING,
            stiffness = trackStiffness(),
        )

        fun trackStiffness(): Float {
            val seconds = OtherSettingsTokens.TRACK_SPRING_MILLIS / 1000f
            return (2f * Math.PI.toFloat() / seconds).pow(2)
        }
    }
}

@Composable
internal fun rememberElasticPressState(): ElasticPressState {
    val scope = rememberCoroutineScope()
    return remember(scope) { ElasticPressState(scope) }
}

/**
 * 给按钮挂上弹性按压：不消费事件，因此不影响内层 `clickable` 的点击与长按。
 */
internal fun Modifier.elasticPress(state: ElasticPressState): Modifier = this
    .onSizeChanged { state.panelSize = Size(it.width.toFloat(), it.height.toFloat()) }
    .pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            state.press(down.position)
            var pressed = true
            while (pressed) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed) {
                    pressed = false
                } else {
                    state.drag(change.position)
                }
            }
            state.release()
        }
    }

/** 与 `_RenderPressTransform._transform` 相同的缩放与平移（平移单位与 `panel` 相同）。
 *
 * 注意：Flutter 的 `_transform` 是绘制矩阵，缩放不带枢轴，所以要把 `center * (1 - scale)`
 * 补进平移里；而 Compose 的 `graphicsLayer` 默认以层心为变换中心（`TransformOrigin.Center`），
 * 缩放已经绕层心完成，平移只需保留跟手位移 `pull`。若再补一次层心项，按钮膨胀时会朝左上飘，
 * 拖拽时甚至会朝反方向走。 */
internal fun pressTransform(
    lift: Float,
    pull: Offset,
    panel: Size,
    maxGrowth: Float,
): PressTransform {
    if (panel.isEmpty()) {
        return PressTransform(1f, 1f, 0f, 0f)
    }
    val swell = 1f + lift * pressGrowth(panel.maxDimension, maxGrowth)
    val scaleX = swell * (1f + abs(pull.x) / panel.width * OtherSettingsTokens.PULL_STRETCH)
    val scaleY = swell * (1f + abs(pull.y) / panel.height * OtherSettingsTokens.PULL_STRETCH)
    return PressTransform(
        scaleX = scaleX,
        scaleY = scaleY,
        translationX = pull.x,
        translationY = pull.y,
    )
}

/** `ElasticPress.growthOf(side, maxGrowth)`：`min(_pressGrowth * 2, maxGrowth / side)`。 */
internal fun pressGrowth(side: Float, maxGrowth: Float): Float {
    if (side <= 0f) {
        return 0f
    }
    return min(OtherSettingsTokens.PRESS_GROWTH * 2f, maxGrowth / side)
}

/** `_rubberBand(overshoot, limit)`：位移越大越跟手，最终饱和到 `limit`。 */
internal fun rubberBand(overshoot: Float, limit: Float): Float {
    if (limit <= 0f) {
        return 0f
    }
    val pull = 1f - 1f / (abs(overshoot) * 0.55f / limit + 1f)
    return limit * pull * sign(overshoot)
}

/** 缩放与平移结果，平移量单位与传入的 `panel` 一致。 */
internal data class PressTransform(
    val scaleX: Float,
    val scaleY: Float,
    val translationX: Float,
    val translationY: Float,
)
