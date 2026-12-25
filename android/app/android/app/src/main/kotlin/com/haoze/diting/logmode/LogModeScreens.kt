package com.haoze.diting.logmode

import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeFilterPill
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeInlineNotice
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeListRowContainer
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeOptionValueButton
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeSlider
import com.haoze.diting.composeshared.ComposeSwitchRow
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextInputDialog
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.log.AutoCleanupCategory
import com.haoze.diting.log.AutoCleanupPolicy
import com.haoze.diting.log.AutoCleanupScheduler
import com.haoze.diting.log.AutoCleanupSettings
import com.haoze.diting.overlay.FloatingLogOverlay

internal sealed interface LogModeScreen {
    data object Main : LogModeScreen
    data object AutoCleanup : LogModeScreen
    data class AutoCleanupCategory(val id: String) : LogModeScreen
}

@Composable
internal fun LogModeApp(
    state: LogModeUiState,
    prefs: LogModePrefs,
    styles: ComposeTextStyles,
    initialScreen: LogModeScreen,
    onFinish: () -> Unit,
) {
    ProvideFontScale(fontScale = 1f) {
        val stack = remember {
            mutableStateListOf<LogModeScreen>().apply { add(initialScreen) }
        }
        fun leaveTop() {
            if (stack.size > 1) stack.removeAt(stack.lastIndex) else onFinish()
        }
        BackHandler(onBack = { leaveTop() })
        Box(Modifier.fillMaxSize().background(state.colors.page)) {
            when (val screen = stack.last()) {
                LogModeScreen.Main -> LogModeMainScreen(
                    state = state,
                    prefs = prefs,
                    styles = styles,
                    onBack = { leaveTop() },
                    onOpenAutoCleanup = { stack.add(LogModeScreen.AutoCleanup) },
                )
                LogModeScreen.AutoCleanup -> AutoCleanupListScreen(
                    state = state,
                    styles = styles,
                    onBack = { leaveTop() },
                    onOpenCategory = { stack.add(LogModeScreen.AutoCleanupCategory(it.name)) },
                )
                is LogModeScreen.AutoCleanupCategory -> AutoCleanupCategoryScreen(
                    state = state,
                    category = AutoCleanupCategory.fromId(screen.id) ?: AutoCleanupCategory.dnsLogs,
                    styles = styles,
                    onBack = { leaveTop() },
                )
            }
        }
    }
}

