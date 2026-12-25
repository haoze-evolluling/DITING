package com.haoze.diting.troubleshooting

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeFilledButton
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip

@Composable
internal fun ErrorReportSheetContent(
    state: TroubleshootingUiState,
    styles: ComposeTextStyles,
    onExport: (description: String, includeEvents: Boolean, onDone: (Boolean) -> Unit) -> Unit,
) {
    val colors = state.colors
    val textScale = state.textScale
    val strings = state.strings
    var description by remember { mutableStateOf("") }
    var includeEvents by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 24.dp),
    ) {
        ComposeText(
            text = strings.reportTitle,
            style = styles.pageTitle(textScale, colors.onSurface),
        )
        Spacer(Modifier.height(8.dp))
        ComposeText(
            text = strings.reportIntro,
            style = styles.supporting(textScale, colors.onSurfaceVariant),
        )
        Spacer(Modifier.height(18.dp))
        ComposeText(
            text = strings.reportDescription,
            style = styles.rowTitle(textScale, colors.onSurface),
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ComposeTokens.CORNER_STANDARD.dp))
                .background(colors.card)
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            BasicTextField(
                value = description,
                onValueChange = { if (it.length <= 1000) description = it },
                modifier = Modifier.fillMaxWidth(),
                textStyle = styles.body(textScale, colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                minLines = 3,
                maxLines = 5,
                decorationBox = { inner ->
                    Box {
                        if (description.isEmpty()) {
                            ComposeText(
                                text = strings.reportDescriptionHint,
                                style = styles.body(textScale, colors.onSurfaceVariant),
                            )
                        }
                        inner()
                    }
                },
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            ComposeText(
                text = "${description.length}/1000",
                style = styles.supporting(textScale, colors.onSurfaceVariant),
            )
        }
        Spacer(Modifier.height(12.dp))
        ComposeSwitchRow(
            title = strings.reportIncludeEvents,
            value = includeEvents,
            onChanged = if (busy) null else ({ includeEvents = it }),
            colors = colors,
            textScale = textScale,
            styles = styles,
            topRadius = 0f,
            bottomRadius = 0f,
            separatorVisible = false,
            leadingGlyph = ComposeGlyphs.LOGS,
            leadingIconSize = 20f,
            contentPaddingStart = 0f,
            contentPaddingEnd = 0f,
            rowClickable = false,
            backgroundColor = null,
        )
        Spacer(Modifier.height(18.dp))
        ComposeFilledButton(
            label = strings.reportExport,
            colors = colors,
            textScale = textScale,
            styles = styles,
            glyph = ComposeGlyphs.SEND,
            loading = busy,
            onClick = if (busy) {
                null
            } else {
                {
                    busy = true
                    onExport(description, includeEvents) { busy = false }
                }
            },
        )
    }
}
