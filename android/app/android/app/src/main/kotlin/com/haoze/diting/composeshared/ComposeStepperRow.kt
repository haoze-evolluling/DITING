package com.haoze.diting.composeshared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * `RateLimitStepperRow` 的 Compose 复刻：`ListItem` 左侧 20 图标，右侧依次为
 * 48dp 的减号按钮、行标题样式的数值与加号按钮。
 */
@Composable
internal fun ComposeStepperRow(
    glyph: Int,
    label: String,
    value: Int,
    min: Int,
    max: Int,
    step: Int,
    enabled: Boolean,
    onChanged: (Int) -> Unit,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit = {},
) {
    val density = LocalDensity.current
    val canDecrease = enabled && value > min
    val canIncrease = enabled && value < max
    val rowHeight = ComposeTokens.rowHeight(textScale)
    ComposeListRowContainer(
        colors = colors,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        density = density.density,
        onPressedChange = onPressedChange,
        onClick = null,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = rowHeight.dp)
                .padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(ComposeTokens.LIST_LEADING_SLOT_WIDTH.dp),
                contentAlignment = Alignment.Center,
            ) {
                TablerIcon(
                    glyph = glyph,
                    size = ComposeTokens.LIST_ROW_ICON_SIZE,
                    color = colors.onSurfaceVariant,
                    styles = styles,
                )
            }
            Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            BasicText(
                text = label,
                modifier = Modifier
                    .weight(1f)
                    .offset(y = cjkRowTitleOffset(label, textScale)),
                style = styles.rowTitle(textScale, colors.onSurface),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepperButton(
                    glyph = ComposeGlyphs.MINUS,
                    description = "$label −",
                    enabled = canDecrease,
                    colors = colors,
                    styles = styles,
                    onClick = { onChanged((value - step).coerceIn(min, max)) },
                )
                BasicText(
                    text = value.toString(),
                    style = styles.rowTitle(
                        textScale,
                        if (enabled) colors.onSurface else colors.onSurfaceVariant,
                    ).copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
                StepperButton(
                    glyph = ComposeGlyphs.PLUS,
                    description = "$label +",
                    enabled = canIncrease,
                    colors = colors,
                    styles = styles,
                    onClick = { onChanged((value + step).coerceIn(min, max)) },
                )
            }
        }
    }
}

@Composable
private fun StepperButton(
    glyph: Int,
    description: String,
    enabled: Boolean,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = colors.onSurfaceVariant, bounded = true),
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        TablerIcon(
            glyph = glyph,
            size = ComposeTokens.LIST_ROW_ICON_SIZE,
            color = if (enabled) colors.onSurfaceVariant else colors.onSurface.copy(alpha = 0.38f),
            styles = styles,
        )
    }
}