@Composable
private fun LogModeMainScreen(
    state: LogModeUiState,
    prefs: LogModePrefs,
    styles: ComposeTextStyles,
    onBack: () -> Unit,
    onOpenAutoCleanup: () -> Unit,
) {
    val context = LocalContext.current
    val colors = state.colors
    val textScale = state.textScale
    val strings = state.strings
    var revision by remember { mutableIntStateOf(0) }
    val logMode = remember(revision) { prefs.logMode() }
    val floatingEnabled = remember(revision) { prefs.floatingLogEnabled() }
    val panelSize = remember(revision) { prefs.floatingLogPanelSize() }
    val opacity = remember(revision) { prefs.floatingLogOpacity() }
    var overlayGranted by remember {
        mutableStateOf(FloatingLogOverlay.canDrawOverlays(context))
    }
    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        if (lifecycleOwner == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = FloatingLogOverlay.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    fun requestOverlayPermission() {
        runCatching {
            context.startActivity(
                android.content.Intent(
                    android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:${context.packageName}"),
                ),
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = state.listTopPadding.dp),
        ) {
            ComposeSectionHeader(
                title = strings.dnsLogs,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    OptionRow(
                        title = strings.dnsLogs,
                        leadingGlyph = ComposeGlyphs.LOGS,
                        value = logMode,
                        options = listOf(
                            "all" to strings.modeAll,
                            "blocked_and_errors" to strings.modeBlocked,
                            "off" to strings.modeOff,
                        ),
                        onSelect = { value ->
                            prefs.setLogMode(value)
                            revision += 1
                        },
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                        contentPaddingEnd = 8f,
                    )
                }
            }

            ComposeSectionHeader(
                title = strings.overlay,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                val count = if (floatingEnabled) 2 else 1
                ComposeCardList(count = count, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    if (index == 0) {
                        ComposeSwitchRow(
                            title = strings.overlayLogs,
                            value = floatingEnabled,
                            onChanged = { value ->
                                prefs.setFloatingLogEnabled(value)
                                revision += 1
                                if (value && !FloatingLogOverlay.canDrawOverlays(context)) {
                                    requestOverlayPermission()
                                }
                            },
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingGlyph = ComposeGlyphs.EYE,
                            contentPaddingEnd = 8f,
                            onPressedChange = onPressedChange,
                        )
                    } else {
                        ComposeListRow(
                            title = strings.permissionTitle,
                            subtitle = if (overlayGranted) strings.permissionGranted else strings.permissionMissing,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            leadingContent = {
                                TablerIcon(
                                    glyph = if (overlayGranted) ComposeGlyphs.CIRCLE_CHECK else ComposeGlyphs.ALERT_TRIANGLE,
                                    size = 20f,
                                    color = if (overlayGranted) colors.success else colors.warning,
                                    styles = styles,
                                )
                            },
                            trailing = if (overlayGranted) {
                                null
                            } else {
                                {
                                    TablerIcon(
                                        glyph = ComposeGlyphs.CHEVRON_RIGHT,
                                        size = 18f,
                                        color = colors.onSurfaceVariant,
                                        styles = styles,
                                    )
                                }
                            },
                            onClick = if (overlayGranted) null else ({ requestOverlayPermission() }),
                            onPressedChange = onPressedChange,
                        )
                    }
                }
            }
            if (floatingEnabled) {
                Spacer(Modifier.height(12.dp))
                ComposeSectionHeader(
                    title = strings.sizeTitle,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        OptionRow(
                            title = strings.sizeTitle,
                            leadingGlyph = ComposeGlyphs.EYE,
                            value = panelSize.toString(),
                            options = listOf(
                                "0" to state.sizeLabel(0),
                                "1" to state.sizeLabel(1),
                                "2" to state.sizeLabel(2),
                            ),
                            onSelect = { value ->
                                prefs.setFloatingLogPanelSize(value.toIntOrNull() ?: 1)
                                revision += 1
                            },
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                            contentPaddingEnd = 8f,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                ComposeSectionHeader(
                    title = strings.opacity,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        SliderCardRow(
                            label = strings.opacity,
                            value = opacity,
                            onChanged = { value ->
                                val clamped = value.coerceIn(0.3f, 1f)
                                prefs.setFloatingLogOpacity(clamped)
                                revision += 1
                            },
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            onPressedChange = onPressedChange,
                        )
                    }
                }
            }

            ComposeSectionHeader(
                title = strings.cleanup,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    ComposeListRow(
                        title = strings.autoCleanup,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = ComposeGlyphs.CLOCK,
                        leadingIconSize = 20f,
                        trailing = {
                            TablerIcon(
                                glyph = ComposeGlyphs.CHEVRON_RIGHT,
                                size = 18f,
                                color = colors.onSurfaceVariant,
                                styles = styles,
                            )
                        },
                        onClick = onOpenAutoCleanup,
                        onPressedChange = onPressedChange,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = strings.title,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = true,
            onBack = onBack,
        )
    }
}

@Composable
private fun OptionRow(
    title: String,
    leadingGlyph: Int,
    value: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    contentPaddingEnd: Float = ComposeTokens.LIST_CONTENT_PADDING_H,
) {
    val opener = remember { mutableStateOf<(() -> Unit)?>(null) }
    val label = options.firstOrNull { it.first == value }?.second ?: value
    ComposeListRow(
        title = title,
        colors = colors,
        textScale = textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        leadingGlyph = leadingGlyph,
        leadingIconSize = 20f,
        contentPaddingEnd = contentPaddingEnd,
        trailing = {
            ComposePopupMenuBox(
                items = options.map { (key, text) ->
                    ComposeMenuItem(
                        label = text,
                        checked = key == value,
                        onPressed = { onSelect(key) },
                    )
                },
                colors = colors,
                textScale = textScale,
                styles = styles,
            ) { open ->
                opener.value = open
                ComposeOptionValueButton(
                    label = label,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                    onClick = open,
                )
            }
        },
        onClick = { opener.value?.invoke() },
        onPressedChange = onPressedChange,
    )
}

@Composable
private fun SliderCardRow(
    label: String,
    value: Float,
    onChanged: (Float) -> Unit,
    colors: ComposeColors,
    textScale: Float,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    ComposeListRowContainer(
        colors = colors,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        density = density.density,
        separatorStart = 16f,
        onPressedChange = onPressedChange,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 6.dp, end = 16.dp, bottom = 2.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(10.dp))
                ComposeText(
                    text = label,
                    modifier = Modifier.weight(1f),
                    style = styles.rowTitle(textScale, colors.onSurface),
                    maxLines = 1,
                )
                ComposeText(
                    text = "${(value * 100).toInt()}%",
                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                    maxLines = 1,
                )
            }
            ComposeSlider(
                value = value,
                onChanged = onChanged,
                colors = colors,
                min = 0.3f,
                max = 1f,
                divisions = 14,
            )
        }
    }
}

