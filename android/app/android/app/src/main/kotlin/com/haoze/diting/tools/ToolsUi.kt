package com.haoze.diting.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCheckbox
import com.haoze.diting.composeshared.ComposeChipRow
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeKeyValueRow
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSectionNote
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTonalButton
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.rootpages.RootScrollColumn

internal data class ToolsActions(
    val onBack: () -> Unit,
    val onAction: (String, Map<String, Any?>) -> Unit,
    val onOpenScreen: (String) -> Unit,
    val onRoute: (String) -> Unit,
    val onOpenUrl: (String) -> Unit,
)

@Composable
internal fun ToolSectionHeader(title: String, chrome: com.haoze.diting.composeshared.ComposePageChrome, styles: ComposeTextStyles) {
    ComposeSectionHeader(
        title = title,
        colors = chrome.colors,
        textScale = chrome.textScale,
        styles = styles,
    )
}

@Composable
internal fun ToolCard(
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit,
) {
    Box(modifier.padding(horizontal = 16.dp)) {
        ComposeCard(colors = chrome.colors, modifier = Modifier.fillMaxWidth(), padding = padding) {
            content()
        }
    }
}

@Composable
internal fun ToolFormSection(
    title: String,
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    styles: ComposeTextStyles,
    content: @Composable () -> Unit,
) {
    ToolSectionHeader(title, chrome, styles)
    ToolCard(chrome) { content() }
}

@Composable
internal fun ToolNote(
    text: String?,
    tone: Color?,
    glyph: Int?,
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    styles: ComposeTextStyles,
) {
    if (text.isNullOrEmpty()) return
    ComposeSectionNote(
        text = text,
        colors = chrome.colors,
        textScale = chrome.textScale,
        styles = styles,
        glyph = glyph,
        accent = tone,
    )
}

