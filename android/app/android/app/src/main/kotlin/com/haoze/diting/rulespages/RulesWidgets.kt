package com.haoze.diting.rulespages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeConfirmDialog
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeLinearProgress
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextInputDialog
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TonalIconButton

private val easeOutCubic = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)

/** `QrCodeView` 的 Compose 复刻：白底超椭圆 + 4 模块静区 + 黑色模块。 */
@Composable
internal fun RulesQrView(
    data: String,
    size: Float,
    env: RulesEnv,
    modifier: Modifier = Modifier,
) {
    var matrix by remember(data) { mutableStateOf<List<String>?>(null) }
    var matrixSize by remember(data) { mutableStateOf(0) }
    LaunchedEffect(data) {
        val result = RulesPageChannel.request("subs.qrMatrix", mapOf("data" to data))
        matrixSize = result.int("size")
        matrix = result.list("rows").mapNotNull { it as? String }
    }
    val rows = matrix
    if (rows == null) {
        Box(modifier.size(size.dp))
        return
    }
    if (matrixSize <= 0 || rows.isEmpty()) {
        ComposeText(
            text = data,
            modifier = modifier.fillMaxWidth(),
            style = env.styles.body(env.textScale, env.colors.onSurface).copy(textAlign = TextAlign.Center),
        )
        return
    }
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        modifier
            .size(size.dp)
            .clip(shape)
            .background(Color.White),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val count = rows.size
            val module = this.size.minDimension / (count + 8f)
            val origin = module * 4f
            for (y in 0 until count) {
                val row = rows.getOrNull(y) ?: continue
                for (x in 0 until count) {
                    if (x < row.length && row[x] == '1') {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(origin + x * module, origin + y * module),
                            size = Size(module, module),
                        )
                    }
                }
            }
        }
    }
}

/** `_UpdateProgressBar` 的 Compose 复刻：展开/收起 + 进度缓动。 */
@Composable
internal fun RulesUpdateProgressBar(
    progress: Float,
    visible: Boolean,
    text: String,
    value: String,
    padding: PaddingValues,
    env: RulesEnv,
    modifier: Modifier = Modifier,
) {
    var shown by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(progress) {
        if (progress < shown) {
            shown = progress
        } else {
            animate(
                initialValue = shown,
                targetValue = progress,
                animationSpec = tween(durationMillis = 220, easing = easeOutCubic),
            ) { current, _ -> shown = current }
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(tween(240, easing = easeOutCubic)) + fadeIn(tween(240)),
        exit = shrinkVertically(tween(320, easing = easeOutCubic)) + fadeOut(tween(320)),
        modifier = modifier,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(padding),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ComposeText(
                    text = text,
                    style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant),
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                ComposeText(
                    text = value,
                    style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant)
                        .copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
            }
            ComposeLinearProgress(
                value = shown,
                colors = env.colors,
                minHeight = 4f,
            )
        }
    }
}

/** 订阅分组筛选行：全部/分组胶囊 + 新建分组 + 管理分组。 */
@Composable
internal fun RulesGroupChips(
    groups: List<SubscriptionGroup>,
    value: Int?,
    totalCount: Int,
    env: RulesEnv,
    onSelect: (Int?) -> Unit,
    onCreate: () -> Unit,
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            RulesChipRow {
                RulesFilterPill(
                    label = env.text("subsAllGroups"),
                    selected = value == null,
                    env = env,
                    onClick = { onSelect(null) },
                )
                for (group in groups) {
                    RulesFilterPill(
                        label = group.name,
                        selected = group.id == value,
                        env = env,
                        onClick = { onSelect(group.id) },
                    )
                }
                RulesTonalChipButton(
                    label = env.text("subsGroupShort"),
                    env = env,
                    onClick = onCreate,
                    color = env.colors.card,
                )
            }
        }
        if (groups.isNotEmpty()) {
            RulesTextButton(
                label = env.text("subsManageGroupsShort"),
                env = env,
                onClick = onManage,
                textStyle = env.styles.badge(env.textScale, env.colors.onSurfaceVariant),
                foregroundColor = env.colors.onSurfaceVariant,
                glyph = ComposeGlyphs.PENCIL,
                glyphSize = 16f,
                gap = 4f,
                minWidth = 0f,
                minHeight = 32f,
                paddingH = 8f,
            )
        }
    }
}

/** 底部弹层（`showSheet` 的移动端形态）：顶部超椭圆圆角、拖拽条、紧凑顶栏。 */
@Composable
internal fun RulesBottomSheet(
    title: String,
    env: RulesEnv,
    onDismiss: () -> Unit,
    actions: @Composable (RulesEnv) -> Unit = {},
    content: @Composable (RulesEnv) -> Unit,
) {
    val density = LocalDensity.current.density
    val topShape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, 0f, 0f)
    }
    val handleShape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(env.colors.scrim.copy(alpha = 0.32f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        val maxSheetHeight = maxHeight * 0.9f
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .clip(topShape)
                .background(env.colors.page)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Box(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(width = 28.dp, height = 4.dp)
                        .clip(handleShape)
                        .background(env.colors.onSurfaceVariant),
                )
            }
            Box(Modifier.fillMaxWidth().height(48.dp)) {
                Box(
                    Modifier.align(Alignment.CenterStart).padding(start = 16.dp),
                ) {
                    TonalIconButton(
                        glyph = ComposeGlyphs.X,
                        iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        tooltip = env.text("uiClose"),
                        onClick = onDismiss,
                    )
                }
                ComposeText(
                    text = title,
                    modifier = Modifier.align(Alignment.Center),
                    style = env.styles.appBarCompactTitle(env.textScale, env.colors.onSurface),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    Modifier.align(Alignment.CenterEnd).padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    actions(env)
                }
            }
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
            ) {
                content(env)
            }
        }
    }
}

@Composable
internal fun RulesConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    env: RulesEnv,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
) {
    ComposeConfirmDialog(
        title = title,
        body = message,
        cancelLabel = env.text("uiCancel"),
        confirmLabel = confirmLabel,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        destructive = destructive,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun RulesInputDialog(
    title: String,
    initialValue: String,
    env: RulesEnv,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    hint: String = "",
    validate: (String) -> String? = { null },
    selectAll: Boolean = initialValue.isNotEmpty(),
    keyboardType: KeyboardType = KeyboardType.Uri,
) {
    ComposeTextInputDialog(
        title = title,
        label = "",
        hint = hint,
        helper = "",
        confirmLabel = env.text("uiSubmit"),
        cancelLabel = env.text("uiCancel"),
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        validate = validate,
        initialValue = initialValue,
        keyboardType = keyboardType,
        autoFocus = selectAll,
        fieldPaddingH = 10f,
        selectAll = selectAll,
        bodyFieldStyle = false,
    )
}

@Composable
internal fun RulesSectionGap() {
    Spacer(Modifier.height(24.dp))
}

@Composable
internal fun RulesListSectionGap() {
    Spacer(Modifier.height(12.dp))
}
