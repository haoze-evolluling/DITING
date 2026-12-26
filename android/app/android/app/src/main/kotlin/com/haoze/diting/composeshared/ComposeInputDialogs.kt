package com.haoze.diting.composeshared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

/** 对话框文本输入 [CommonDialog] (hasFields=true) 的 Compose 复刻。 */
@Composable
internal fun ComposeTextInputDialog(
    title: String,
    label: String,
    hint: String,
    helper: String,
    confirmLabel: String,
    cancelLabel: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    helperMaxLines: Int = 2,
    maxLength: Int? = null,
    validate: (String) -> String? = { null },
    note: String? = null,
    initialValue: String = "",
    suffix: String? = null,
    digitsOnly: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    autoFocus: Boolean = true,
    /** `AppTextField`（无显式 style）使用 body 角色，而 `InputDialog` 使用 input/rowTitle 角色。 */
    bodyFieldStyle: Boolean = false,
    /** 与 Flutter 文本框 `onChanged` 清除旧错误一致：输入时清空而非立即重新校验。 */
    clearErrorOnEdit: Boolean = false,
    /** 字段上方的可选内容（如分段选择器），与字段间距 12dp。 */
    header: (@Composable () -> Unit)? = null,
    fieldPaddingH: Float = 14f,
    selectAll: Boolean = false,
    resetValue: String? = null,
    resetLabel: String = "",
    singleLine: Boolean = true,
) {
    var fieldValue by remember {
        mutableStateOf(
            TextFieldValue(
                initialValue,
                selection = if (selectAll) {
                    TextRange(0, initialValue.length)
                } else {
                    TextRange(initialValue.length)
                },
            ),
        )
    }
    val value = fieldValue.text
    var error by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val density = LocalDensity.current
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    fun submit() {
        val text = value.trim()
        val message = validate(text)
        if (message != null) {
            error = message
            return
        }
        if (text.isEmpty()) return
        onConfirm(text)
    }
    LaunchedEffect(Unit) {
        if (autoFocus || selectAll) runCatching { focusRequester.requestFocus() }
    }
    ComposeDialogShell(
        title = title,
        hasFields = true,
        colors = colors,
        textScale = textScale,
        styles = styles,
        onDismiss = onDismiss,
        actions = listOf(
            if (resetValue != null && value != resetValue) {
                ComposeDialogAction(
                    label = resetLabel,
                    kind = ComposeDialogActionKind.NEUTRAL,
                    onClick = { onConfirm(resetValue) },
                )
            } else {
                ComposeDialogAction(
                    label = cancelLabel,
                    kind = ComposeDialogActionKind.NEUTRAL,
                    onClick = onDismiss,
                )
            },
            ComposeDialogAction(
                label = confirmLabel,
                kind = ComposeDialogActionKind.DEFAULT,
                onClick = { submit() },
            ),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.fillMaxWidth()) {
                if (header != null) {
                    header()
                    Spacer(Modifier.height(12.dp))
                }
                BasicTextField(
                    value = fieldValue,
                    onValueChange = { next ->
                        val filtered = when {
                            digitsOnly -> next.text.filter { it.isDigit() }.let {
                                if (maxLength != null) it.take(maxLength) else it
                            }
                            maxLength != null -> next.text.take(maxLength)
                            else -> next.text
                        }
                        fieldValue = if (filtered == next.text) {
                            next
                        } else {
                            TextFieldValue(filtered, selection = TextRange(filtered.length))
                        }
                        // 与 Flutter `AutovalidateMode.onUserInteraction` 一致：报错后输入时重新校验；
                        // 显式请求时按表单原实现直接清除旧错误。
                        if (error != null) {
                            error = if (clearErrorOnEdit) null else validate(filtered.trim())
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .focusRequester(focusRequester)
                        .semantics { contentDescription = label },
                    singleLine = singleLine,
                    textStyle = if (bodyFieldStyle) {
                        styles.body(textScale, colors.onSurface)
                    } else {
                        styles.rowTitle(textScale, colors.onSurface)
                    },
                    cursorBrush = SolidColor(colors.primary),
                    interactionSource = interaction,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = keyboardType,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    decorationBox = { inner ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(shape)
                                .background(if (colors.brightnessDark) colors.inset else colors.block)
                                .then(
                                    if (focused) {
                                        Modifier.border(2.dp, colors.primary, shape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = fieldPaddingH.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (value.isEmpty() && hint.isNotEmpty()) {
                                    ComposeText(
                                        text = hint,
                                        style = if (bodyFieldStyle) {
                                            styles.body(textScale, colors.onSurfaceVariant)
                                        } else {
                                            styles.rowTitle(textScale, colors.onSurfaceVariant)
                                        },
                                        maxLines = 1,
                                    )
                                }
                                inner()
                            }
                            if (!suffix.isNullOrEmpty()) {
                                ComposeText(
                                    text = suffix,
                                    style = styles.body(textScale, colors.onSurfaceVariant),
                                    maxLines = 1,
                                )
                            }
                        }
                    },
                )
                if (helper.isNotEmpty()) {
                    Box(Modifier.padding(start = 14.dp, top = 4.dp, end = 14.dp)) {
                        ComposeText(
                            text = helper,
                            style = styles.supporting(textScale, colors.onSurfaceVariant),
                            maxLines = helperMaxLines,
                        )
                    }
                }
            }
            error?.let { message ->
                ComposeText(
                    text = message,
                    style = styles.supporting(textScale, colors.error),
                )
            }
            if (!note.isNullOrEmpty()) {
                ComposeText(
                    text = note,
                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                )
            }
        }
    }
}

/** 展示只读文本并提供复制/关闭操作的对话框（CA 指纹与 PEM）。 */
@Composable
internal fun ComposeCopyTextDialog(
    title: String,
    text: String,
    copyLabel: String,
    closeLabel: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    scrollable: Boolean,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    ComposeDialogShell(
        title = title,
        hasFields = false,
        colors = colors,
        textScale = textScale,
        styles = styles,
        onDismiss = onDismiss,
        actions = listOf(
            ComposeDialogAction(
                label = copyLabel,
                kind = ComposeDialogActionKind.NEUTRAL,
                onClick = onCopy,
            ),
            ComposeDialogAction(
                label = closeLabel,
                kind = ComposeDialogActionKind.DEFAULT,
                onClick = onDismiss,
            ),
        ),
    ) {
        val body = @Composable {
            ComposeText(
                text = text,
                style = styles.code(textScale, colors.onSurface),
                softWrap = true,
            )
        }
        if (scrollable) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                body()
            }
        } else {
            Box(Modifier.fillMaxWidth()) { body() }
        }
    }
}
