package com.haoze.diting.appearance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeOptionValueButton
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSwitch
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton

@Composable
internal fun AppearancePage(
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topInset: Float,
    listTopPadding: Float,
    bottomSpace: Float,
    onBack: () -> Unit,
    actions: (@Composable () -> Unit)? = null,
    showTopBar: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = listTopPadding.dp),
        ) {
            content()
            Spacer(Modifier.height(bottomSpace.dp))
        }
        if (showTopBar) {
            ComposeTopBar(
                title = title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                topInset = topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = true,
                onBack = onBack,
                actions = { actions?.invoke() },
            )
        }
    }
}

@Composable
internal fun AppearanceSectionHeader(
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    trailing: (@Composable () -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
) {
    ComposeSectionHeader(
        title = title,
        colors = colors,
        textScale = textScale,
        styles = styles,
        trailing = trailing,
        actions = actions,
    )
}

@Composable
internal fun AppearanceSection(
    title: String?,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    actions: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (title != null) {
            AppearanceSectionHeader(
                title = title,
                colors = colors,
                textScale = textScale,
                styles = styles,
                actions = actions,
            )
        }
        ComposeSectionCard {
            content()
        }
    }
}

@Composable
internal fun AppearanceNavRow(
    title: String,
    glyph: Int,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showChevron: Boolean = true,
    leadingColor: androidx.compose.ui.graphics.Color = colors.onSurfaceVariant,
    contentPaddingStart: Float = com.haoze.diting.composeshared.ComposeTokens.LIST_CONTENT_PADDING_H,
    contentPaddingEnd: Float = com.haoze.diting.composeshared.ComposeTokens.LIST_CONTENT_PADDING_H,
) {
    ComposeListRow(
        title = title,
        subtitle = subtitle,
        colors = colors,
        textScale = textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        modifier = modifier,
        leadingGlyph = glyph,
        leadingIconSize = com.haoze.diting.composeshared.ComposeTokens.LIST_ROW_ICON_SIZE,
        leadingColor = leadingColor,
        contentPaddingStart = contentPaddingStart,
        contentPaddingEnd = contentPaddingEnd,
        onPressedChange = onPressedChange,
        onClick = onClick,
        trailing = if (showChevron) {
            {
                TablerIcon(
                    glyph = ComposeGlyphs.CHEVRON_RIGHT,
                    size = com.haoze.diting.composeshared.ComposeTokens.LIST_CHEVRON_SIZE,
                    color = colors.onSurfaceVariant,
                    styles = styles,
                )
            }
        } else {
            null
        },
    )
}

@Composable
internal fun AppearanceToggleRow(
    title: String,
    value: Boolean,
    onChanged: ((Boolean) -> Unit)?,
    glyph: Int,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingColor: androidx.compose.ui.graphics.Color = colors.onSurfaceVariant,
    contentPaddingStart: Float = com.haoze.diting.composeshared.ComposeTokens.LIST_CONTENT_PADDING_H,
    contentPaddingEnd: Float = 8f,
) {
    ComposeListRow(
        title = title,
        subtitle = subtitle,
        colors = colors,
        textScale = textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        modifier = modifier,
        leadingGlyph = glyph,
        leadingIconSize = com.haoze.diting.composeshared.ComposeTokens.LIST_ROW_ICON_SIZE,
        leadingColor = leadingColor,
        contentPaddingStart = contentPaddingStart,
        contentPaddingEnd = contentPaddingEnd,
        onPressedChange = onPressedChange,
        onClick = onChanged?.let { { it(!value) } },
        trailing = {
            ComposeSwitch(
                value = value,
                colors = colors,
                onChanged = onChanged,
            )
        },
    )
}

@Composable
internal fun <T> AppearanceChoiceRow(
    title: String,
    glyph: Int,
    options: List<T>,
    value: T,
    optionLabel: (T) -> String,
    onSelected: (T) -> Unit,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    var openMenu by remember { mutableStateOf<(() -> Unit)?>(null) }
    ComposeListRow(
        title = title,
        subtitle = subtitle,
        colors = colors,
        textScale = textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        modifier = modifier,
        leadingGlyph = glyph,
        leadingIconSize = com.haoze.diting.composeshared.ComposeTokens.LIST_ROW_ICON_SIZE,
        contentPaddingEnd = 8f,
        onPressedChange = onPressedChange,
        onClick = { openMenu?.invoke() },
        trailing = {
            ComposePopupMenuBox(
                items = options.map { option ->
                    ComposeMenuItem(
                        label = optionLabel(option),
                        checked = option == value,
                        onPressed = { onSelected(option) },
                    )
                },
                colors = colors,
                textScale = textScale,
                styles = styles,
            ) { open ->
                openMenu = open
                ComposeOptionValueButton(
                    label = optionLabel(value),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    height = 40f,
                    iconSize = 20f,
                    onClick = open,
                )
            }
        },
    )
}

