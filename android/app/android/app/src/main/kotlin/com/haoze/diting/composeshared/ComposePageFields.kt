package com.haoze.diting.composeshared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** `LabeledInputField`：标签 + 6dp + 填充输入框（14/12 内边距、聚焦 2dp 主色描边）。 */
@Composable
internal fun ComposeLabeledInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    hint: String? = null,
    helper: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    enabled: Boolean = true,
    maxLength: Int? = null,
    autofocus: Boolean = false,
    sensitive: Boolean = false,
    autocorrect: Boolean = true,
    tabular: Boolean = false,
    onSubmitted: (() -> Unit)? = null,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) {
        if (autofocus) runCatching { focusRequester.requestFocus() }
    }
    val inputStyle = styles.rowTitle(textScale, colors.onSurface).let {
        if (tabular) it.copy(fontFeatureSettings = "tnum") else it
    }
    Column(modifier.fillMaxWidth()) {
        ComposeText(
            text = label,
            style = styles.rowTitle(textScale, colors.onSurface),
            maxLines = 2,
        )
        Spacer(Modifier.height(6.dp))
        BasicTextField(
            value = value,
            onValueChange = { next ->
                val filtered = if (maxLength != null) next.take(maxLength) else next
                if (filtered != value) onValueChange(filtered)
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            enabled = enabled,
            singleLine = true,
            textStyle = inputStyle,
            cursorBrush = SolidColor(colors.primary),
            interactionSource = interaction,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = imeAction,
                autoCorrectEnabled = autocorrect && !sensitive && keyboardType == KeyboardType.Text,
            ),
            keyboardActions = KeyboardActions(
                onDone = { onSubmitted?.invoke() ?: focusManager.clearFocus() },
                onSearch = { onSubmitted?.invoke() ?: focusManager.clearFocus() },
                onNext = { onSubmitted?.invoke() ?: focusManager.clearFocus() },
            ),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(shape)
                        .background(if (colors.brightnessDark) colors.inset else colors.block)
                        .then(
                            if (focused) Modifier.border(2.dp, colors.primary, shape) else Modifier,
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && hint != null) {
                        ComposeText(
                            text = hint,
                            style = styles.rowTitle(textScale, colors.onSurfaceVariant),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        if (helper != null) {
            Spacer(Modifier.height(6.dp))
            ComposeText(
                text = helper,
                style = styles.supporting(textScale, colors.onSurfaceVariant),
            )
        }
    }
}

/** 对话框内填充输入框（`FilledInputTheme` + `AppTextField`）：10/12 内边距、聚焦 2dp 描边。 */
@Composable
internal fun ComposeFilledField(
    value: String,
    onValueChange: (String) -> Unit,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    label: String = "",
    hint: String? = null,
    helper: String? = null,
    error: String? = null,
    autofocus: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    sensitive: Boolean = false,
    maxLength: Int? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = 1,
    textStyle: TextStyle? = null,
    onSubmitted: (() -> Unit)? = null,
    selectAll: Boolean = false,
    fieldPaddingH: Float = 10f,
    imeAction: ImeAction = ImeAction.Done,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var fieldValue by remember {
        mutableStateOf(
            TextFieldValue(
                value,
                selection = if (selectAll) TextRange(0, value.length) else TextRange(value.length),
            ),
        )
    }
    LaunchedEffect(value) {
        if (value != fieldValue.text) {
            fieldValue = TextFieldValue(value, selection = TextRange(value.length))
        }
    }
    LaunchedEffect(Unit) {
        if (autofocus || selectAll) runCatching { focusRequester.requestFocus() }
    }
    val resolvedTextStyle = textStyle ?: styles.body(textScale, colors.onSurface)
    Column(modifier.fillMaxWidth()) {
        BasicTextField(
            value = fieldValue,
            onValueChange = { next ->
                val filtered = when {
                    maxLength != null -> next.text.take(maxLength)
                    else -> next.text
                }
                fieldValue = if (filtered == next.text) {
                    next
                } else {
                    TextFieldValue(filtered, selection = TextRange(filtered.length))
                }
                if (filtered != value) onValueChange(filtered)
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            textStyle = resolvedTextStyle,
            cursorBrush = SolidColor(colors.primary),
            interactionSource = interaction,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = imeAction,
                autoCorrectEnabled = !sensitive && keyboardType == KeyboardType.Text,
            ),
            keyboardActions = KeyboardActions(
                onDone = { onSubmitted?.invoke() ?: focusManager.clearFocus() },
                onSearch = { onSubmitted?.invoke() ?: focusManager.clearFocus() },
                onNext = { onSubmitted?.invoke() ?: focusManager.clearFocus() },
            ),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(shape)
                        .background(if (colors.brightnessDark) colors.inset else colors.block)
                        .then(
                            when {
                                focused && error != null -> Modifier.border(2.dp, colors.error, shape)
                                focused -> Modifier.border(2.dp, colors.primary, shape)
                                else -> Modifier
                            },
                        )
                        .padding(horizontal = fieldPaddingH.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (fieldValue.text.isEmpty()) {
                        val placeholder = if (label.isNotEmpty()) label else hint.orEmpty()
                        if (placeholder.isNotEmpty()) {
                            ComposeText(
                                text = placeholder,
                                style = resolvedTextStyle.copy(color = colors.onSurfaceVariant),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    inner()
                }
            },
        )
        val supporting = error ?: helper
        if (supporting != null) {
            Spacer(Modifier.height(4.dp))
            Box(Modifier.padding(start = fieldPaddingH.dp, end = fieldPaddingH.dp)) {
                ComposeText(
                    text = supporting,
                    style = styles.supporting(
                        textScale,
                        if (error != null) colors.error else colors.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

/** 带标题的输入对话框：底部取消/确认。 */
@Composable
internal fun ComposeFieldsDialog(
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    confirmLabel: String,
    cancelLabel: String,
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    spacing: Float = 10f,
    content: @Composable ColumnScope.() -> Unit,
) {
    ComposeDialogShell(
        title = title,
        hasFields = true,
        colors = colors,
        textScale = textScale,
        styles = styles,
        onDismiss = onDismiss,
        actions = listOf(
            ComposeDialogAction(
                label = cancelLabel,
                kind = ComposeDialogActionKind.NEUTRAL,
                onClick = onDismiss,
            ),
            ComposeDialogAction(
                label = confirmLabel,
                kind = ComposeDialogActionKind.DEFAULT,
                onClick = onConfirm,
                enabled = confirmEnabled,
            ),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.dp),
            content = content,
        )
    }
}

@Composable
internal fun ComposeConfirmDialog(
    title: String,
    body: String,
    cancelLabel: String,
    confirmLabel: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    destructive: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ComposeAlertDialog(
        dialog = ComposeNoticeDialog(
            title = title,
            body = body,
            confirmLabel = confirmLabel,
            cancelLabel = cancelLabel,
            destructive = destructive,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        ),
        colors = colors,
        textScale = textScale,
        styles = styles,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun ComposeErrorNotice(
    message: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        ComposeInlineNotice(
            message = message,
            colors = colors,
            textScale = textScale,
            styles = styles,
            glyph = ComposeGlyphs.ALERT_CIRCLE,
            backgroundColor = colors.errorContainer,
            foregroundColor = colors.onErrorContainer,
        )
    }
}

@Composable
internal fun ComposeInlineNoticeBox(
    message: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    glyph: Int = ComposeGlyphs.ALERT_TRIANGLE,
    backgroundColor: Color = colors.warningContainer,
    foregroundColor: Color = colors.onWarningContainer,
) {
    ComposeInlineNotice(
        message = message,
        colors = colors,
        textScale = textScale,
        styles = styles,
        modifier = modifier,
        glyph = glyph,
        backgroundColor = backgroundColor,
        foregroundColor = foregroundColor,
    )
}