@Composable
internal fun ToolStatStrip(
    stats: List<ToolStat>,
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    styles: ComposeTextStyles,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        stats.forEachIndexed { index, stat ->
            if (index > 0) {
                Box(
                    Modifier
                        .width(1.dp)
                        .height(28.dp)
                        .background(colors.onSurface.copy(alpha = 0.12f)),
                )
            }
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    ComposeText(
                        text = stat.value,
                        style = styles.sectionTitle(textScale, stat.color ?: colors.onSurface),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (stat.unit != null) {
                        Spacer(Modifier.width(2.dp))
                        ComposeText(
                            text = stat.unit,
                            style = styles.caption(textScale, colors.onSurfaceVariant),
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                ComposeText(
                    text = stat.label,
                    style = styles.caption(textScale, colors.onSurfaceVariant),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

internal data class ToolStat(
    val label: String,
    val value: String,
    val unit: String? = null,
    val color: Color? = null,
)

@Composable
internal fun ToolKeyValue(
    label: String,
    value: String,
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    styles: ComposeTextStyles,
    tabular: Boolean = false,
) {
    Box(Modifier.padding(horizontal = 4.dp)) {
        ComposeKeyValueRow(
            label = label,
            value = value,
            colors = chrome.colors,
            textScale = chrome.textScale,
            styles = styles,
            tabular = tabular,
        )
    }
}

@Composable
internal fun ToolInputField(
    value: String,
    hint: String,
    glyph: Int,
    enabled: Boolean,
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    styles: ComposeTextStyles,
    onValueChange: (String) -> Unit,
    onSubmit: (() -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val colors = chrome.colors
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val shape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    Row(
        Modifier
            .padding(start = 12.dp, top = 10.dp, end = 12.dp, bottom = 10.dp)
            .fillMaxWidth()
            .height(56.dp)
            .clip(shape)
            .background(colors.block)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TablerIcon(
            glyph = glyph,
            size = 24f,
            color = colors.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f),
            styles = styles,
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                ComposeText(
                    text = hint,
                    style = styles.body(chrome.textScale, colors.onSurfaceVariant.copy(alpha = 0.6f)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle = styles.body(chrome.textScale, colors.onSurface),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onSubmit?.invoke() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun ToolOptionsRow(
    glyph: Int,
    title: String,
    currentLabel: String,
    options: List<Pair<String, String>>,
    enabled: Boolean,
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
) {
    val colors = chrome.colors
    ComposePopupMenuBox(
        items = options.map { (value, label) ->
            ComposeMenuItem(
                label = label,
                checked = label == currentLabel,
                onPressed = { if (enabled) onSelect(value) },
            )
        },
        colors = colors,
        textScale = chrome.textScale,
        styles = styles,
    ) { open ->
        ComposeListRow(
            title = title,
            colors = colors,
            textScale = chrome.textScale,
            styles = styles,
            topRadius = topRadius,
            bottomRadius = bottomRadius,
            separatorVisible = separatorVisible,
            leadingGlyph = glyph,
            onClick = if (enabled) open else null,
            onPressedChange = onPressedChange,
            trailing = {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = enabled,
                            onClick = open,
                        )
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ComposeText(
                        text = currentLabel,
                        style = styles.rowTitle(
                            chrome.textScale,
                            if (enabled) colors.onSurfaceVariant else colors.onSurface.copy(alpha = 0.38f),
                        ),
                        maxLines = 1,
                        modifier = Modifier.widthIn(max = 160.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    TablerIcon(
                        glyph = ComposeGlyphs.SELECTOR,
                        size = 18f,
                        color = if (enabled) colors.onSurfaceVariant else colors.onSurface.copy(alpha = 0.38f),
                        styles = styles,
                    )
                }
            },
        )
    }
}

@Composable
internal fun ToolCheckboxRow(
    glyph: Int,
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean,
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onToggle: () -> Unit,
) {
    val colors = chrome.colors
    ComposeListRow(
        title = title,
        subtitle = subtitle,
        colors = colors,
        textScale = chrome.textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        leadingGlyph = glyph,
        leadingIconSize = 20f,
        onClick = if (enabled) onToggle else null,
        onPressedChange = onPressedChange,
        trailing = {
            ComposeCheckbox(
                checked = checked,
                colors = colors,
                onChanged = if (enabled) { _: Boolean -> onToggle() } else null,
            )
        },
    )
}

@Composable
internal fun ToolViaTunnelRow(
    title: String,
    value: Boolean,
    enabled: Boolean,
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onChanged: (Boolean) -> Unit,
) {
    ComposeSwitchRow(
        title = title,
        value = value,
        onChanged = if (enabled) onChanged else null,
        colors = chrome.colors,
        textScale = chrome.textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        leadingGlyph = ComposeGlyphs.LINK,
        onPressedChange = onPressedChange,
    )
}

@Composable
internal fun ToolEmptyBody(
    glyph: Int,
    title: String,
    body: String,
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    styles: ComposeTextStyles,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TablerIcon(glyph = glyph, size = 28f, color = colors.primary, styles = styles)
        Spacer(Modifier.height(10.dp))
        ComposeText(
            text = title,
            style = styles.body(textScale, colors.onSurface, strong = true),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        ComposeText(
            text = body,
            style = styles.supporting(textScale, colors.onSurfaceVariant),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun ToolVerdict(
    glyph: Int,
    error: Boolean,
    title: String,
    detail: String,
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    styles: ComposeTextStyles,
) {
    val colors = chrome.colors
    val textScale = chrome.textScale
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TablerIcon(
            glyph = glyph,
            size = 22f,
            color = if (error) colors.error else colors.success,
            styles = styles,
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ComposeText(
                text = title,
                style = styles.rowTitle(textScale, colors.onSurface),
            )
            if (detail.isNotEmpty()) {
                ComposeText(
                    text = detail,
                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                )
            }
        }
    }
}

@Composable
internal fun ToolRunButton(
    glyph: Int,
    label: String,
    runningLabel: String,
    running: Boolean,
    enabled: Boolean,
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    styles: ComposeTextStyles,
    onPressed: () -> Unit,
) {
    Box(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
        ComposeTonalButton(
            label = if (running) runningLabel else label,
            colors = chrome.colors,
            textScale = chrome.textScale,
            styles = styles,
            glyph = glyph,
            onClick = if (running || !enabled) null else onPressed,
            modifier = Modifier.fillMaxWidth(),
            height = ComposeTokens.TONAL_BUTTON_SECTION,
            background = chrome.colors.card,
        )
    }
}

@Composable
internal fun ToolListItems(
    count: Int,
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    row: @Composable (
        index: Int,
        topRadius: Float,
        bottomRadius: Float,
        separatorVisible: Boolean,
        onPressedChange: (Boolean) -> Unit,
    ) -> Unit,
) {
    Box(modifier.padding(horizontal = 16.dp)) {
        ComposeCardList(
            count = count,
            colors = chrome.colors,
            row = { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                row(index, topRadius, bottomRadius, separatorVisible, onPressedChange)
            },
        )
    }
}

@Composable
internal fun ToolChip(
    label: String,
    background: Color,
    foreground: Color,
    styles: ComposeTextStyles,
    textScale: Float,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val shape = remember(density) {
        val r = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(r, r, r, r)
    }
    Box(
        Modifier
            .clip(shape)
            .background(background)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        ComposeText(
            text = label,
            style = styles.badge(textScale, foreground),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ToolSpacerEnd(chrome: com.haoze.diting.composeshared.ComposePageChrome) {
    Spacer(Modifier.height(24.dp))
}