@Composable
private fun AutoCleanupListScreen(
    state: LogModeUiState,
    styles: ComposeTextStyles,
    onBack: () -> Unit,
    onOpenCategory: (AutoCleanupCategory) -> Unit,
) {
    val context = LocalContext.current
    val colors = state.colors
    val textScale = state.textScale
    val strings = state.strings
    var revision by remember { mutableIntStateOf(0) }
    val settings = remember(revision) { AutoCleanupSettings.load(context) }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = state.listTopPadding.dp),
        ) {
            ComposeSectionHeader(
                title = strings.categoriesSection,
                colors = colors,
                textScale = textScale,
                styles = styles,
            )
            ComposeSectionCard {
                val categories = AutoCleanupCategory.values()
                ComposeCardList(count = categories.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    val category = categories[index]
                    ComposeListRow(
                        title = state.categoryTitle(category),
                        subtitle = state.policySummary(category, settings.policy(category)),
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = autoCleanupIcon(category),
                        leadingIconSize = 20f,
                        trailing = {
                            TablerIcon(
                                glyph = ComposeGlyphs.CHEVRON_RIGHT,
                                size = 18f,
                                color = colors.onSurfaceVariant,
                                styles = styles,
                            )
                        },
                        onClick = { onOpenCategory(category) },
                        onPressedChange = onPressedChange,
                    )
                }
            }
            Box(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) {
                ComposeText(
                    text = strings.fileNote,
                    style = styles.supporting(textScale, colors.onSurfaceVariant),
                )
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = strings.autoTitle,
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = true,
            onBack = onBack,
        )
    }
}

private fun autoCleanupIcon(category: AutoCleanupCategory): Int = when (category) {
    AutoCleanupCategory.dnsLogs -> ComposeGlyphs.LOGS
    AutoCleanupCategory.httpLogs -> ComposeGlyphs.LINK
    AutoCleanupCategory.raceLogs -> ComposeGlyphs.BOLT
    AutoCleanupCategory.bootstrapLogs -> ComposeGlyphs.DATABASE
    AutoCleanupCategory.trafficStats -> ComposeGlyphs.CHART_BAR
    AutoCleanupCategory.runtimeLogs -> ComposeGlyphs.ACTIVITY
    AutoCleanupCategory.crashLogs -> ComposeGlyphs.BUG
    AutoCleanupCategory.dnsCache -> ComposeGlyphs.ROUTER
}

