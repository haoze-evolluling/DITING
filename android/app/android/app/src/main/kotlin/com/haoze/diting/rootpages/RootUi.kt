package com.haoze.diting.rootpages

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeNullStatus
import com.haoze.diting.composeshared.ComposeSectionNote
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextButton
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ComposeTonalButton
import com.haoze.diting.composeshared.ComposeEmptyIllustration
import com.haoze.diting.composeshared.TablerIcon

internal fun Any?.asMap(): Map<String, Any?> =
    (this as? Map<*, *>)?.entries?.associate { (it.key?.toString() ?: "") to it.value } ?: emptyMap()

internal fun Map<String, Any?>.obj(key: String): Map<String, Any?> = this[key].asMap()

internal fun Map<String, Any?>.arr(key: String): List<Any?> = (this[key] as? List<*>) ?: emptyList()

internal fun Map<String, Any?>.arrObj(key: String): List<Map<String, Any?>> =
    arr(key).map { it.asMap() }

internal fun Map<String, Any?>.str(key: String, def: String = ""): String =
    this[key] as? String ?: def

internal fun Map<String, Any?>.optStr(key: String): String? = this[key] as? String

internal fun Map<String, Any?>.bool(key: String, def: Boolean = false): Boolean =
    this[key] as? Boolean ?: def

internal fun Map<String, Any?>.int(key: String, def: Int = 0): Int =
    (this[key] as? Number)?.toInt() ?: def

internal fun Map<String, Any?>.float(key: String, def: Float = 0f): Float =
    (this[key] as? Number)?.toFloat() ?: def

internal fun Map<String, Any?>.strings(): Map<String, String> {
    val map = obj("strings")
    val out = HashMap<String, String>(map.size)
    for ((key, value) in map) if (value is String) out[key] = value
    return out
}

internal fun Map<String, Any?>.glyph(key: String, def: Int = ComposeGlyphs.INFO_CIRCLE): Int =
    (this[key] as? Number)?.toInt() ?: def

internal fun ComposeColors.roleColor(token: String?, fallback: Color = onSurface): Color =
    when (token) {
        "primary" -> primary
        "onPrimary" -> onPrimary
        "primaryContainer" -> primaryContainer
        "onPrimaryContainer" -> onPrimaryContainer
        "secondary" -> secondary
        "tertiary" -> tertiary
        "error" -> error
        "onError" -> onError
        "errorContainer" -> errorContainer
        "onErrorContainer" -> onErrorContainer
        "success" -> success
        "successContainer" -> successContainer
        "warning" -> warning
        "warningContainer" -> warningContainer
        "onWarningContainer" -> onWarningContainer
        "onSurface" -> onSurface
        "onSurfaceVariant" -> onSurfaceVariant
        "muted" -> onSurfaceVariant
        "outline" -> outline
        "card" -> card
        "block" -> block
        "inset" -> inset
        else -> fallback
    }

/** 原生根级页面的统一容器：主题背景 + 浮动顶栏 + 内容。 */
@Composable
internal fun RootPageScaffold(
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    title: String,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onTitleClick: (() -> Unit)? = null,
    titleTextStyle: androidx.compose.ui.text.TextStyle? = null,
    actions: @Composable () -> Unit = {},
    topBar: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = chrome.colors
    BackHandler(onBack = onBack)
    Box(modifier.fillMaxSize().background(colors.page)) {
        content()
        if (topBar != null) {
            Box(Modifier.align(Alignment.TopCenter)) { topBar() }
        } else {
            ComposeTopBar(
                title = title,
                colors = colors,
                textScale = chrome.textScale,
                styles = styles,
                topInset = chrome.topInset,
                modifier = Modifier.align(Alignment.TopCenter),
                showBack = chrome.showBack,
                onBack = onBack,
                onTitleClick = onTitleClick,
                titleTextStyle = titleTextStyle,
                actions = actions,
            )
        }
    }
}

/** 可垂直滚动的页面内容（预留顶栏与底部安全间距）。 */
@Composable
internal fun RootScrollColumn(
    chrome: com.haoze.diting.composeshared.ComposePageChrome,
    modifier: Modifier = Modifier,
    bottomExtra: Float = 0f,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = chrome.listTopPadding.dp)
            .padding(bottom = (chrome.bottomInset + 24f + bottomExtra).dp),
        content = content,
    )
}

/** 通用卡片（`CommonCard`）外包 16/10/16 边距，与服务器页 `ServerSectionCard` 一致。 */
@Composable
internal fun RootSectionCard(
    colors: ComposeColors,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxWidth().padding(start = 16.dp, top = 10.dp, end = 16.dp)) {
        ComposeCard(
            colors = colors,
            modifier = Modifier.fillMaxWidth(),
            padding = padding,
            onClick = onClick,
        ) {
            content()
        }
    }
}

