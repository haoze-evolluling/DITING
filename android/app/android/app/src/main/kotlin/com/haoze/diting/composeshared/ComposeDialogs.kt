package com.haoze.diting.composeshared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** 提示对话框内容。 */
internal data class ComposeNoticeDialog(
    val title: String,
    val body: String,
    val confirmLabel: String,
    val cancelLabel: String? = null,
    val destructive: Boolean = false,
    val onConfirm: (() -> Unit)? = null,
    val onDismiss: (() -> Unit)? = null,
)

internal data class ComposeBannerMessage(
    val id: Int,
    val text: String,
    val level: Int,
    val durationMillis: Long,
)

/** 顶栏提示条与长文案对话框的状态容器（对应 Flutter 的 `BannerHost` + `showAppSnack`）。 */
internal class ComposeNoticeState {
    var banner by mutableStateOf<ComposeBannerMessage?>(null)
    var dialog by mutableStateOf<ComposeNoticeDialog?>(null)
    var showBanner by mutableStateOf(false)
    private var nextId = 0

    fun showBannerMessage(text: String, level: Int, durationMillis: Long) {
        nextId += 1
        banner = ComposeBannerMessage(nextId, text, level, durationMillis)
        showBanner = true
    }

    fun showDialog(dialog: ComposeNoticeDialog) {
        this.dialog = dialog
    }
}

/** `showAppSnack`：短文案走顶部提示条，超过 15 个半角单元的文案改用对话框。 */
internal fun ComposeNoticeState.showAppSnack(
    message: String,
    levelTitles: Map<Int, String>,
    gotItLabel: String,
    level: Int = ComposeBannerLevel.INFO,
    durationMillis: Long = 4000L,
) {
    if (message.isEmpty()) return
    if (appTextFitsBanner(message)) {
        showBannerMessage(message, level, durationMillis)
    } else {
        showDialog(
            ComposeNoticeDialog(
                title = levelTitles[level] ?: levelTitles[ComposeBannerLevel.INFO] ?: "",
                body = message,
                confirmLabel = gotItLabel,
            ),
        )
    }
}

internal fun appTextDisplayWidth(text: String): Double {
    var width = 0.0
    for (rune in text.codePoints().toArray()) {
        width += if (isWideRune(rune)) 2 else 1
    }
    return width
}

internal fun appTextFitsBanner(text: String): Boolean = appTextDisplayWidth(text) <= 15.0

private fun isWideRune(rune: Int): Boolean =
    (rune in 0x1100..0x115F) ||
        (rune in 0x2E80..0xA4CF) ||
        (rune in 0xAC00..0xD7A3) ||
        (rune in 0xF900..0xFAFF) ||
        (rune in 0xFE30..0xFE4F) ||
        (rune in 0xFF00..0xFF60) ||
        (rune in 0xFFE0..0xFFE6) ||
        (rune in 0x1F300..0x1FAFF) ||
        (rune in 0x20000..0x3FFFD)

/** 顶部提示条（`BannerHost` 单条模式）。 */
@Composable
internal fun ComposeBanner(
    message: ComposeBannerMessage?,
    visible: Boolean,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topInset: Float,
    onHidden: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    AnimatedVisibility(
        visible = visible && message != null,
        enter = slideInVertically(tween(300)) { -it } + fadeIn(tween(200)),
        exit = slideOutVertically(tween(ComposeTokens.BANNER_EXIT_MILLIS)) { -it } +
            fadeOut(tween(ComposeTokens.BANNER_EXIT_MILLIS)),
        modifier = modifier,
    ) {
        val current = message ?: return@AnimatedVisibility
        val top = maxOf(topInset, 8f)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = top.dp, start = 8.dp, end = 8.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                Modifier
                    .widthIn(max = ComposeTokens.BANNER_MAX_WIDTH.dp)
                    .fillMaxWidth()
                    .heightIn(min = ComposeTokens.BANNER_MIN_HEIGHT.dp)
                    .clip(shape)
                    .background(colors.bannerFill(current.level))
                    .padding(
                        horizontal = ComposeTokens.BANNER_PADDING_H.dp,
                        vertical = ComposeTokens.BANNER_PADDING_V.dp,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                ComposeText(
                    text = current.text,
                    style = styles.body(textScale, colors.bannerContent(current.level), strong = true),
                    maxLines = 3,
                )
            }
        }
    }
    LaunchedEffect(message?.id, visible) {
        if (visible && message != null) {
            delay(message.durationMillis)
            onHidden()
        }
    }
}

