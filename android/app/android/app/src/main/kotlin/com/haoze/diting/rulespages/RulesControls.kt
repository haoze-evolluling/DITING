package com.haoze.diting.rulespages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeFilledActionButton
import com.haoze.diting.composeshared.ComposeFilledField
import com.haoze.diting.composeshared.ComposeFilterPill
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeInlineNotice
import com.haoze.diting.composeshared.ComposeLabeledInputField
import com.haoze.diting.composeshared.ComposeMetaChip
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextActionButton
import com.haoze.diting.composeshared.ComposeTonalButton
import com.haoze.diting.composeshared.ComposeTonalChip
import com.haoze.diting.composeshared.ComposeTonalChipButton
import com.haoze.diting.composeshared.ComposeTokens

@Composable
internal fun RulesTextButton(
    label: String,
    env: RulesEnv,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    textStyle: TextStyle? = null,
    foregroundColor: Color? = null,
    glyph: Int? = null,
    glyphSize: Float = 18f,
    gap: Float = 8f,
    minWidth: Float = 64f,
    minHeight: Float = 40f,
    paddingH: Float = 12f,
) {
    ComposeTextActionButton(
        label = label,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        onClick = onClick,
        modifier = modifier,
        textStyle = textStyle,
        foregroundColor = foregroundColor,
        glyph = glyph,
        glyphSize = glyphSize,
        gap = gap,
        minWidth = minWidth,
        minHeight = minHeight,
        paddingH = paddingH,
    )
}

@Composable
internal fun RulesFilledButton(
    label: String,
    env: RulesEnv,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    glyph: Int? = null,
    minWidth: Float = 64f,
) {
    ComposeFilledActionButton(
        label = label,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        onClick = onClick,
        modifier = modifier,
        glyph = glyph,
        minWidth = minWidth,
    )
}

@Composable
internal fun RulesTonalButton(
    label: String,
    env: RulesEnv,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    background: Color = env.colors.card,
) {
    ComposeTonalButton(
        label = label,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        onClick = onClick,
        modifier = modifier,
        height = if (compact) 32f else ComposeTokens.TONAL_BUTTON_SECTION,
        background = background,
    )
}

@Composable
internal fun RulesChipRow(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(32.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = { content() },
    )
}

@Composable
internal fun RulesFilterPill(
    label: String,
    selected: Boolean,
    env: RulesEnv,
    onClick: () -> Unit,
    raisedColor: Color = env.colors.card,
) {
    ComposeFilterPill(
        label = label,
        selected = selected,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        onClick = onClick,
        raisedColor = raisedColor,
    )
}

@Composable
internal fun RulesTonalChipButton(
    label: String,
    env: RulesEnv,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Float? = 32f,
    color: Color = env.colors.block,
) {
    ComposeTonalChipButton(
        label = label,
        color = color,
        foregroundColor = env.colors.onSurfaceVariant,
        textScale = env.textScale,
        styles = env.styles,
        onClick = onClick,
        modifier = modifier,
        height = height,
    )
}

@Composable
internal fun RulesTonalChip(
    label: String,
    color: Color,
    foregroundColor: Color,
    env: RulesEnv,
    modifier: Modifier = Modifier,
) {
    ComposeTonalChip(
        label = label,
        color = color,
        foregroundColor = foregroundColor,
        textScale = env.textScale,
        styles = env.styles,
        modifier = modifier,
    )
}

@Composable
internal fun RulesMetaChip(
    label: String,
    env: RulesEnv,
    modifier: Modifier = Modifier,
) {
    ComposeMetaChip(
        label = label,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        modifier = modifier,
    )
}

@Composable
internal fun RulesLabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    env: RulesEnv,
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
    ComposeLabeledInputField(
        label = label,
        value = value,
        onValueChange = onValueChange,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        modifier = modifier,
        hint = hint,
        helper = helper,
        keyboardType = keyboardType,
        imeAction = imeAction,
        enabled = enabled,
        maxLength = maxLength,
        autofocus = autofocus,
        sensitive = sensitive,
        autocorrect = autocorrect,
        tabular = tabular,
        onSubmitted = onSubmitted,
    )
}

@Composable
internal fun RulesFilledField(
    value: String,
    onValueChange: (String) -> Unit,
    env: RulesEnv,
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
    ComposeFilledField(
        value = value,
        onValueChange = onValueChange,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        modifier = modifier,
        label = label,
        hint = hint,
        helper = helper,
        error = error,
        autofocus = autofocus,
        keyboardType = keyboardType,
        sensitive = sensitive,
        maxLength = maxLength,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        textStyle = textStyle,
        onSubmitted = onSubmitted,
        selectAll = selectAll,
        fieldPaddingH = fieldPaddingH,
        imeAction = imeAction,
    )
}

@Composable
internal fun RulesInlineNotice(
    message: String,
    env: RulesEnv,
    modifier: Modifier = Modifier,
    glyph: Int = ComposeGlyphs.ALERT_TRIANGLE,
    backgroundColor: Color = env.colors.warningContainer,
    foregroundColor: Color = env.colors.onWarningContainer,
) {
    ComposeInlineNotice(
        message = message,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        modifier = modifier,
        glyph = glyph,
        backgroundColor = backgroundColor,
        foregroundColor = foregroundColor,
    )
}

@Composable
internal fun RulesErrorNotice(
    message: String,
    env: RulesEnv,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        ComposeInlineNotice(
            message = message,
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
            glyph = ComposeGlyphs.ALERT_CIRCLE,
            backgroundColor = env.colors.errorContainer,
            foregroundColor = env.colors.onErrorContainer,
        )
    }
}

@Composable
internal fun RulesTextTrailing(
    text: String,
    env: RulesEnv,
    color: Color = env.colors.onSurfaceVariant,
) {
    ComposeText(
        text = text,
        style = env.styles.supporting(env.textScale, color),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
