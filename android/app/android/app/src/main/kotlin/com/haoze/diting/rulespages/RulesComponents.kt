package com.haoze.diting.rulespages

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeBanner
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeBarIconAction
import com.haoze.diting.composeshared.ComposeCardSection
import com.haoze.diting.composeshared.ComposeCheckbox
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeConfirmDialog
import com.haoze.diting.composeshared.ComposeFilledActionButton
import com.haoze.diting.composeshared.ComposeFilledField
import com.haoze.diting.composeshared.ComposeFilterPill
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeGroupedIconButtons
import com.haoze.diting.composeshared.ComposeInlineNotice
import com.haoze.diting.composeshared.ComposeLabeledInputField
import com.haoze.diting.composeshared.ComposeLazyPage
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeLinearProgress
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeMetaChip
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeOptionsRow
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.ComposePaddedCard
import com.haoze.diting.composeshared.ComposePageScaffold
import com.haoze.diting.composeshared.ComposePlainIconButton
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposeRowsSection
import com.haoze.diting.composeshared.ComposeScrollPage
import com.haoze.diting.composeshared.ComposeStatCard
import com.haoze.diting.composeshared.ComposeStatItem
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextActionButton
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTonalButton
import com.haoze.diting.composeshared.ComposeTonalChip
import com.haoze.diting.composeshared.ComposeTonalChipButton
import com.haoze.diting.composeshared.LocalComposeRaisedColor
import com.haoze.diting.composeshared.TonalIconButton
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.composeIntent
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.composeshared.showAppSnack
import java.util.Locale