internal enum class ComposeDialogActionKind { NEUTRAL, DEFAULT, DESTRUCTIVE }

internal data class ComposeDialogAction(
    val label: String,
    val kind: ComposeDialogActionKind = ComposeDialogActionKind.NEUTRAL,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
)

/**
 * `CommonDialog` 外框：超椭圆浮动卡片、可滚动内容、与 Flutter 自绘 `_AlertActions`
 * 一致的操作按钮布局（两个按钮能并排时各占一半，否则纵向堆叠，最后一个按钮在上）。
 */
@Composable
internal fun ComposeDialogShell(
    title: String,
    hasFields: Boolean,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onDismiss: (() -> Unit)?,
    actions: List<ComposeDialogAction> = emptyList(),
    width: Float? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val scrim = colors.scrim.copy(alpha = if (colors.brightnessDark) 0.48f else 0.2f)
    Box(
        Modifier
            .fillMaxSize()
            .background(scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onDismiss?.invoke() },
            )
            .windowInsetsPadding(WindowInsets.systemBars),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(horizontal = ComposeTokens.DIALOG_INSET.dp)
                .then(
                    if (width != null) {
                        Modifier.width(width.dp)
                    } else {
                        Modifier.widthIn(min = 280.dp, max = ComposeTokens.DIALOG_ALERT_WIDTH.dp)
                    },
                )
                .clip(shape)
                .background(colors.floating)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            val titleStyle = if (hasFields) {
                styles.body(textScale, colors.onSurface).copy(textAlign = TextAlign.Center)
            } else {
                styles.cardTitle(textScale, colors.onSurface)
            }
            if (trailing == null) {
                ComposeText(
                    text = title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = ComposeTokens.DIALOG_TEXT_INSET.dp,
                            top = ComposeTokens.DIALOG_TITLE_PADDING_TOP.dp,
                            end = ComposeTokens.DIALOG_TEXT_INSET.dp,
                        ),
                    style = titleStyle,
                    maxLines = 2,
                    softWrap = true,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            } else {
                // CommonDialog.trailing：标题与徽标同一行，徽标靠右垂直居中。
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = ComposeTokens.DIALOG_TEXT_INSET.dp,
                            top = ComposeTokens.DIALOG_TITLE_PADDING_TOP.dp,
                            end = ComposeTokens.DIALOG_TEXT_INSET.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ComposeText(
                        text = title,
                        modifier = Modifier.weight(1f),
                        style = titleStyle,
                        maxLines = 2,
                        softWrap = true,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    trailing()
                }
            }
            val contentInset = if (hasFields) {
                ComposeTokens.DIALOG_ACTION_INSET
            } else {
                ComposeTokens.DIALOG_TEXT_INSET
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        start = contentInset.dp,
                        top = if (hasFields) 16.dp else 6.dp,
                        end = contentInset.dp,
                        bottom = ComposeTokens.DIALOG_CONTENT_PADDING_BOTTOM.dp,
                    ),
            ) {
                content()
            }
            if (actions.isNotEmpty()) {
                ComposeDialogActions(
                    actions = actions,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    shape = shape,
                )
            }
        }
    }
}

