package com.haoze.diting.automation

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeBanner
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeBarIconAction
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeDialogAction
import com.haoze.diting.composeshared.ComposeDialogActionKind
import com.haoze.diting.composeshared.ComposeDialogShell
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeGroupedIconButtons
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeNoticeDialog
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeOptionValueButton
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.composeIntent
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.composeshared.showAppSnack
import kotlinx.coroutines.delay

internal data class AutomationEnv(
    val ui: AutomationUiState,
    val chrome: ComposePageChrome,
    val colors: ComposeColors,
    val textScale: Float,
    val styles: ComposeTextStyles,
    val topInset: Float,
    val listTopPadding: Float,
    val bottomSpace: Float,
    val showSnack: (String, Int, Long) -> Unit,
) {
    fun text(key: String, fallback: String = ""): String = ui.text(key, fallback)
    fun template(key: String, values: Map<String, Any?>): String = ui.template(key, values)
    fun hint(message: String) = showSnack(message, ComposeBannerLevel.INFO, 1600L)
}

@Composable
internal fun AutomationPageShell(
    ui: AutomationUiState,
    title: String,
    notice: ComposeNoticeState,
    onBack: () -> Unit,
    actions: @Composable (AutomationEnv) -> Unit = {},
    overlay: @Composable (AutomationEnv) -> Unit = {},
    content: @Composable ColumnScope.(AutomationEnv) -> Unit,
) {
    val density = LocalDensity.current
    val bars = WindowInsets.systemBars
    val topInset = with(density) { bars.getTop(this).toDp().value }
    val bottomInset = with(density) { bars.getBottom(this).toDp().value }
    val resolvedChrome = ui.chrome.copy(
        topInset = topInset,
        listTopPadding = topInset + ComposeTokens.PAGE_TOOLBAR_HEIGHT,
        bottomInset = bottomInset + ComposeTokens.PAGE_BOTTOM_GAP,
        showBack = true,
    )
    val colors = resolvedChrome.colors
    val styles = rememberComposeTextStyles(
        resolvedChrome.fontFamily,
        resolvedChrome.fontPath,
        resolvedChrome.locale,
    )
    val context = LocalContext.current
    val titles = mapOf(
        ComposeBannerLevel.INFO to ui.text("errorSeverityInfo", ui.text("commonGotIt")),
        ComposeBannerLevel.SUCCESS to ui.text("commonSuccess", ui.text("commonGotIt")),
        ComposeBannerLevel.WARNING to ui.text("errorSeverityWarning", ui.text("commonGotIt")),
        ComposeBannerLevel.ERROR to ui.text("errorSeverityError", ui.text("commonGotIt")),
    )
    val gotIt = ui.text("commonGotIt")
    val env = AutomationEnv(
        ui = ui,
        chrome = resolvedChrome,
        colors = colors,
        textScale = resolvedChrome.textScale,
        styles = styles,
        topInset = topInset,
        listTopPadding = resolvedChrome.listTopPadding,
        bottomSpace = resolvedChrome.bottomInset,
        showSnack = { message, level, duration ->
            notice.showAppSnack(message, titles, gotIt, level, duration)
        },
    )

    SideEffect {
        val activity = context as? Activity
        activity?.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(colors.page.toArgb()))
        if (activity != null) {
            val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            val lightBars = colors.page.luminance() > 0.5f
            controller.isAppearanceLightStatusBars = lightBars
            controller.isAppearanceLightNavigationBars = lightBars
        }
    }

    ProvideFontScale(fontScale = 1f) {
        ComposePopupHost {
            Box(Modifier.fillMaxSize().background(colors.page)) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = resolvedChrome.listTopPadding.dp),
                ) {
                    content(env)
                    Spacer(Modifier.height(resolvedChrome.bottomInset.dp))
                }
                ComposeTopBar(
                    title = title,
                    colors = colors,
                    textScale = resolvedChrome.textScale,
                    styles = styles,
                    topInset = topInset,
                    modifier = Modifier.align(Alignment.TopCenter),
                    showBack = true,
                    onBack = onBack,
                    actions = { actions(env) },
                )
                ComposeBanner(
                    message = notice.banner,
                    visible = notice.showBanner,
                    colors = colors,
                    textScale = resolvedChrome.textScale,
                    styles = styles,
                    topInset = topInset,
                    onHidden = { notice.showBanner = false },
                )
                notice.dialog?.let { dialog ->
                    ComposeAlertDialog(
                        dialog = dialog,
                        colors = colors,
                        textScale = resolvedChrome.textScale,
                        styles = styles,
                        onDismiss = { notice.dialog = null },
                    )
                }
                overlay(env)
            }
        }
    }
}

