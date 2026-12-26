package com.haoze.diting.composeshared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * `ListItem` + `ListRow` 的 Compose 复刻：左侧图标槽 24、图标与标题间距 16、
 * 右侧 trailing 与标题间距 16；行高与 Flutter 的 `listRowExtent` 一致。
 */
@Composable
internal fun ComposeListRow(
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingGlyph: Int? = null,
    leadingIconSize: Float = ComposeTokens.LIST_ROW_ICON_SIZE,
    leadingColor: Color = colors.onSurfaceVariant,
    leadingSlotWidth: Float = ComposeTokens.LIST_LEADING_SLOT_WIDTH,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onPressedChange: (Boolean) -> Unit = {},
    titleMaxLines: Int = 1,
    subtitleMaxLines: Int = 1,
    titleColor: Color? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    titleContent: (@Composable () -> Unit)? = null,
    subtitleContent: (@Composable () -> Unit)? = null,
    contentPaddingStart: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
    contentPaddingEnd: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
    verticalPadding: Float = ComposeTokens.LIST_ROW_VERTICAL_PADDING,
    backgroundColor: Color? = colors.card,
) {
    val density = LocalDensity.current
    val subtitleHasLatin = subtitle != null &&
        subtitle.any { it.code < 0x2E80 && it.isLetterOrDigit() }
    val hasSubtitle = subtitle != null || subtitleContent != null
    val rowHeight = if (hasSubtitle) {
        maxOf(
            ComposeTokens.LIST_ROW_MIN_HEIGHT,
            (ComposeTokens.ROW_TITLE_LEADING + ComposeTokens.SUPPORTING_LEADING +
                if (subtitleHasLatin) 1f else 0f) * textScale + 2 * verticalPadding,
        )
    } else {
        maxOf(
            ComposeTokens.LIST_ROW_MIN_HEIGHT,
            ComposeTokens.ROW_TITLE_LEADING * textScale + 2 * verticalPadding,
        )
    }
    val hasLeading = leadingContent != null || leadingGlyph != null
    // 分隔线起点对齐标题起点：有 leading 时越过图标槽与间距，无 leading 时即内容左内边距。
    val separatorStart = if (hasLeading) {
        contentPaddingStart + leadingSlotWidth + ComposeTokens.LIST_HORIZONTAL_TITLE_GAP
    } else {
        contentPaddingStart
    }
    ComposeListRowContainer(
        colors = colors,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        density = density.density,
        separatorStart = separatorStart,
        onPressedChange = onPressedChange,
        onClick = onClick,
        modifier = modifier,
        backgroundColor = backgroundColor,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = rowHeight.dp)
                .padding(
                    start = contentPaddingStart.dp,
                    end = contentPaddingEnd.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingContent != null) {
                Box(
                    Modifier.width(leadingSlotWidth.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    leadingContent()
                }
                Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            } else if (leadingGlyph != null) {
                Box(
                    Modifier.width(leadingSlotWidth.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    TablerIcon(
                        glyph = leadingGlyph,
                        size = leadingIconSize,
                        color = leadingColor,
                        styles = styles,
                    )
                }
                Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(vertical = verticalPadding.dp)
                    .then(
                        if (subtitleHasLatin) {
                            Modifier.offset(y = (-0.5f * textScale).dp)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                if (titleContent != null) {
                    titleContent()
                } else {
                    ComposeText(
                        text = title,
                        modifier = Modifier.offset(y = cjkRowTitleOffset(title, textScale)),
                        style = styles.rowTitle(textScale, titleColor ?: colors.onSurface),
                        maxLines = titleMaxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (subtitleContent != null) {
                    subtitleContent()
                } else if (subtitle != null) {
                    ComposeText(
                        text = subtitle,
                        style = styles.supporting(textScale, colors.onSurfaceVariant),
                        maxLines = subtitleMaxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(ComposeTokens.LIST_HORIZONTAL_TITLE_GAP.dp))
                trailing()
            }
        }
    }
}

/** 带右侧开关的列表行（`ListItem` + `CommonSwitch`）。 */
@Composable
internal fun ComposeSwitchRow(
    title: String,
    value: Boolean,
    onChanged: ((Boolean) -> Unit)?,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingGlyph: Int? = null,
    leadingSlotWidth: Float = ComposeTokens.LIST_LEADING_SLOT_WIDTH,
    leadingIconSize: Float = ComposeTokens.LIST_ROW_ICON_SIZE,
    leadingColor: Color = colors.onSurfaceVariant,
    subtitleMaxLines: Int = 1,
    contentPaddingStart: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
    contentPaddingEnd: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
    verticalPadding: Float = ComposeTokens.LIST_ROW_VERTICAL_PADDING,
    rowClickable: Boolean = true,
    onPressedChange: (Boolean) -> Unit = {},
    backgroundColor: Color? = colors.card,
) {
    ComposeListRow(
        title = title,
        subtitle = subtitle,
        subtitleMaxLines = subtitleMaxLines,
        colors = colors,
        textScale = textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        modifier = modifier,
        leadingGlyph = leadingGlyph,
        leadingSlotWidth = leadingSlotWidth,
        leadingIconSize = leadingIconSize,
        leadingColor = leadingColor,
        contentPaddingStart = contentPaddingStart,
        contentPaddingEnd = contentPaddingEnd,
        verticalPadding = verticalPadding,
        onPressedChange = onPressedChange,
        backgroundColor = backgroundColor,
        onClick = if (onChanged == null || !rowClickable) null else ({ onChanged(!value) }),
        trailing = {
            ComposeSwitch(
                value = value,
                colors = colors,
                onChanged = onChanged,
            )
        },
    )
}