@Composable
private fun ComposeDialogActions(
    actions: List<ComposeDialogAction>,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    shape: RoundedSuperellipseShape,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val bodyStyle = styles.body(textScale, colors.onSurface)
    val strongStyle = styles.body(textScale, colors.onSurface, strong = true)
    val actionGap = ComposeTokens.DIALOG_ACTION_GAP.dp
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(
                start = ComposeTokens.DIALOG_ACTION_INSET.dp,
                end = ComposeTokens.DIALOG_ACTION_INSET.dp,
                bottom = ComposeTokens.DIALOG_ACTION_INSET.dp,
            ),
    ) {
        val sideBySide = actions.size == 2 && actions.all { action ->
            val style = if (action.kind == ComposeDialogActionKind.DEFAULT) strongStyle else bodyStyle
            val textWidth = measurer.measure(
                text = AnnotatedString(action.label),
                style = style,
                maxLines = 1,
            ).size.width.toFloat()
            val intrinsic = textWidth + with(density) { 32.dp.toPx() }
            val half = (constraints.maxWidth - with(density) { actionGap.toPx() }) / 2f
            intrinsic <= half
        }
        if (sideBySide) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(actionGap),
            ) {
                for (action in actions) {
                    ComposeDialogButton(
                        action = action,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        shape = shape,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(actionGap),
            ) {
                // Flutter `_RenderAlertActions` 从最后一个按钮开始向下摆放。
                for (action in actions.asReversed()) {
                    ComposeDialogButton(
                        action = action,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        shape = shape,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposeDialogButton(
    action: ComposeDialogAction,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    shape: RoundedSuperellipseShape,
    modifier: Modifier = Modifier,
) {
    val neutralFill = if (colors.brightnessDark) colors.inset else colors.block
    val background = if (!action.enabled) {
        neutralFill
    } else {
        when (action.kind) {
            ComposeDialogActionKind.DEFAULT -> colors.primary
            else -> neutralFill
        }
    }
    val foreground: Color = if (!action.enabled) {
        colors.onSurface.copy(alpha = 0.38f)
    } else {
        when (action.kind) {
            ComposeDialogActionKind.DEFAULT -> colors.onPrimary
            ComposeDialogActionKind.DESTRUCTIVE -> colors.destructive
            ComposeDialogActionKind.NEUTRAL -> colors.onSurface
        }
    }
    val strong = action.kind == ComposeDialogActionKind.DEFAULT
    Box(
        modifier
            .clip(shape)
            .background(background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = foreground, bounded = true),
                enabled = action.enabled,
                onClick = action.onClick,
            )
            .heightIn(min = ComposeTokens.DIALOG_ACTION_HEIGHT.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        ComposeText(
            text = action.label,
            style = styles.body(textScale, foreground, strong = strong).let {
                if (strong) it else it.copy(fontWeight = FontWeight(500))
            },
            maxLines = 1,
        )
    }
}

/** 通用提示对话框（`CommonDialog` 的非输入形态）。 */
@Composable
internal fun ComposeAlertDialog(
    dialog: ComposeNoticeDialog,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onDismiss: () -> Unit,
) {
    val dismiss = {
        dialog.onDismiss?.invoke()
        onDismiss()
    }
    ComposeDialogShell(
        title = dialog.title,
        hasFields = false,
        colors = colors,
        textScale = textScale,
        styles = styles,
        onDismiss = dismiss,
        actions = buildList {
            if (dialog.cancelLabel != null) {
                add(
                    ComposeDialogAction(
                        label = dialog.cancelLabel,
                        kind = ComposeDialogActionKind.NEUTRAL,
                        onClick = dismiss,
                    ),
                )
            }
            add(
                ComposeDialogAction(
                    label = dialog.confirmLabel,
                    kind = if (dialog.destructive) {
                        ComposeDialogActionKind.DESTRUCTIVE
                    } else {
                        ComposeDialogActionKind.DEFAULT
                    },
                    onClick = {
                        dialog.onConfirm?.invoke()
                        dismiss()
                    },
                ),
            )
        },
    ) {
        ComposeText(
            text = dialog.body,
            modifier = Modifier.fillMaxWidth(),
            style = styles.body(
                textScale,
                colors.onSurfaceVariant.copy(
                    alpha = if (colors.brightnessDark) 1f else 0.85f,
                ),
            ).copy(textAlign = TextAlign.Start),
        )
    }
}
