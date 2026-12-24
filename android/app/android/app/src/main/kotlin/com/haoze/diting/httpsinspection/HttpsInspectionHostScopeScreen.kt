package com.haoze.diting.httpsinspection

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSectionNote
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import kotlin.math.roundToInt

internal enum class HttpsNoteTone { NEUTRAL, SUCCESS, WARNING, ERROR }

internal data class HttpsHostFeedback(
    val text: String,
    val tone: HttpsNoteTone,
    val glyph: Int,
)

internal data class HttpsHostScopeActions(
    val onBack: () -> Unit,
    val onAdd: () -> Unit,
    val onDelete: (String) -> Unit,
    val onReorder: (Int, Int) -> Unit,
)

@Composable
internal fun HttpsInspectionHostScopeScreen(
    state: HttpsInspectionUiState,
    rules: List<String>,
    feedback: HttpsHostFeedback?,
    applying: Boolean,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: HttpsHostScopeActions,
) {
    val strings = state.strings
    val textScale = state.textScale
    val scrollState = rememberScrollState()
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = state.listTopPadding.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            val addAction: @Composable () -> Unit = {
                if (applying) {
                    Box(
                        Modifier
                            .size(ComposeTokens.TONAL_BUTTON_SECTION.dp)
                            .clip(CircleShape)
                            .background(colors.card),
                        contentAlignment = Alignment.Center,
                    ) {
                        ComposeCircleLoading(
                            color = colors.onSurface,
                            size = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        )
                    }
                } else {
                    TonalIconButton(
                        glyph = ComposeGlyphs.PLUS,
                        iconSize = ComposeTokens.TONAL_BUTTON_SECTION_ICON,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        tooltip = strings.hostScopeAddTitle,
                        onClick = actions.onAdd,
                        buttonSize = ComposeTokens.TONAL_BUTTON_SECTION,
                    )
                }
            }
            if (rules.isEmpty()) {
                ComposeSectionHeader(
                    title = strings.hostScopeTitle(0),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    actions = addAction,
                )
                ComposeSectionCard {
                    ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        ComposeListRow(
                            title = strings.hostScopeEmpty,
                            subtitle = strings.hostScopeEmptySubtitle,
                            leadingGlyph = ComposeGlyphs.INFO_CIRCLE,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            subtitleMaxLines = 2,
                            onPressedChange = onPressedChange,
                        )
                    }
                }
            } else {
                ComposeSectionHeader(
                    title = strings.hostScopeTitle(rules.size),
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    actions = addAction,
                )
                HostScopeRuleList(
                    state = state,
                    rules = rules,
                    colors = colors,
                    styles = styles,
                    actions = actions,
                )
            }
            if (feedback != null) {
                ComposeSectionNote(
                    text = feedback.text,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    glyph = feedback.glyph,
                    accent = when (feedback.tone) {
                        HttpsNoteTone.NEUTRAL -> null
                        HttpsNoteTone.SUCCESS -> colors.success
                        HttpsNoteTone.WARNING -> colors.warning
                        HttpsNoteTone.ERROR -> colors.error
                    },
                )
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = strings.hostScopePageTitle,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = state.showBack,
            onBack = actions.onBack,
        )
    }
}

@Composable
private fun HostScopeRuleList(
    state: HttpsInspectionUiState,
    rules: List<String>,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: HttpsHostScopeActions,
) {
    val strings = state.strings
    val textScale = state.textScale
    val density = LocalDensity.current
    val rowHeightPx = with(density) { ComposeTokens.twoLineRowHeight(textScale).dp.toPx() }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    Box(Modifier.padding(horizontal = ComposeTokens.LIST_CONTENT_PADDING_H.dp)) {
        ComposeCardList(count = rules.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
            val rule = rules[index]
            val excluded = rule.startsWith("!") || rule.startsWith("-") || rule.startsWith("@@")
            val targetIndex = if (draggingIndex >= 0) {
                (draggingIndex + (dragOffset / rowHeightPx).roundToInt())
                    .coerceIn(0, rules.lastIndex)
            } else {
                draggingIndex
            }
            val shift = when {
                draggingIndex < 0 || index == draggingIndex -> 0f
                draggingIndex < targetIndex && index in (draggingIndex + 1)..targetIndex -> -rowHeightPx
                draggingIndex > targetIndex && index in targetIndex until draggingIndex -> rowHeightPx
                else -> 0f
            }
            ComposeListRow(
                title = rule,
                subtitle = if (excluded) strings.hostScopeExcludeSubtitle else strings.hostScopeRowSubtitle,
                leadingGlyph = if (excluded) ComposeGlyphs.BAN else ComposeGlyphs.ROUTE,
                leadingIconSize = ComposeTokens.LIST_ROW_ICON_SIZE,
                colors = colors,
                textScale = textScale,
                styles = styles,
                topRadius = topRadius,
                bottomRadius = bottomRadius,
                separatorVisible = separatorVisible,
                titleMaxLines = 1,
                subtitleMaxLines = 2,
                contentPaddingStart = 16f,
                contentPaddingEnd = 4f,
                onPressedChange = onPressedChange,
                modifier = Modifier
                    .zIndex(if (draggingIndex == index) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (draggingIndex == index) dragOffset else shift
                        if (draggingIndex == index) {
                            scaleX = 1.02f
                            scaleY = 1.02f
                        }
                    },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ComposePlainIconButton(
                            glyph = ComposeGlyphs.TRASH,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            tooltip = strings.delete,
                            iconSize = ComposeTokens.LIST_ROW_ICON_SIZE,
                            onClick = { actions.onDelete(rule) },
                        )
                        Box(
                            Modifier
                                .size(48.dp)
                                .pointerInput(index, rules) {
                                    detectDragGestures(
                                        onDragStart = {
                                            draggingIndex = index
                                            dragOffset = 0f
                                        },
                                        onDragEnd = {
                                            val target = (index + (dragOffset / rowHeightPx).roundToInt())
                                                .coerceIn(0, rules.lastIndex)
                                            val from = draggingIndex
                                            draggingIndex = -1
                                            dragOffset = 0f
                                            if (from >= 0 && target != from) {
                                                actions.onReorder(from, target)
                                            }
                                        },
                                        onDragCancel = {
                                            draggingIndex = -1
                                            dragOffset = 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            TablerIcon(
                                glyph = ComposeGlyphs.GRIP_VERTICAL,
                                size = 24f,
                                color = colors.onSurfaceVariant,
                                styles = styles,
                            )
                        }
                    }
                },
            )
        }
    }
}