@Composable
internal fun AppearanceTopBarAction(
    glyph: Int,
    tooltip: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    TonalIconButton(
        glyph = glyph,
        iconSize = com.haoze.diting.composeshared.ComposeTokens.TONAL_BUTTON_BAR_ICON,
        colors = colors,
        textScale = textScale,
        styles = styles,
        tooltip = tooltip,
        onClick = onClick,
        enabled = enabled,
    )
}

@Composable
internal fun AppearanceSectionNote(
    text: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    com.haoze.diting.composeshared.ComposeSectionNote(
        text = text,
        colors = colors,
        textScale = textScale,
        styles = styles,
    )
}

@Composable
internal fun AppearanceLabeledTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    hint: String? = null,
    minLines: Int = 1,
    singleLine: Boolean = false,
    keyboardType: androidx.compose.ui.text.input.KeyboardType =
        androidx.compose.ui.text.input.KeyboardType.Text,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val shape = remember(density) {
        val radius = com.haoze.diting.composeshared.ComposeTokens.CORNER_STANDARD * density
        com.haoze.diting.composeshared.RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(modifier.fillMaxWidth()) {
        com.haoze.diting.composeshared.ComposeText(
            text = label,
            style = styles.rowTitle(textScale, colors.onSurface),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        androidx.compose.foundation.layout.Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.block)
                .then(
                    if (focused) {
                        Modifier.border(2.dp, colors.primary, shape)
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            if (value.isEmpty() && hint != null) {
                com.haoze.diting.composeshared.ComposeText(
                    text = hint,
                    style = styles.rowTitle(textScale, colors.onSurfaceVariant),
                    maxLines = 1,
                )
            }
            androidx.compose.foundation.text.BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = singleLine,
                minLines = if (singleLine) 1 else minLines,
                maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                textStyle = styles.rowTitle(textScale, colors.onSurface),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.primary),
                interactionSource = interaction,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = keyboardType,
                ),
            )
        }
    }
}

@Composable
internal fun AppearanceSliderRow(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    divisions: Int,
    formatValue: (Float) -> String,
    onChanged: (Float) -> Unit,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    glyph: Int? = null,
    isCustom: Boolean = false,
    customHint: String = "",
    onReset: (() -> Unit)? = null,
    contentPaddingTop: Float = 10f,
    contentPaddingBottom: Float = 6f,
    contentPaddingEnd: Float = 16f,
    sliderEndPadding: Float = 0f,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    com.haoze.diting.composeshared.ComposeListRowContainer(
        colors = colors,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        density = density,
        onPressedChange = onPressedChange,
        modifier = modifier,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    top = contentPaddingTop.dp,
                    end = contentPaddingEnd.dp,
                    bottom = contentPaddingBottom.dp,
                ),
        ) {
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
            ) {
                if (glyph != null) {
                    TablerIcon(
                        glyph = glyph,
                        size = 20f,
                        color = colors.onSurfaceVariant,
                        styles = styles,
                    )
                }
                com.haoze.diting.composeshared.ComposeText(
                    text = label,
                    modifier = Modifier.weight(1f),
                    style = styles.rowTitle(textScale, colors.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                com.haoze.diting.composeshared.ComposeText(
                    text = if (isCustom) {
                        formatValue(value)
                    } else if (customHint.isNotEmpty()) {
                        "$customHint · ${formatValue(value)}"
                    } else {
                        formatValue(value)
                    },
                    style = styles.supporting(textScale, colors.onSurfaceVariant).copy(
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )
                if (onReset != null) {
                    if (isCustom) {
                        Box(
                            Modifier
                                .clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null,
                                    onClick = onReset,
                                )
                                .size(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TablerIcon(
                                glyph = ComposeGlyphs.RESTORE,
                                size = 18f,
                                color = colors.primary,
                                styles = styles,
                            )
                        }
                    } else {
                        Spacer(Modifier.size(32.dp))
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            com.haoze.diting.composeshared.ComposeSlider(
                value = value,
                min = min,
                max = max,
                divisions = divisions,
                onChanged = onChanged,
                colors = colors,
                modifier = if (sliderEndPadding > 0f) {
                    Modifier.padding(end = sliderEndPadding.dp)
                } else {
                    Modifier
                },
            )
        }
    }
}
