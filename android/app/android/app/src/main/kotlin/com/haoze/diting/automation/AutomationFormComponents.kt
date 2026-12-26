package com.haoze.diting.automation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeDialogAction
import com.haoze.diting.composeshared.ComposeDialogActionKind
import com.haoze.diting.composeshared.ComposeDialogShell
import com.haoze.diting.composeshared.ComposeNoticeDialog
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens

@Composable
internal fun AutomationOutlinedField(
    value: String,
    onValueChange: (String) -> Unit,
    env: AutomationEnv,
    modifier: Modifier = Modifier,
    hint: String? = null,
    errorText: String? = null,
    autofocus: Boolean = false,
    maxLength: Int? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        com.haoze.diting.composeshared.RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) {
        if (autofocus) runCatching { focusRequester.requestFocus() }
    }
    val borderColor = when {
        errorText != null -> env.colors.error
        focused -> env.colors.primary
        else -> env.colors.outline
    }
    val borderWidth = if (focused || errorText != null) 2.dp else 1.dp
    Column(modifier.fillMaxWidth()) {
        BasicTextField(
            value = value,
            onValueChange = { next ->
                val filtered = if (maxLength != null) next.take(maxLength) else next
                if (filtered != value) onValueChange(filtered)
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            singleLine = true,
            textStyle = env.styles.body(env.textScale, env.colors.onSurface),
            cursorBrush = SolidColor(env.colors.primary),
            interactionSource = interaction,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = imeAction,
            ),
            keyboardActions = KeyboardActions(
                onDone = { if (onDone != null) onDone() else focusManager.clearFocus() },
                onNext = { if (onDone != null) onDone() },
            ),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(shape)
                        .border(borderWidth, borderColor, shape)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && hint != null) {
                        ComposeText(
                            text = hint,
                            style = env.styles.body(env.textScale, env.colors.onSurfaceVariant),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        if (errorText != null) {
            Spacer(Modifier.height(4.dp))
            ComposeText(
                text = errorText,
                modifier = Modifier.padding(horizontal = 14.dp),
                style = env.styles.supporting(env.textScale, env.colors.error),
            )
        }
    }
}

/** `ConfigFieldRow`：label 宽 76 + 12 间距，下方 88 缩进提示；字段为未填充描边框。 */
@Composable
internal fun AutomationConfigFieldRow(
    label: String,
    env: AutomationEnv,
    hint: String? = null,
    modifier: Modifier = Modifier,
    field: @Composable () -> Unit,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(76.dp)) {
                ComposeText(
                    text = label,
                    style = env.styles.rowTitle(env.textScale, env.colors.onSurface),
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) { field() }
        }
        if (hint != null) {
            Spacer(Modifier.height(4.dp))
            Box(Modifier.padding(start = 88.dp)) {
                ComposeText(
                    text = hint,
                    style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant),
                )
            }
        }
    }
}

@Composable
internal fun AutomationConfigRemoveButton(
    glyph: Int,
    tooltip: String?,
    env: AutomationEnv,
    onClick: () -> Unit,
) {
    ComposePlainIconButton(
        glyph = glyph,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        tooltip = tooltip,
        onClick = onClick,
        iconSize = 18f,
        buttonSize = 32f,
        tint = env.colors.error,
    )
}

@Composable
internal fun AutomationDialogTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    env: AutomationEnv,
    modifier: Modifier = Modifier,
    hint: String? = null,
    autofocus: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    sensitive: Boolean = false,
    maxLength: Int? = null,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        com.haoze.diting.composeshared.RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) {
        if (autofocus) runCatching { focusRequester.requestFocus() }
    }
    BasicTextField(
        value = value,
        onValueChange = { next ->
            val filtered = if (maxLength != null) next.take(maxLength) else next
            if (filtered != value) onValueChange(filtered)
        },
        modifier = modifier.fillMaxWidth().focusRequester(focusRequester),
        singleLine = true,
        textStyle = env.styles.body(env.textScale, env.colors.onSurface),
        cursorBrush = SolidColor(env.colors.primary),
        interactionSource = interaction,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            imeAction = ImeAction.Done,
            autoCorrectEnabled = !sensitive && keyboardType == KeyboardType.Text,
        ),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .background(env.colors.block)
                    .then(
                        if (focused) Modifier.border(2.dp, env.colors.primary, shape) else Modifier,
                    )
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    val placeholder = if (focused && hint != null) hint else label
                    ComposeText(
                        text = placeholder,
                        style = env.styles.body(env.textScale, env.colors.onSurfaceVariant),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            }
        },
    )
}

@Composable
internal fun AutomationDialogActionsLayout(
    actions: List<ComposeDialogAction>,
    render: @Composable () -> Unit,
) = render()

/** 带标题的输入对话框：底部取消/保存（保存禁用态与 Flutter 一致）。 */
@Composable
internal fun AutomationFieldsDialog(
    title: String,
    env: AutomationEnv,
    confirmLabel: String,
    cancelLabel: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    ComposeDialogShell(
        title = title,
        hasFields = true,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
internal fun AutomationConfirmDialog(
    title: String,
    body: String,
    cancelLabel: String,
    confirmLabel: String,
    env: AutomationEnv,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ComposeAlertDialog(
        dialog = ComposeNoticeDialog(
            title = title,
            body = body,
            confirmLabel = confirmLabel,
            cancelLabel = cancelLabel,
            destructive = true,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        ),
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        onDismiss = onDismiss,
    )
}