@Composable
internal fun rememberOnResume(onResume: () -> Unit) {
    val context = LocalContext.current
    val owner = context as? androidx.lifecycle.LifecycleOwner
    val callback = remember(onResume) { onResume }
    DisposableEffect(owner) {
        if (owner == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) callback()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

internal fun Activity.launchAutomationPage(page: String, ruleId: String? = null) {
    val target = AutomationPagesBridge.activityFor(page) ?: return
    val payload = composeBundlePayload(intent.extras).toMutableMap()
    payload["page"] = page
    if (ruleId == null) payload.remove("ruleId") else payload["ruleId"] = ruleId
    startActivity(composeIntent(this, target, payload))
}

@Composable
internal fun AutomationIconButton(
    glyph: Int,
    tooltip: String?,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onClick: () -> Unit,
) {
    TonalIconButton(
        glyph = glyph,
        iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
        colors = colors,
        textScale = textScale,
        styles = styles,
        tooltip = tooltip,
        onClick = onClick,
    )
}

@Composable
internal fun AutomationIconActionGroup(
    actions: List<ComposeBarIconAction>,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
) {
    ComposeGroupedIconButtons(
        actions = actions,
        colors = colors,
        textScale = textScale,
        styles = styles,
    )
}

@Composable
internal fun AutomationTextButton(
    label: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val enabled = onClick != null
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        com.haoze.diting.composeshared.RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = colors.primary, bounded = true),
                enabled = enabled,
                onClick = { onClick?.invoke() },
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        ComposeText(
            text = label,
            style = styles.button(
                textScale,
                if (enabled) colors.primary else colors.onSurface.copy(alpha = 0.38f),
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun AutomationSectionHeader(
    title: String,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    actions: (@Composable () -> Unit)? = null,
) {
    ComposeSectionHeader(
        title = title,
        colors = colors,
        textScale = textScale,
        styles = styles,
        actions = actions,
    )
}

/** `generateSection` 的列表版本：标题 + 16dp 边距的圆角分组卡片列表。 */
@Composable
internal fun AutomationRowsSection(
    title: String?,
    count: Int,
    env: AutomationEnv,
    modifier: Modifier = Modifier,
    actions: (@Composable () -> Unit)? = null,
    row: @Composable (
        index: Int,
        topRadius: Float,
        bottomRadius: Float,
        separatorVisible: Boolean,
        onPressedChange: (Boolean) -> Unit,
    ) -> Unit,
) {
    if (count <= 0) return
    Column(modifier.fillMaxWidth()) {
        if (title != null) {
            AutomationSectionHeader(title, env.colors, env.textScale, env.styles, actions)
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            ComposeCardList(
                count = count,
                colors = env.colors,
            ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                row(index, topRadius, bottomRadius, separatorVisible, onPressedChange)
            }
        }
    }
}

/** `generateSection` 的内容版本：标题 + 16dp 边距（如 ConfigFieldRow 行）。 */
@Composable
internal fun AutomationContentSection(
    title: String?,
    env: AutomationEnv,
    actions: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) {
            AutomationSectionHeader(title, env.colors, env.textScale, env.styles, actions)
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            content = content,
        )
    }
}

/** 编辑页 `_Section`：外层 16/12/16/0 内边距 + CommonCard(padding 16) + 小标题。 */
@Composable
internal fun AutomationCardSection(
    title: String,
    env: AutomationEnv,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        ComposeCard(
            colors = env.colors,
            modifier = Modifier.fillMaxWidth(),
            padding = PaddingValues(16.dp),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ComposeText(
                        text = title,
                        modifier = Modifier.weight(1f),
                        style = env.styles.sectionLabel(env.textScale, env.colors.onSurfaceVariant),
                        maxLines = 2,
                    )
                    trailing?.invoke()
                }
                Spacer(Modifier.height(8.dp))
                content()
            }
        }
    }
}

