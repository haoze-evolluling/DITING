package com.haoze.diting.composeshared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 对话框内的填充式输入框（Flutter `AppTextField` + `FilledInputTheme`）：
 * 24dp 超椭圆、`block` 底色、聚焦时 2dp 主色描边、最小高 48dp，
 * 内边距 10/12，`suffix` 占据右端 48dp 点击区域。
 */
@Composable
internal fun ComposeDialogTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    sensitive: Boolean = false,
    suffix: (@Composable () -> Unit)? = null,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focusManager = LocalFocusManager.current
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = ComposeTokens.DIALOG_FIELD_MIN_HEIGHT.dp)
            .clip(shape)
            .background(colors.block)
            .then(
                if (focused) {
                    Modifier.border(2.dp, colors.primary, shape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .padding(
                        start = ComposeTokens.DIALOG_FIELD_PADDING_H.dp,
                        top = 12.dp,
                        bottom = 12.dp,
                        end = if (suffix == null) ComposeTokens.DIALOG_FIELD_PADDING_H.dp else 0.dp,
                    ),
            ) {
                if (value.isEmpty() && !focused) {
                    ComposeText(
                        text = label,
                        style = styles.body(textScale, colors.onSurfaceVariant),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = styles.body(textScale, colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    interactionSource = interaction,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = keyboardType,
                        imeAction = ImeAction.Done,
                        autoCorrectEnabled = !sensitive,
                    ),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                )
            }
            if (suffix != null) {
                suffix()
            }
        }
    }
}
