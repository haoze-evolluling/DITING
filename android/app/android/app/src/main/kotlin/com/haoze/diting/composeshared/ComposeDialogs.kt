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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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

/** 通用提示对话框（`CommonDialog`）。 */
@Composable
internal fun ComposeAlertDialog(
    dialog: ComposeNoticeDialog,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density.density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val buttonShape = shape
    val scrim = colors.scrim.copy(alpha = if (colors.brightnessDark) 0.48f else 0.2f)
    Box(
        Modifier
            .fillMaxSize()
            .background(scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    dialog.onDismiss?.invoke()
                    onDismiss()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(horizontal = ComposeTokens.DIALOG_INSET.dp)
                .widthIn(min = 280.dp, max = ComposeTokens.DIALOG_ALERT_WIDTH.dp)
                .clip(shape)
                .background(colors.floating)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            ComposeText(
                text = dialog.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = ComposeTokens.DIALOG_TEXT_INSET.dp,
                        top = ComposeTokens.DIALOG_TITLE_PADDING_TOP.dp,
                        end = ComposeTokens.DIALOG_TEXT_INSET.dp,
                    ),
                style = styles.cardTitle(textScale, colors.onSurface),
                maxLines = 2,
            )
            ComposeText(
                text = dialog.body,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = ComposeTokens.DIALOG_TEXT_INSET.dp,
                        top = 6.dp,
                        end = ComposeTokens.DIALOG_TEXT_INSET.dp,
                        bottom = ComposeTokens.DIALOG_CONTENT_PADDING_BOTTOM.dp,
                    ),
                style = styles.body(
                    textScale,
                    colors.onSurfaceVariant.copy(
                        alpha = if (colors.brightnessDark) 1f else 0.85f,
                    ),
                ),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        start = ComposeTokens.DIALOG_ACTION_INSET.dp,
                        end = ComposeTokens.DIALOG_ACTION_INSET.dp,
                        bottom = ComposeTokens.DIALOG_ACTION_INSET.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(
                    ComposeTokens.DIALOG_ACTION_GAP.dp,
                    Alignment.End,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dialog.cancelLabel != null) {
                    ComposeDialogButton(
                        label = dialog.cancelLabel,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        shape = buttonShape,
                        background = if (colors.brightnessDark) colors.inset else colors.block,
                        foreground = colors.onSurface,
                        strong = false,
                        onClick = {
                            dialog.onDismiss?.invoke()
                            onDismiss()
                        },
                    )
                }
                ComposeDialogButton(
                    label = dialog.confirmLabel,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    shape = buttonShape,
                    background = if (dialog.destructive) {
                        if (colors.brightnessDark) colors.inset else colors.block
                    } else {
                        colors.primary
                    },
                    foreground = when {
                        dialog.destructive -> colors.destructive
                        else -> colors.onPrimary
                    },
                    strong = !dialog.destructive,
                    onClick = {
                        dialog.onConfirm?.invoke()
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun ComposeDialogButton(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    shape: RoundedSuperellipseShape,
    background: Color,
    foreground: Color,
    strong: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(shape)
            .background(background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = foreground, bounded = true),
                onClick = onClick,
            )
            .heightIn(min = ComposeTokens.DIALOG_ACTION_HEIGHT.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        ComposeText(
            text = label,
            style = styles.body(textScale, foreground, strong = strong).let {
                if (strong) it else it.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(500))
            },
            maxLines = 1,
        )
    }
}
