package com.haoze.diting.composeshared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** `FormRow` 的卡片容器：卡片色、上下圆角、分隔线。 */
@Composable
internal fun ComposeFormRow(
    colors: ComposeColors,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onPressedChange: (Boolean) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    ComposeListRowContainer(
        colors = colors,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        density = density,
        separatorStart = ComposeTokens.LIST_CONTENT_PADDING_H,
        onPressedChange = onPressedChange,
        onClick = onClick,
        modifier = modifier,
    ) {
        content()
    }
}

/** 标题 + 可点击图标的行内提示按钮（`CommonMinIconButtonTheme`）。 */
@Composable
internal fun ComposeMinIconButton(
    glyph: Int,
    tooltip: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    iconSize: Float = 16f,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textScale: Float = 1f,
) {
    var tooltipVisible by remember { mutableStateOf(false) }
    LaunchedEffect(tooltipVisible) {
        if (tooltipVisible) {
            delay(1500L)
            tooltipVisible = false
        }
    }
    Box(modifier) {
        Box(
            Modifier
                .size(24.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = colors.onSurface, bounded = true),
                    onClick = onClick,
                    onLongClick = { tooltipVisible = true },
                ),
            contentAlignment = Alignment.Center,
        ) {
            TablerIcon(
                glyph = glyph,
                size = iconSize,
                color = colors.onSurfaceVariant,
                styles = styles,
            )
        }
        if (tooltipVisible) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { translationY = 28f },
            ) {
                BasicTooltip(text = tooltip, colors = colors, textScale = textScale, styles = styles)
            }
        }
    }
}

@Composable
private fun BasicTooltip(
    text: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    val density = LocalDensity.current
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val background = if (colors.onSurface.luminance() > 0.5f) {
        androidx.compose.ui.graphics.Color(0xE6616161)
    } else {
        androidx.compose.ui.graphics.Color(0xE6FFFFFF)
    }
    Box(
        Modifier
            .background(background, shape)
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        ComposeText(
            text = text,
            style = styles.supporting(textScale, colors.onSurfaceVariant),
            maxLines = 1,
        )
    }
}

/** `FormRowTextField` 的 Compose 复刻（单行卡片输入行）。 */
@Composable
internal fun ComposeTextFieldRow(
    title: String,
    value: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    titleTrailing: (@Composable () -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    machineText: Boolean = false,
    maxLength: Int? = null,
    digitsOnly: Boolean = false,
    sensitive: Boolean = false,
    obscureText: Boolean = false,
    trailingAction: (@Composable () -> Unit)? = null,
    onDone: (() -> Unit)? = null,
    onFocused: (() -> Unit)? = null,
) {
    val density = LocalDensity.current.density
    val focusManager = LocalFocusManager.current
    val fieldStyle = if (machineText) {
        styles.rowTitle(textScale, colors.onSurface).copy(
            fontFeatureSettings = "tnum",
        )
    } else {
        styles.rowTitle(textScale, colors.onSurface)
    }
    val hintStyle = styles.body(textScale, colors.onSurfaceVariant).copy(
        fontFeatureSettings = if (machineText) "tnum" else null,
    )
    val field: @Composable () -> Unit = {
        Box(
            Modifier
                .fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (value.isEmpty() && hint != null) {
                Box {
                    ComposeText(
                        text = hint,
                        style = hintStyle,
                        maxLines = 1,
                    )
                }
            }
            BasicTextField(
                value = value,
                onValueChange = { next ->
                    val filtered = when {
                        digitsOnly -> next.filter { it.isDigit() }.let { if (maxLength != null) it.take(maxLength) else it }
                        maxLength != null -> next.take(maxLength)
                        else -> next
                    }
                    if (filtered != value) {
                        onValueChange(filtered)
                        onFocused?.invoke()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = fieldStyle.copy(textAlign = TextAlign.End),
                cursorBrush = SolidColor(colors.primary),
                visualTransformation = if (obscureText) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    imeAction = imeAction,
                    autoCorrectEnabled = !machineText && !obscureText && !sensitive,
                ),
                keyboardActions = KeyboardActions(
                    onNext = {
                        if (onDone != null) onDone() else focusManager.moveFocus(FocusDirection.Next)
                    },
                    onDone = { onDone?.invoke() },
                ),
            )
        }
    }
    ComposeFormRowLayout(
        title = title,
        colors = colors,
        textScale = textScale,
        styles = styles,
        modifier = modifier,
        titleTrailing = titleTrailing,
    ) {
        if (trailingAction != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(Modifier.weight(1f)) { field() }
                trailingAction()
            }
        } else {
            field()
        }
    }
}

@Composable
private fun ComposeFormRowLayout(
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    titleTrailing: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = ComposeTokens.rowHeight(textScale).dp)
            .padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ComposeText(
                text = title,
                style = styles.rowTitle(textScale, colors.onSurface),
                maxLines = 2,
            )
            titleTrailing?.invoke()
        }
        Spacer(Modifier.width(ComposeTokens.FIELD_TITLE_SPACING.dp))
        Box(
            Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd,
        ) {
            trailing()
        }
    }
}

/** 密码输入行：`FormRowSecretTextField`，带显示/隐藏切换。 */
@Composable
internal fun ComposeSecretTextFieldRow(
    title: String,
    value: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onValueChange: (String) -> Unit,
    showTooltip: String,
    hideTooltip: String,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Done,
    onDone: (() -> Unit)? = null,
) {
    var obscure by remember { mutableStateOf(true) }
    var tooltipVisible by remember { mutableStateOf(false) }
    LaunchedEffect(tooltipVisible) {
        if (tooltipVisible) {
            delay(1500L)
            tooltipVisible = false
        }
    }
    ComposeTextFieldRow(
        title = title,
        value = value,
        colors = colors,
        textScale = textScale,
        styles = styles,
        onValueChange = onValueChange,
        modifier = modifier,
        obscureText = obscure,
        keyboardType = KeyboardType.Password,
        imeAction = imeAction,
        onDone = onDone,
        trailingAction = {
            Box {
                Box(
                    Modifier
                        .size(32.dp)
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = colors.onSurface, bounded = true),
                            onClick = { obscure = !obscure },
                            onLongClick = { tooltipVisible = true },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    TablerIcon(
                        glyph = if (obscure) ComposeGlyphs.EYE else ComposeGlyphs.EYE_OFF,
                        size = ComposeTokens.FIELD_ACTION_ICON_SIZE,
                        color = colors.onSurfaceVariant,
                        styles = styles,
                    )
                }
                if (tooltipVisible) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .graphicsLayer { translationY = 28f },
                    ) {
                        BasicTooltip(
                            text = if (obscure) showTooltip else hideTooltip,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                    }
                }
            }
        },
    )
}

