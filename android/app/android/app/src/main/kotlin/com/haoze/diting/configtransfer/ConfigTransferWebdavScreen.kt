package com.haoze.diting.configtransfer

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeFormRow
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeSecretTextFieldRow
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextFieldRow
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ComposeTonalButton
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton

internal data class ConfigTransferWebdavActions(
    val onBack: () -> Unit,
    val onServerChange: (String) -> Unit,
    val onUsernameChange: (String) -> Unit,
    val onPasswordChange: (String) -> Unit,
    val onPathChange: (String) -> Unit,
    val onTest: () -> Unit,
    val onUpload: () -> Unit,
    val onDownload: () -> Unit,
    val onReset: () -> Unit,
)

@Composable
internal fun ConfigTransferWebdavScreen(
    state: ConfigTransferUiState,
    busy: Boolean,
    server: String,
    username: String,
    password: String,
    path: String,
    colors: ComposeColors,
    styles: ComposeTextStyles,
    actions: ConfigTransferWebdavActions,
) {
    val strings = state.strings
    val textScale = state.textScale
    val snapshot = state.state
    val status = snapshot.davStatus
    val configured = server.isNotEmpty() && username.isNotEmpty()
    val canTransfer = status == "connected" && !busy
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize().background(colors.page)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(top = state.listTopPadding.dp),
        ) {
            Box(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) {
                DavStatusCard(
                    status = status,
                    message = snapshot.davMessage,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    strings = strings,
                )
            }
            Box(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) {
                val blockColors = colors.copy(card = colors.block)
                ComposeCard(
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                    padding = PaddingValues(4.dp),
                ) {
                    ComposeCardList(count = 4, colors = blockColors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        when (index) {
                            0 -> FieldRow(
                                rowColors = if (status == "failed" && server.isEmpty()) {
                                    blockColors.copy(card = colors.errorContainer)
                                } else {
                                    blockColors
                                },
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                            ) {
                                ComposeTextFieldRow(
                                    title = strings.webdavServer,
                                    value = server,
                                    colors = blockColors,
                                    textScale = textScale,
                                    styles = styles,
                                    onValueChange = actions.onServerChange,
                                    hint = "https://dav.example.com",
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Next,
                                    sensitive = true,
                                )
                            }
                            1 -> FieldRow(
                                rowColors = if (status == "failed" && username.isEmpty()) {
                                    blockColors.copy(card = colors.errorContainer)
                                } else {
                                    blockColors
                                },
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                            ) {
                                ComposeTextFieldRow(
                                    title = strings.webdavUsername,
                                    value = username,
                                    colors = blockColors,
                                    textScale = textScale,
                                    styles = styles,
                                    onValueChange = actions.onUsernameChange,
                                    imeAction = ImeAction.Next,
                                    sensitive = true,
                                )
                            }
                            2 -> FieldRow(
                                rowColors = blockColors,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                            ) {
                                ComposeSecretTextFieldRow(
                                    title = strings.webdavPassword,
                                    value = password,
                                    colors = blockColors,
                                    textScale = textScale,
                                    styles = styles,
                                    onValueChange = actions.onPasswordChange,
                                    showTooltip = strings.showPassword,
                                    hideTooltip = strings.hidePassword,
                                    imeAction = ImeAction.Done,
                                )
                            }
                            else -> FieldRow(
                                rowColors = blockColors,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                onPressedChange = onPressedChange,
                            ) {
                                ComposeTextFieldRow(
                                    title = strings.webdavPath,
                                    value = path,
                                    colors = blockColors,
                                    textScale = textScale,
                                    styles = styles,
                                    onValueChange = actions.onPathChange,
                                    hint = "/diting/",
                                    machineText = true,
                                    sensitive = true,
                                )
                            }
                        }
                    }
                }
            }
            Box(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) {
                ComposeTonalButton(
                    label = strings.webdavTest,
                    glyph = ComposeGlyphs.ROTATE_CLOCKWISE,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onClick = if (busy || !configured) null else actions.onTest,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ComposeTonalButton(
                        label = strings.webdavUpload,
                        glyph = ComposeGlyphs.FILE_EXPORT,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        onClick = if (canTransfer) actions.onUpload else null,
                        modifier = Modifier.weight(1f),
                    )
                    ComposeTonalButton(
                        label = strings.webdavDownload,
                        glyph = ComposeGlyphs.FILE_IMPORT,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        onClick = if (canTransfer) actions.onDownload else null,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = strings.titleWebdav,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = true,
            onBack = actions.onBack,
            actions = {
                TonalIconButton(
                    glyph = ComposeGlyphs.RESTORE,
                    iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    tooltip = strings.webdavClearConfig,
                    onClick = actions.onReset,
                    enabled = status != "connecting",
                )
            },
        )
    }
}

@Composable
private fun FieldRow(
    rowColors: ComposeColors,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    // 文本框按行背景色（block）着色；无效状态只改变行卡片色。
    ComposeFormRow(
        colors = rowColors,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        onPressedChange = onPressedChange,
    ) {
        content()
    }
}

private data class DavStatusVisual(
    val color: Color,
    val glyph: Int?,
    val label: String,
    val hint: String,
)

private fun davStatusVisual(
    status: String,
    strings: ConfigTransferStrings,
    colors: ComposeColors,
): DavStatusVisual = when (status) {
    "connecting" -> DavStatusVisual(
        color = colors.warning,
        glyph = null,
        label = strings.davStatusConnecting,
        hint = strings.webdavHintConnecting,
    )
    "connected" -> DavStatusVisual(
        color = colors.success,
        glyph = ComposeGlyphs.CIRCLE_CHECK,
        label = strings.davStatusConnected,
        hint = strings.webdavHintConnected,
    )
    "failed" -> DavStatusVisual(
        color = colors.error,
        glyph = ComposeGlyphs.ALERT_CIRCLE,
        label = strings.davStatusFailed,
        hint = strings.webdavHintFailed,
    )
    else -> DavStatusVisual(
        color = colors.onSurfaceVariant,
        glyph = ComposeGlyphs.CLOUD_NETWORK,
        label = strings.davStatusIdle,
        hint = strings.webdavHintIdle,
    )
}

@Composable
private fun DavStatusCard(
    status: String,
    message: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    strings: ConfigTransferStrings,
) {
    val visual = davStatusVisual(status, strings, colors)
    ComposeCard(
        colors = if (status == "failed") colors.copy(card = colors.errorContainer) else colors,
        modifier = Modifier.fillMaxWidth(),
        padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (visual.glyph == null) {
                ComposeCircleLoading(color = visual.color, size = 24f)
            } else {
                TablerIcon(
                    glyph = visual.glyph,
                    size = 20f,
                    color = visual.color,
                    styles = styles,
                )
            }
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ComposeText(
                    text = visual.label,
                    style = styles.rowTitle(textScale, visual.color),
                )
                ComposeText(
                    text = message.ifEmpty { visual.hint },
                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                )
            }
        }
    }
}