internal data class RulesEnv(
    val ui: RulesUiState,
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
internal fun rememberRulesDialogEnv(ui: RulesUiState): RulesEnv {
    val styles = rememberComposeTextStyles(ui.chrome.fontFamily, ui.chrome.fontPath, ui.chrome.locale)
    return RulesEnv(
        ui = ui,
        chrome = ui.chrome,
        colors = ui.chrome.colors,
        textScale = ui.chrome.textScale,
        styles = styles,
        topInset = ui.chrome.topInset,
        listTopPadding = ui.chrome.listTopPadding,
        bottomSpace = ui.chrome.bottomInset,
        showSnack = { _, _, _ -> },
    )
}

@Composable
internal fun RulesPageShell(
    ui: RulesUiState,
    title: String,
    notice: ComposeNoticeState,
    onBack: () -> Unit,
    actions: @Composable (RulesEnv) -> Unit = {},
    overlay: @Composable BoxScope.(RulesEnv) -> Unit = {},
    largeConfirm: RulesConfirmRequest? = null,
    onResolveLargeConfirm: (Boolean) -> Unit = {},
    isLoading: Boolean = false,
    content: @Composable BoxScope.(RulesEnv) -> Unit,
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
    val env = RulesEnv(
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
                content(env)
                ComposeTopBarWrapper(
                    title = title,
                    env = env,
                    onBack = onBack,
                    actions = actions,
                )
                if (isLoading) {
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(top = (topInset + ComposeTokens.PAGE_TOOLBAR_HEIGHT).dp),
                    ) {
                        ComposeLinearProgress(
                            value = null,
                            colors = colors,
                            minHeight = 4f,
                        )
                    }
                }
                overlay(env)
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
                if (largeConfirm != null) {
                    val mb = String.format(Locale.US, "%.1f", largeConfirm.byteLength / 1048576.0)
                    ComposeConfirmDialog(
                        title = ui.text("subsLargeConfirmTitle"),
                        body = ui.template("subsLargeConfirmMessage", mapOf("mb" to mb)),
                        cancelLabel = ui.text("commonCancel"),
                        confirmLabel = ui.text("subsLargeConfirmAction"),
                        colors = colors,
                        textScale = resolvedChrome.textScale,
                        styles = styles,
                        destructive = false,
                        onConfirm = { onResolveLargeConfirm(true) },
                        onDismiss = { onResolveLargeConfirm(false) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxScope.ComposeTopBarWrapper(
    title: String,
    env: RulesEnv,
    onBack: () -> Unit,
    actions: @Composable (RulesEnv) -> Unit,
) {
    com.haoze.diting.composeshared.ComposeTopBar(
        title = title,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topInset = env.topInset,
        modifier = Modifier.align(Alignment.TopCenter),
        showBack = true,
        onBack = onBack,
        actions = { actions(env) },
    )
}

@Composable
internal fun RulesScrollPage(
    listTopPadding: Float,
    bottomSpace: Float,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    ComposeScrollPage(
        listTopPadding = listTopPadding,
        bottomSpace = bottomSpace,
        modifier = modifier,
        content = content,
    )
}

@Composable
internal fun RulesLazyPage(
    listTopPadding: Float,
    bottomSpace: Float,
    modifier: Modifier = Modifier,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    ComposeLazyPage(
        listTopPadding = listTopPadding,
        bottomSpace = bottomSpace,
        modifier = modifier,
        content = content,
    )
}

@Composable
internal fun RulesOnResume(onResume: () -> Unit) {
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

internal fun Activity.launchRulesPage(
    page: String,
    kind: String? = null,
    subscriptionId: Int? = null,
    prefillUrl: String? = null,
    domain: String? = null,
) {
    val target = RulesPagesBridge.activityFor(page) ?: return
    val payload = composeBundlePayload(intent.extras).toMutableMap()
    payload["page"] = page
    if (kind == null) payload.remove("kind") else payload["kind"] = kind
    if (subscriptionId == null) payload.remove("subscriptionId") else payload["subscriptionId"] = subscriptionId
    if (prefillUrl == null) payload.remove("prefillUrl") else payload["prefillUrl"] = prefillUrl
    if (domain == null) payload.remove("domain") else payload["domain"] = domain
    startActivity(composeIntent(this, target, payload))
}

@Composable
internal fun RulesCard(
    colors: ComposeColors,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    padding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    Box(
        modifier
            .clip(shape)
            .background(if (error) colors.errorContainer else colors.card)
            .padding(padding),
    ) {
        CompositionLocalProvider(LocalComposeRaisedColor provides colors.block) {
            content()
        }
    }
}

@Composable
internal fun RulesRowsSection(
    title: String?,
    count: Int,
    env: RulesEnv,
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
    ComposeRowsSection(
        title = title,
        count = count,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        modifier = modifier,
        actions = actions,
        row = row,
    )
}

@Composable
internal fun RulesCardSection(
    title: String,
    env: RulesEnv,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    ComposeCardSection(
        title = title,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        modifier = modifier,
        trailing = trailing,
        content = content,
    )
}

@Composable
internal fun RulesPaddedCard(
    env: RulesEnv,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    ComposePaddedCard(
        colors = env.colors,
        modifier = modifier,
        padding = padding,
        content = content,
    )
}

@Composable
internal fun RulesStatCard(
    stats: List<ComposeStatItem>,
    env: RulesEnv,
    modifier: Modifier = Modifier,
) {
    ComposeStatCard(
        stats = stats,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        modifier = modifier,
    )
}

@Composable
internal fun RulesSwitchRow(
    title: String,
    value: Boolean,
    onChanged: ((Boolean) -> Unit)?,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    env: RulesEnv,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingGlyph: Int? = null,
    leadingIconSize: Float = ComposeTokens.LIST_ROW_ICON_SIZE,
    contentPaddingStart: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
    contentPaddingEnd: Float = 8f,
    verticalPadding: Float = ComposeTokens.LIST_ROW_VERTICAL_PADDING,
    onPressedChange: (Boolean) -> Unit = {},
    backgroundColor: Color? = env.colors.card,
) {
    ComposeSwitchRow(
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
        leadingIconSize = leadingIconSize,
        contentPaddingStart = contentPaddingStart,
        contentPaddingEnd = contentPaddingEnd,
        verticalPadding = verticalPadding,
        rowClickable = true,
        onPressedChange = onPressedChange,
        backgroundColor = backgroundColor,
    )
}

@Composable
internal fun <T> RulesOptionsRow(
    title: String,
    value: T,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelected: (T) -> Unit,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    env: RulesEnv,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleContent: (@Composable () -> Unit)? = null,
    leadingGlyph: Int? = null,
    leadingIconSize: Float = ComposeTokens.LIST_ROW_ICON_SIZE,
    contentPaddingStart: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
    contentPaddingEnd: Float = 8f,
    verticalPadding: Float = ComposeTokens.LIST_ROW_VERTICAL_PADDING,
    onPressedChange: (Boolean) -> Unit = {},
    backgroundColor: Color? = env.colors.card,
) {
    ComposeOptionsRow(
        title = title,
        value = value,
        options = options,
        optionLabel = optionLabel,
        onSelected = onSelected,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        modifier = modifier,
        subtitle = subtitle,
        subtitleContent = subtitleContent,
        leadingGlyph = leadingGlyph,
        leadingIconSize = leadingIconSize,
        contentPaddingStart = contentPaddingStart,
        contentPaddingEnd = contentPaddingEnd,
        verticalPadding = verticalPadding,
        onPressedChange = onPressedChange,
        backgroundColor = backgroundColor,
    )
}

@Composable
internal fun RulesNavRow(
    title: String,
    leadingGlyph: Int,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    env: RulesEnv,
    onPressedChange: (Boolean) -> Unit,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleMaxLines: Int = 1,
    trailing: (@Composable () -> Unit)? = null,
    leadingIconSize: Float = ComposeTokens.LIST_ROW_ICON_SIZE,
    leadingColor: Color = env.colors.onSurfaceVariant,
    contentPaddingStart: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
    contentPaddingEnd: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
    verticalPadding: Float = ComposeTokens.LIST_ROW_VERTICAL_PADDING,
    backgroundColor: Color? = env.colors.card,
) {
    ComposeListRow(
        title = title,
        subtitle = subtitle,
        subtitleMaxLines = subtitleMaxLines,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        modifier = modifier,
        leadingGlyph = leadingGlyph,
        leadingIconSize = leadingIconSize,
        leadingColor = leadingColor,
        contentPaddingStart = contentPaddingStart,
        contentPaddingEnd = contentPaddingEnd,
        verticalPadding = verticalPadding,
        onPressedChange = onPressedChange,
        onClick = onClick,
        trailing = trailing,
        backgroundColor = backgroundColor,
    )
}

@Composable
internal fun RulesCheckboxRow(
    title: String,
    checked: Boolean,
    onChanged: ((Boolean) -> Unit)?,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    env: RulesEnv,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleMaxLines: Int = 1,
    leadingGlyph: Int? = null,
    leadingIconSize: Float = ComposeTokens.LIST_ROW_ICON_SIZE,
    leadingColor: Color = env.colors.onSurfaceVariant,
    titleContent: (@Composable () -> Unit)? = null,
    contentPaddingStart: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
    contentPaddingEnd: Float = 8f,
    verticalPadding: Float = ComposeTokens.LIST_ROW_VERTICAL_PADDING,
    onPressedChange: (Boolean) -> Unit = {},
    backgroundColor: Color? = env.colors.card,
) {
    ComposeListRow(
        title = title,
        subtitle = subtitle,
        subtitleMaxLines = subtitleMaxLines,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        modifier = modifier,
        leadingGlyph = leadingGlyph,
        leadingIconSize = leadingIconSize,
        leadingColor = leadingColor,
        contentPaddingStart = contentPaddingStart,
        contentPaddingEnd = contentPaddingEnd,
        verticalPadding = verticalPadding,
        onPressedChange = onPressedChange,
        onClick = if (onChanged == null) null else ({ onChanged(!checked) }),
        titleContent = titleContent,
        backgroundColor = backgroundColor,
        trailing = {
            ComposeCheckbox(
                checked = checked,
                colors = env.colors,
                onChanged = onChanged,
            )
        },
    )
}

@Composable
internal fun RulesOverflowMenuButton(
    items: List<ComposeMenuItem>,
    env: RulesEnv,
) {
    ComposePopupMenuBox(
        items = items,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
    ) { open ->
        TonalIconButton(
            glyph = ComposeGlyphs.DOTS,
            iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
            tooltip = env.text("uiMore"),
            onClick = open,
        )
    }
}

@Composable
internal fun RulesIconActionGroup(
    actions: List<ComposeBarIconAction>,
    env: RulesEnv,
) {
    ComposeGroupedIconButtons(
        actions = actions,
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
    )
}

/**
 * 顶栏动作区：复刻 `CommonScaffold` 的折叠规则（最多 3 个按钮，前两个并排成组，
 * 其余为普通图标按钮，菜单项折叠为更多按钮）。
 */
@Composable
internal fun RulesTopBarActions(
    env: RulesEnv,
    iconActions: List<ComposeBarIconAction> = emptyList(),
    confirmation: ComposeBarIconAction? = null,
    menuItems: List<ComposeMenuItem> = emptyList(),
) {
    val foldable = iconActions
    val fixed = if (confirmation == null) 0 else 1
    val shown: List<ComposeBarIconAction>
    val overflow: List<ComposeMenuItem>
    if (fixed + foldable.size + (if (menuItems.isEmpty()) 0 else 1) <= 3) {
        shown = foldable + listOfNotNull(confirmation)
        overflow = menuItems
    } else {
        val slots = (3 - 1 - fixed).coerceAtLeast(0)
        val kept = foldable.take(slots)
        shown = kept + listOfNotNull(confirmation)
        overflow = foldable.drop(kept.size).map { action ->
            ComposeMenuItem(
                label = action.tooltip ?: "",
                glyph = action.glyph,
                checked = if (action.selected) true else null,
                onPressed = if (action.enabled && !action.loading) action.onClick else null,
            )
        } + menuItems
    }
    val grouped = if (shown.size > 1) shown.take(2) else emptyList()
    if (grouped.isNotEmpty()) {
        ComposeGroupedIconButtons(
            actions = grouped,
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
        )
    }
    for (action in shown.drop(grouped.size)) {
        TonalIconButton(
            glyph = action.glyph,
            iconSize = ComposeTokens.TONAL_BUTTON_BAR_ICON,
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
            tooltip = action.tooltip,
            onClick = action.onClick,
            enabled = action.enabled,
            selected = action.selected,
            loading = action.loading,
        )
    }
    if (overflow.isNotEmpty()) {
        RulesOverflowMenuButton(items = overflow, env = env)
    }
}