@Composable
internal fun RootErrorCard(
    message: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    onRetry: (() -> Unit)? = null,
    retryLabel: String? = null,
) {
    Box(Modifier.fillMaxWidth().padding(start = 16.dp, top = 10.dp, end = 16.dp)) {
        ComposeCard(
            colors = colors,
            modifier = Modifier.fillMaxWidth(),
            padding = PaddingValues(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                TablerIcon(
                    glyph = ComposeGlyphs.ALERT_CIRCLE,
                    size = 20f,
                    color = colors.error,
                    styles = styles,
                )
                ComposeText(
                    text = message,
                    modifier = Modifier.weight(1f),
                    style = styles.supporting(textScale, colors.error),
                )
                if (onRetry != null) {
                    if (retryLabel != null) {
                        ComposeTextButton(
                            label = retryLabel,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            onClick = onRetry,
                        )
                    } else {
                        TablerIcon(
                            glyph = ComposeGlyphs.REFRESH,
                            size = 18f,
                            color = colors.primary,
                            styles = styles,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RootLoading(colors: ComposeColors, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        com.haoze.diting.composeshared.ComposeCircleLoading(color = colors.primary)
    }
}

@Composable
internal fun RootEmptyState(
    label: String,
    description: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    ComposeNullStatus(
        label = label,
        description = description.ifEmpty { null },
        colors = colors,
        textScale = textScale,
        styles = styles,
        modifier = modifier,
        illustration = ComposeEmptyIllustration.DATA,
        action = if (onRetry == null) null else {
            {
                ComposeTonalButton(
                    label = "重试",
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onClick = onRetry,
                )
            }
        },
    )
}

@Composable
internal fun RootNote(
    text: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    glyph: Int? = null,
    color: Color? = null,
) {
    if (text.isEmpty()) return
    ComposeSectionNote(
        text = text,
        colors = colors,
        textScale = textScale,
        styles = styles,
        glyph = glyph,
        accent = color,
    )
}

@Composable
internal fun RootDivider(colors: ComposeColors, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(1.dp)
            .background(colors.onSurface.copy(alpha = 0.08f)),
    )
}

/** 小号图标按钮（36dp）与并排分组容器。 */
@Composable
internal fun RootSectionIconButton(
    glyph: Int,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    background: Color? = null,
) {
    Box(
        modifier
            .size(ComposeTokens.TONAL_BUTTON_SECTION.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .then(if (background != null) Modifier.background(background) else Modifier)
            .clickable(
                interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = androidx.compose.material3.ripple(bounded = true),
                enabled = onClick != null,
                onClick = { onClick?.invoke() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        TablerIcon(
            glyph = glyph,
            size = ComposeTokens.TONAL_BUTTON_SECTION_ICON,
            color = when {
                selected -> colors.onPrimary
                onClick == null -> colors.onSurface.copy(alpha = 0.38f)
                else -> colors.onSurface
            },
            styles = styles,
        )
    }
}

@Composable
internal fun RootSectionButtonGroup(
    colors: ComposeColors,
    styles: ComposeTextStyles,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Row(
        modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(percent = 50))
            .background(colors.card),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        content()
    }
}

@Composable
internal fun RootKeyValueCard(
    rows: List<Pair<String, String>>,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    textScale: Float,
    tabular: Boolean = true,
) {
    ComposeCard(
        colors = colors,
        modifier = Modifier.fillMaxWidth(),
        padding = PaddingValues(vertical = 6.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            for ((label, value) in rows) {
                com.haoze.diting.composeshared.ComposeKeyValueRow(
                    label = label,
                    value = value,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    tabular = tabular,
                )
            }
        }
    }
}

internal fun asMapOf(value: Any?): Map<String, Any?> = value.asMap()

internal fun parseDock(raw: Any?): List<com.haoze.diting.composeshared.ComposeDockDestination> {
    val list = raw as? List<*> ?: return emptyList()
    return list.mapNotNull { entry ->
        val item = entry as? Map<*, *> ?: return@mapNotNull null
        com.haoze.diting.composeshared.ComposeDockDestination(
            key = item["key"]?.toString() ?: "",
            label = item["label"]?.toString() ?: "",
            glyph = (item["glyph"] as? Number)?.toInt() ?: 0,
            filledGlyph = (item["filledGlyph"] as? Number)?.toInt(),
        )
    }
}

internal fun selectedDockIndex(dock: List<com.haoze.diting.composeshared.ComposeDockDestination>, selectedKey: String): Int {
    val index = dock.indexOfFirst { it.key == selectedKey }
    return index
}