@Composable
private fun AutoCleanupCategoryScreen(
    state: LogModeUiState,
    category: AutoCleanupCategory,
    styles: ComposeTextStyles,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = state.colors
    val textScale = state.textScale
    val strings = state.strings
    var revision by remember { mutableIntStateOf(0) }
    val settings = remember(revision) { AutoCleanupSettings.load(context) }
    val policy = settings.policy(category)
    var dialog by remember { mutableStateOf<InputDialogSpec?>(null) }
    var timePicker by remember { mutableStateOf(false) }

    fun save(next: AutoCleanupPolicy) {
        val updated = settings.withPolicy(category, next)
        val raw = updated.encode()
        context.applicationContext
            .getSharedPreferences(AutoCleanupSettings.PREFS, android.content.Context.MODE_PRIVATE)
            .edit()
            .putString(AutoCleanupSettings.POLICY_KEY, raw)
            .apply()
        AutoCleanupScheduler.sync(context, raw)
        revision += 1
    }

    fun inputDialog(
        title: String,
        value: Int,
        suffix: String,
        maxLength: Int,
        min: Int,
        max: Int,
        onConfirm: (Int) -> Unit,
    ): InputDialogSpec = InputDialogSpec(
        title = title,
        initialValue = value.toString(),
        suffix = suffix,
        maxLength = maxLength,
        validate = { text ->
            val parsed = text.trim().toIntOrNull()
            if (parsed == null || parsed < min || parsed > max) state.rangeError(min, max) else null
        },
        onConfirm = { text ->
            text.trim().toIntOrNull()?.let(onConfirm)
        },
    )

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = state.listTopPadding.dp),
        ) {
            if (policy.enabled && !policy.useDays && !policy.useMaxRows) {
                Box(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) {
                    ComposeInlineNotice(
                        message = strings.policyRequired,
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                    )
                }
            }
            ComposeSectionCard(Modifier.padding(top = 8.dp)) {
                ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    ComposeSwitchRow(
                        title = strings.enabled,
                        value = policy.enabled,
                        onChanged = { save(policy.copy(enabled = it)) },
                        colors = colors,
                        textScale = textScale,
                        styles = styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = autoCleanupIcon(category),
                        leadingIconSize = 20f,
                        contentPaddingEnd = 8f,
                        onPressedChange = onPressedChange,
                    )
                }
            }
            if (policy.enabled) {
                ComposeSectionHeader(
                    title = strings.cycleTitle,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    ComposeCardList(count = 2, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        if (index == 0) {
                            ComposeListRow(
                                title = strings.interval,
                                subtitle = state.cycleLabel(policy.intervalDays),
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingGlyph = ComposeGlyphs.CALENDAR_REPEAT,
                                leadingIconSize = 20f,
                                onClick = {
                                    dialog = inputDialog(
                                        title = strings.interval,
                                        value = policy.intervalDays,
                                        suffix = strings.daysUnit,
                                        maxLength = 2,
                                        min = AutoCleanupPolicy.MIN_INTERVAL_DAYS,
                                        max = AutoCleanupPolicy.MAX_INTERVAL_DAYS,
                                    ) { parsed ->
                                        save(policy.copy(intervalDays = parsed))
                                    }
                                },
                                onPressedChange = onPressedChange,
                            )
                        } else {
                            ComposeListRow(
                                title = strings.time,
                                subtitle = autoCleanupClock(policy.timeMinutes),
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingGlyph = ComposeGlyphs.CLOCK,
                                leadingIconSize = 20f,
                                trailing = {
                                    TablerIcon(
                                        glyph = ComposeGlyphs.CHEVRON_RIGHT,
                                        size = 18f,
                                        color = colors.onSurfaceVariant,
                                        styles = styles,
                                    )
                                },
                                onClick = { timePicker = true },
                                onPressedChange = onPressedChange,
                            )
                        }
                    }
                }
                ComposeSectionHeader(
                    title = strings.policy,
                    colors = colors,
                    textScale = textScale,
                    styles = styles,
                )
                ComposeSectionCard {
                    val rows = buildList {
                        add("useDays")
                        if (policy.useDays) add("keepDays")
                        add("useMaxRows")
                        if (policy.useMaxRows) add("maxRows")
                    }
                    ComposeCardList(count = rows.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        when (rows[index]) {
                            "useDays" -> ComposeSwitchRow(
                                title = strings.useDays,
                                value = policy.useDays,
                                onChanged = { save(policy.copy(useDays = it)) },
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingGlyph = ComposeGlyphs.CALENDAR_STATS,
                                leadingIconSize = 20f,
                                contentPaddingEnd = 8f,
                                onPressedChange = onPressedChange,
                            )
                            "keepDays" -> ComposeListRow(
                                title = strings.keepDays,
                                subtitle = state.retentionPolicy(category, policy.keepDays),
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingGlyph = ComposeGlyphs.HOURGLASS,
                                leadingIconSize = 20f,
                                onClick = {
                                    dialog = inputDialog(
                                        title = strings.keepDays,
                                        value = policy.keepDays,
                                        suffix = strings.daysUnit,
                                        maxLength = 3,
                                        min = 1,
                                        max = AutoCleanupPolicy.MAX_KEEP_DAYS,
                                    ) { parsed ->
                                        save(policy.copy(keepDays = parsed))
                                    }
                                },
                                onPressedChange = onPressedChange,
                            )
                            "useMaxRows" -> ComposeSwitchRow(
                                title = state.maxRowsToggleLabel(category),
                                value = policy.useMaxRows,
                                onChanged = { value ->
                                    val fallback = if (category.isFileBased) 20 else 100000
                                    save(
                                        policy.copy(
                                            useMaxRows = value,
                                            maxRows = if (value && policy.maxRows <= 0) fallback else policy.maxRows,
                                        ),
                                    )
                                },
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingGlyph = if (category.isFileBased) ComposeGlyphs.FILES else ComposeGlyphs.DATABASE,
                                leadingIconSize = 20f,
                                contentPaddingEnd = 8f,
                                onPressedChange = onPressedChange,
                            )
                            else -> ComposeListRow(
                                title = state.maxRowsLabel(category),
                                subtitle = state.maxRowsPolicy(category, policy.maxRows),
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                leadingGlyph = if (category.isFileBased) ComposeGlyphs.FILES else ComposeGlyphs.DATABASE,
                                leadingIconSize = 20f,
                                onClick = {
                                    dialog = inputDialog(
                                        title = state.maxRowsLabel(category),
                                        value = policy.maxRows,
                                        suffix = state.unitLabel(category),
                                        maxLength = category.maxRowsLimit.toString().length,
                                        min = 1,
                                        max = category.maxRowsLimit,
                                    ) { parsed ->
                                        save(policy.copy(maxRows = parsed))
                                    }
                                },
                                onPressedChange = onPressedChange,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.height(state.bottomInset.dp))
        }
        ComposeTopBar(
            title = state.categoryTitle(category),
            colors = colors,
            textScale = textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = true,
            onBack = onBack,
        )
    }

    dialog?.let { spec ->
        ComposeTextInputDialog(
            title = spec.title,
            label = spec.title,
            hint = "",
            helper = "",
            confirmLabel = state.strings.commonConfirm,
            cancelLabel = state.strings.commonCancel,
            colors = colors,
            textScale = textScale,
            styles = styles,
            onConfirm = { text ->
                spec.onConfirm(text)
                dialog = null
            },
            onDismiss = { dialog = null },
            maxLength = spec.maxLength,
            validate = spec.validate,
            initialValue = spec.initialValue,
            suffix = spec.suffix,
            digitsOnly = true,
        )
    }
    if (timePicker) {
        TimePickerDialog(
            context,
            { _, hour, minute -> save(policy.copy(timeMinutes = hour * 60 + minute)) },
            policy.timeMinutes / 60,
            policy.timeMinutes % 60,
            true,
        ).apply {
            setOnDismissListener { timePicker = false }
            show()
        }
    }
}

private data class InputDialogSpec(
    val title: String,
    val initialValue: String,
    val suffix: String,
    val maxLength: Int,
    val validate: (String) -> String?,
    val onConfirm: (String) -> Unit,
)