@Composable
internal fun AutomationPaddedCard(
    env: AutomationEnv,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        ComposeCard(
            colors = env.colors,
            modifier = Modifier.fillMaxWidth(),
            padding = PaddingValues(16.dp),
        ) {
            Column(Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
internal fun AutomationLabeledInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    env: AutomationEnv,
    modifier: Modifier = Modifier,
    hint: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
    maxLength: Int? = null,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        com.haoze.diting.composeshared.RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(modifier.fillMaxWidth()) {
        ComposeText(
            text = label,
            style = env.styles.rowTitle(env.textScale, env.colors.onSurface),
            maxLines = 2,
        )
        Spacer(Modifier.height(6.dp))
        BasicTextField(
            value = value,
            onValueChange = { next ->
                val filtered = if (maxLength != null) next.take(maxLength) else next
                if (filtered != value) onValueChange(filtered)
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            singleLine = true,
            textStyle = env.styles.rowTitle(env.textScale, env.colors.onSurface),
            cursorBrush = SolidColor(env.colors.primary),
            interactionSource = interaction,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = ImeAction.Next,
            ),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(shape)
                        .background(env.colors.block)
                        .then(
                            if (focused) Modifier.border(2.dp, env.colors.primary, shape) else Modifier,
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && hint != null) {
                        ComposeText(
                            text = hint,
                            style = env.styles.rowTitle(env.textScale, env.colors.onSurfaceVariant),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
    }
}

/** `ListItem.options` 的选择行（标题行点击或点右侧值按钮都会展开菜单）。 */
@Composable
internal fun <T> AutomationOptionsRow(
    title: String,
    value: T,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelected: (T) -> Unit,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    env: AutomationEnv,
    modifier: Modifier = Modifier,
    leadingGlyph: Int? = null,
    leadingIconSize: Float = ComposeTokens.LIST_ROW_ICON_SIZE,
    contentPaddingStart: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
    contentPaddingEnd: Float = 8f,
    onPressedChange: (Boolean) -> Unit = {},
    backgroundColor: Color = env.colors.card,
) {
    var openMenu: (() -> Unit)? = null
    val items = options.map { option ->
        ComposeMenuItem(
            label = optionLabel(option),
            checked = option == value,
            onPressed = { onSelected(option) },
        )
    }
    ComposeListRow(
        title = title,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        modifier = modifier,
        leadingGlyph = leadingGlyph,
        leadingIconSize = leadingIconSize,
        contentPaddingStart = contentPaddingStart,
        contentPaddingEnd = contentPaddingEnd,
        onPressedChange = onPressedChange,
        backgroundColor = backgroundColor,
        onClick = { openMenu?.invoke() },
        trailing = {
            ComposePopupMenuBox(
                items = items,
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
            ) { open ->
                openMenu = open
                ComposeOptionValueButton(
                    label = optionLabel(value),
                    colors = env.colors,
                    textScale = env.textScale,
                    styles = env.styles,
                    onClick = open,
                )
            }
        },
    )
}

/** 列表右侧「当前值」文本（如前置条件状态）。 */
@Composable
internal fun AutomationTrailingText(
    text: String,
    color: Color,
    env: AutomationEnv,
) {
    ComposeText(
        text = text,
        style = env.styles.supporting(env.textScale, color),
        maxLines = 1,
    )
}

@Composable
internal fun AutomationSwitchToggle(
    title: String,
    value: Boolean,
    onChanged: ((Boolean) -> Unit)?,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    env: AutomationEnv,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingGlyph: Int? = null,
    contentPaddingStart: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
    contentPaddingEnd: Float = 8f,
    onPressedChange: (Boolean) -> Unit = {},
    onClick: (() -> Unit)? = null,
) {
    com.haoze.diting.composeshared.ComposeSwitchRow(
        title = title,
        value = value,
        onChanged = onChanged,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        modifier = modifier,
        subtitle = subtitle,
        leadingGlyph = leadingGlyph,
        contentPaddingStart = contentPaddingStart,
        contentPaddingEnd = contentPaddingEnd,
        rowClickable = onClick == null,
        onPressedChange = onPressedChange,
    )
}

@Composable
internal fun AutomationValueRow(
    title: String,
    value: Boolean,
    onChanged: (Boolean) -> Unit,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    env: AutomationEnv,
    modifier: Modifier = Modifier,
    leadingGlyph: Int? = null,
    contentPaddingStart: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
    contentPaddingEnd: Float = 8f,
    onPressedChange: (Boolean) -> Unit = {},
) {
    ComposeListRow(
        title = title,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        modifier = modifier,
        leadingGlyph = leadingGlyph,
        contentPaddingStart = contentPaddingStart,
        contentPaddingEnd = contentPaddingEnd,
        onPressedChange = onPressedChange,
        onClick = { onChanged(!value) },
        trailing = {
            com.haoze.diting.composeshared.ComposeSwitch(
                value = value,
                colors = env.colors,
                onChanged = onChanged,
            )
        },
    )
}

/** 空状态/错误提示条（与 Flutter ErrorNotice 对齐）。 */
@Composable
internal fun AutomationErrorNotice(
    message: String,
    env: AutomationEnv,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        com.haoze.diting.composeshared.ComposeInlineNotice(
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

/** `PopupSelectButton`：右侧文字 + chevron_down，点击展开弹出菜单。 */
@Composable
internal fun <T> AutomationPopupSelectButton(
    value: T,
    items: List<Pair<T, String>>,
    onChanged: (T) -> Unit,
    env: AutomationEnv,
) {
    val label = items.firstOrNull { it.first == value }?.second ?: ""
    val shape = remember {
        // 圆角仅用于点击水波纹裁切，不改变布局。
        androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
    }
    ComposePopupMenuBox(
        items = items.map { (option, text) ->
            ComposeMenuItem(
                label = text,
                checked = option == value,
                onPressed = { onChanged(option) },
            )
        },
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
    ) { open ->
        Row(
            Modifier
                .heightIn(min = 24.dp)
                .clip(shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = env.colors.onSurface, bounded = true),
                    onClick = open,
                )
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ComposeText(
                text = label,
                style = env.styles.body(env.textScale, env.colors.onSurfaceVariant),
                maxLines = 1,
            )
            TablerIcon(
                glyph = ComposeGlyphs.CHEVRON_DOWN,
                size = 16f,
                color = env.colors.onSurfaceVariant,
                styles = env.styles,
            )
        }
    }
}
