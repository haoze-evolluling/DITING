package com.haoze.diting.composeshared

import android.graphics.Paint as AndroidPaint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** 底部悬浮胶囊容器（对应 Flutter `FloatingFootBar`）：48dp 最小高度、floating 底色与双层阴影。 */
@Composable
internal fun ComposeFloatingBarSurface(
    colors: ComposeColors,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val shape = pillShape(density.density)
    Box(
        modifier
            .heightIn(min = ComposeTokens.SEARCH_HEIGHT.dp)
            .then(
                Modifier.drawBehind {
                    // 与 Flutter `dockShadows` 一致：blur 24/dy 8/alpha 0.08 + blur 3/dy 1/alpha 0.04。
                    val path = shape.createOutline(size, layoutDirection, this)
                    val androidPath = (path as? Outline.Generic)?.path?.asAndroidPath() ?: return@drawBehind
                    val native = drawContext.canvas.nativeCanvas
                    val fill = colors.floating.toArgb()
                    val strength = if (colors.brightnessDark) 3f else 1f
                    fun shadowLayer(blurDp: Float, dyDp: Float, alpha: Float) {
                        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
                        paint.color = fill
                        paint.setShadowLayer(
                            blurDp * this.density,
                            0f,
                            dyDp * this.density,
                            colors.shadow.copy(alpha = alpha * strength).toArgb(),
                        )
                        native.drawPath(androidPath, paint)
                    }
                    shadowLayer(24f, 8f, 0.08f)
                    shadowLayer(3f, 1f, 0.04f)
                },
            )
            .clip(shape)
            .background(colors.floating),
    ) {
        content()
    }
}

private fun pillShape(density: Float) =
    RoundedSuperellipseShape(
        topStartRadius = 1000f * density,
        topEndRadius = 1000f * density,
        bottomEndRadius = 1000f * density,
        bottomStartRadius = 1000f * density,
    )
