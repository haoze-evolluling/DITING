package com.haoze.diting.configtransfer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeDialogAction
import com.haoze.diting.composeshared.ComposeDialogActionKind
import com.haoze.diting.composeshared.ComposeDialogShell
import com.haoze.diting.composeshared.ComposeMetaChip
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextInputDialog
import com.haoze.diting.composeshared.ComposeTextStyles

/** 列表里 `ListItem.input` 触发的数字输入对话框（`InputDialog`）。 */
internal data class ConfigTransferNumberDialog(
    val title: String,
    val initial: String,
    val suffix: String,
    val min: Int,
    val max: Int,
    val invalidMessage: String,
    val submitLabel: String,
    val cancelLabel: String,
    val onConfirm: (Int) -> Unit,
)

@Composable
internal fun ConfigTransferNumberInputDialog(
    dialog: ConfigTransferNumberDialog,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onDismiss: () -> Unit,
) {
    ComposeTextInputDialog(
        title = dialog.title,
        label = "",
        hint = "",
        helper = "",
        confirmLabel = dialog.submitLabel,
        cancelLabel = dialog.cancelLabel,
        colors = colors,
        textScale = textScale,
        styles = styles,
        initialValue = dialog.initial,
        suffix = dialog.suffix,
        maxLength = 3,
        keyboardType = KeyboardType.Number,
        autoFocus = false,
        validate = { raw ->
            val value = raw.toIntOrNull()
            if (value == null || value < dialog.min || value > dialog.max) {
                dialog.invalidMessage
            } else {
                null
            }
        },
        onConfirm = { raw ->
            val value = raw.toIntOrNull() ?: return@ComposeTextInputDialog
            onDismiss()
            dialog.onConfirm(value)
        },
        onDismiss = onDismiss,
    )
}

/** 导入/恢复结果对话框：标题右侧状态徽标 + 逐行明细 + 完成按钮。 */
@Composable
internal fun ConfigTransferImportResultDialog(
    dialog: ConfigTransferImportDialog,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onDismiss: () -> Unit,
) {
    ComposeDialogShell(
        title = dialog.title,
        hasFields = false,
        colors = colors,
        textScale = textScale,
        styles = styles,
        onDismiss = onDismiss,
        trailing = {
            ComposeMetaChip(
                label = dialog.statusLabel,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
        },
        actions = listOf(
            ComposeDialogAction(
                label = dialog.doneLabel,
                kind = ComposeDialogActionKind.DEFAULT,
                onClick = onDismiss,
            ),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (line in dialog.lines) {
                val style = when (line.style) {
                    "title" -> styles.rowTitle(textScale, colors.onSurface)
                    "supporting" -> styles.supporting(textScale, colors.onSurfaceVariant)
                    "errorSupporting" -> styles.supporting(textScale, colors.error)
                    else -> styles.body(textScale, colors.onSurface)
                }
                ComposeText(text = line.text, style = style)
            }
        }
    }
}
