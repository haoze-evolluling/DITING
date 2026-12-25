package com.haoze.diting.apprules

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeDialogAction
import com.haoze.diting.composeshared.ComposeDialogActionKind
import com.haoze.diting.composeshared.ComposeDialogShell
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles

/** 未保存更改确认对话框：取消 = 留在当前页；不保存/保存后离开。 */
@Composable
internal fun AppRulesUnsavedDialog(
    title: String,
    message: String,
    discardLabel: String,
    saveLabel: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onCancel: () -> Unit,
    onDiscard: () -> Unit,
    onSave: () -> Unit,
) {
    ComposeDialogShell(
        title = title,
        hasFields = false,
        colors = colors,
        textScale = textScale,
        styles = styles,
        onDismiss = onCancel,
        actions = listOf(
            ComposeDialogAction(
                label = discardLabel,
                kind = ComposeDialogActionKind.NEUTRAL,
                onClick = onDiscard,
            ),
            ComposeDialogAction(
                label = saveLabel,
                kind = ComposeDialogActionKind.DEFAULT,
                onClick = onSave,
            ),
        ),
    ) {
        ComposeText(
            text = message,
            modifier = Modifier.fillMaxWidth(),
            style = styles.body(
                textScale,
                colors.onSurfaceVariant.copy(
                    alpha = if (colors.brightnessDark) 1f else 0.85f,
                ),
            ),
        )
    }
}

/** 删除规则确认对话框（对应 Flutter `showDestructiveConfirm`）。 */
@Composable
internal fun AppRulesDeleteDialog(
    title: String,
    message: String,
    cancelLabel: String,
    confirmLabel: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    ComposeDialogShell(
        title = title,
        hasFields = false,
        colors = colors,
        textScale = textScale,
        styles = styles,
        onDismiss = onCancel,
        actions = listOf(
            ComposeDialogAction(
                label = cancelLabel,
                kind = ComposeDialogActionKind.NEUTRAL,
                onClick = onCancel,
            ),
            ComposeDialogAction(
                label = confirmLabel,
                kind = ComposeDialogActionKind.DESTRUCTIVE,
                onClick = onConfirm,
            ),
        ),
    ) {
        ComposeText(
            text = message,
            modifier = Modifier.fillMaxWidth(),
            style = styles.body(
                textScale,
                colors.onSurfaceVariant.copy(
                    alpha = if (colors.brightnessDark) 1f else 0.85f,
                ),
            ),
        )
    }
}
