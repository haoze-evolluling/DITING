package com.haoze.diting.appearance

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeReorderableCardList
import com.haoze.diting.composeshared.ComposeSwitch
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.TablerIcon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal data class AppearanceScreenEnv(
    val context: Context,
    val store: AppearanceStore,
    val ui: AppearanceUiState,
    val data: AppearanceData,
    val colors: ComposeColors,
    val textScale: Float,
    val styles: ComposeTextStyles,
    val topInset: Float,
    val listTopPadding: Float,
    val bottomSpace: Float,
    val update: (themeChanged: Boolean, block: () -> Unit) -> Unit,
    val snack: (message: String, level: Int, durationMillis: Long) -> Unit,
    val navigate: (screen: String) -> Unit,
    val back: () -> Unit,
)

@Composable
internal fun DayNightScreen(
    env: AppearanceScreenEnv,
    onThemeChanged: () -> Unit,
) {
    AppearancePage(
        title = env.ui.text("dayNightTitle"),
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topInset = env.topInset,
        listTopPadding = env.listTopPadding,
        bottomSpace = env.bottomSpace,
        onBack = env.back,
    ) {
        AppearanceSection(
            title = env.ui.text("dayNightInfoLabel"),
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
        ) {
            ComposeCardList(count = 1, colors = env.colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                AppearanceChoiceRow(
                    title = env.ui.text("dayNightTitle"),
                    glyph = ComposeGlyphs.SUN,
                    options = AppThemeMode.entries,
                    value = env.data.themeMode,
                    optionLabel = { mode ->
                        when (mode) {
                            AppThemeMode.SYSTEM -> env.ui.text("commonFollowSystem")
                            AppThemeMode.LIGHT -> env.ui.text("themeModeLight")
                            AppThemeMode.DARK -> env.ui.text("themeModeDark")
                        }
                    },
                    onSelected = { mode ->
                        env.update(false) { env.store.setThemeMode(mode) }
                        onThemeChanged()
                    },
                    colors = env.colors,
                    textScale = env.textScale,
                    styles = env.styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    onPressedChange = onPressedChange,
                )
            }
        }
    }
}

@Composable
internal fun HomeOpacityScreen(env: AppearanceScreenEnv) {
    AppearancePage(
        title = env.ui.text("homeOpacityTitle"),
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topInset = env.topInset,
        listTopPadding = env.listTopPadding,
        bottomSpace = env.bottomSpace,
        onBack = env.back,
    ) {
        AppearanceSection(
            title = env.ui.text("homeOpacityComponents"),
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
        ) {
            ComposeCardList(count = 1, colors = env.colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                AppearanceSliderRow(
                    label = env.ui.text("homeLayerPowerButton"),
                    value = env.data.homeOpacityPowerButton,
                    min = 0.1f,
                    max = 1f,
                    divisions = 90,
                    formatValue = { "${(it * 100).roundToInt()}%" },
                    onChanged = { value ->
                        env.update(false) { env.store.setHomeOpacity(true, value) }
                    },
                    colors = env.colors,
                    textScale = env.textScale,
                    styles = env.styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    onPressedChange = onPressedChange,
                )
            }
        }
        AppearanceSection(
            title = env.ui.text("homeOpacityText"),
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
        ) {
            ComposeCardList(count = 1, colors = env.colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                AppearanceSliderRow(
                    label = env.ui.text("homeLayerPoem"),
                    value = env.data.homeOpacityPoem,
                    min = 0.1f,
                    max = 1f,
                    divisions = 90,
                    formatValue = { "${(it * 100).roundToInt()}%" },
                    onChanged = { value ->
                        env.update(false) { env.store.setHomeOpacity(false, value) }
                    },
                    colors = env.colors,
                    textScale = env.textScale,
                    styles = env.styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    onPressedChange = onPressedChange,
                )
            }
        }
    }
}

@Composable
internal fun BottomBarScreen(env: AppearanceScreenEnv) {
    val destinations = env.data.bottomBarIds.mapNotNull { BottomBarDestination.fromId(it) }
    val all = BottomBarDestination.ALL
    val hidden = all.filter { it.id !in env.data.bottomBarIds }
    fun persist(ids: List<String>) {
        env.update(false) { env.store.saveBottomBarIds(ids) }
    }
    fun toggle(destination: BottomBarDestination) {
        val current = env.data.bottomBarIds
        val selected = destination.id in current
        if (selected) {
            if (current.size <= MIN_BOTTOM_BAR_ITEMS) {
                env.snack(env.ui.text("bottomBarMinimumHint"), com.haoze.diting.composeshared.ComposeBannerLevel.INFO, 1800L)
                return
            }
            persist(current.filter { it != destination.id })
        } else {
            if (current.size >= MAX_BOTTOM_BAR_ITEMS) {
                env.snack(
                    env.ui.template("appearanceBottomBarMax", mapOf("max" to MAX_BOTTOM_BAR_ITEMS)),
                    com.haoze.diting.composeshared.ComposeBannerLevel.INFO,
                    1800L,
                )
                return
            }
            persist(current + destination.id)
        }
    }
    AppearancePage(
        title = env.ui.text("bottomBarCustomTitle"),
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topInset = env.topInset,
        listTopPadding = env.listTopPadding,
        bottomSpace = env.bottomSpace,
        onBack = env.back,
    ) {
        AppearanceSectionHeader(
            title = env.ui.template(
                "appearanceBottomBarHeader",
                mapOf("count" to destinations.size, "max" to MAX_BOTTOM_BAR_ITEMS),
            ),
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
        )
        com.haoze.diting.composeshared.ComposeSectionCard {
            ComposeReorderableCardList(
                count = destinations.size,
                colors = env.colors,
                styles = env.styles,
                onReorder = { oldIndex, newIndex ->
                    val length = env.data.bottomBarIds.size
                    if (oldIndex in 0 until length && newIndex in 0 until length && oldIndex != newIndex) {
                        val next = env.data.bottomBarIds.toMutableList()
                        next.add(newIndex, next.removeAt(oldIndex))
                        persist(next)
                    }
                },
            ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange, dragHandle ->
                val destination = destinations[index]
                ComposeListRow(
                    title = env.ui.text(destination.labelKey),
                    colors = env.colors,
                    textScale = env.textScale,
                    styles = env.styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    leadingGlyph = destination.glyph,
                    leadingIconSize = ComposeTokens.LIST_ROW_ICON_SIZE,
                    contentPaddingEnd = 4f,
                    onPressedChange = onPressedChange,
                    onClick = { toggle(destination) },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ComposeSwitch(
                                value = true,
                                colors = env.colors,
                                onChanged = { toggle(destination) },
                            )
                            dragHandle()
                        }
                    },
                )
            }
        }
        if (hidden.isNotEmpty()) {
            AppearanceSection(
                title = env.ui.text("bottomBarDisabled"),
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
            ) {
                ComposeCardList(count = hidden.size, colors = env.colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    val destination = hidden[index]
                    AppearanceToggleRow(
                        title = env.ui.text(destination.labelKey),
                        value = false,
                        onChanged = { toggle(destination) },
                        glyph = destination.glyph,
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                    )
                }
            }
        }
    }
}

@Composable
internal fun HomeSentenceScreen(env: AppearanceScreenEnv) {
    var running by remember { mutableStateOf(env.data.homeSentenceRunning) }
    var stopped by remember { mutableStateOf(env.data.homeSentenceStopped) }
    AppearancePage(
        title = env.ui.text("homeSentenceTitle"),
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topInset = env.topInset,
        listTopPadding = env.listTopPadding,
        bottomSpace = env.bottomSpace,
        onBack = env.back,
    ) {
        Box(Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp)) {
            ComposeCard(colors = env.colors, padding = PaddingValues(16.dp)) {
                Column(Modifier.fillMaxWidth()) {
                    AppearanceLabeledTextField(
                        label = env.ui.text("notificationTextRunning"),
                        value = running,
                        onValueChange = { value ->
                            running = value
                            env.update(false) { env.store.setHomeSentence(running = value) }
                        },
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        minLines = 2,
                    )
                    Spacer(Modifier.height(16.dp))
                    AppearanceLabeledTextField(
                        label = env.ui.text("notificationTextStopped"),
                        value = stopped,
                        onValueChange = { value ->
                            stopped = value
                            env.update(false) { env.store.setHomeSentence(stopped = value) }
                        },
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        minLines = 2,
                    )
                }
            }
        }
    }
}

@Composable
internal fun FeedbackMotionScreen(env: AppearanceScreenEnv, onThemeChanged: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    AppearancePage(
        title = env.ui.text("appearanceFeedbackMotionTitle"),
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topInset = env.topInset,
        listTopPadding = env.listTopPadding,
        bottomSpace = env.bottomSpace,
        onBack = env.back,
    ) {
        AppearanceSection(
            title = env.ui.text("appearanceFeedbackSection"),
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
        ) {
            ComposeCardList(count = 2, colors = env.colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                if (index == 0) {
                    AppearanceToggleRow(
                        title = env.ui.text("appearancePureBlack"),
                        value = env.data.pureBlack,
                        onChanged = if (env.colors.brightnessDark) {
                            { value ->
                                env.update(false) { env.store.setPureBlack(value) }
                                onThemeChanged()
                            }
                        } else {
                            null
                        },
                        glyph = ComposeGlyphs.DEVICE_DESKTOP,
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                    )
                } else {
                    AppearanceToggleRow(
                        title = env.ui.text("appearanceHaptic"),
                        value = env.data.hapticEnabled,
                        onChanged = { value ->
                            val enabling = !env.data.hapticEnabled && value
                            env.update(false) { env.store.setHaptic(value) }
                            if (enabling) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        glyph = ComposeGlyphs.DEVICE_MOBILE_VIBRATION,
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                    )
                }
            }
        }
        AppearanceSection(
            title = env.ui.text("appearanceMotionSection"),
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
        ) {
            ComposeCardList(count = 2, colors = env.colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                if (index == 0) {
                    AppearanceChoiceRow(
                        title = env.ui.text("appearanceTabTransition"),
                        glyph = ComposeGlyphs.WIND,
                        options = TabTransition.entries,
                        value = env.data.tabTransition,
                        optionLabel = { transition ->
                            when (transition) {
                                TabTransition.NONE -> env.ui.text("tabTransitionNone")
                                TabTransition.FADE -> env.ui.text("tabTransitionFade")
                                TabTransition.SLIDE -> env.ui.text("tabTransitionSlide")
                                TabTransition.SCALE -> env.ui.text("tabTransitionScale")
                            }
                        },
                        onSelected = { transition ->
                            env.update(false) { env.store.setTabTransition(transition) }
                        },
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                    )
                } else {
                    AppearanceChoiceRow(
                        title = env.ui.text("appearanceLiquidGlass"),
                        glyph = ComposeGlyphs.DROPLET,
                        options = LiquidGlassMode.entries,
                        value = env.data.liquidGlass,
                        optionLabel = { mode ->
                            if (mode == LiquidGlassMode.ULTRA) env.ui.text("glassModeUltra") else env.ui.text("commonOff")
                        },
                        onSelected = { mode ->
                            env.update(false) { env.store.setLiquidGlass(mode) }
                        },
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                    )
                }
            }
        }
    }
}

@Composable
internal fun LauncherIconScreen(env: AppearanceScreenEnv) {
    val options = listOf("default", "adguard")
    AppearancePage(
        title = env.ui.text("launcherIconTitle"),
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topInset = env.topInset,
        listTopPadding = env.listTopPadding,
        bottomSpace = env.bottomSpace,
        onBack = env.back,
    ) {
        AppearanceSection(
            title = env.ui.text("launcherIconInfoLabel"),
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
        ) {
            ComposeCardList(count = 1, colors = env.colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                AppearanceChoiceRow(
                    title = env.ui.text("launcherIconTitle"),
                    glyph = ComposeGlyphs.PHOTO,
                    options = options,
                    value = if (env.data.launcherIconStyle == "adguard") "adguard" else "default",
                    optionLabel = { style ->
                        if (style == "adguard") env.ui.text("launcherIconAdguard") else env.ui.text("launcherIconDefault")
                    },
                    onSelected = { style ->
                        env.update(false) { env.store.setLauncherIcon(style) }
                        val applied = applyLauncherIconStyle(env.context, style)
                        env.snack(
                            env.ui.text(if (applied) "launcherIconApplied" else "launcherIconApplyFailed"),
                            com.haoze.diting.composeshared.ComposeBannerLevel.INFO,
                            1800L,
                        )
                    },
                    colors = env.colors,
                    textScale = env.textScale,
                    styles = env.styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    onPressedChange = onPressedChange,
                )
            }
        }
    }
}

internal fun applyLauncherIconStyle(context: Context, style: String): Boolean = try {
    val packageManager = context.packageManager
    val aliases = linkedMapOf(
        "default" to "com.haoze.diting.LauncherDefault",
        "adguard" to "com.haoze.diting.LauncherAdguard",
    )
    val target = aliases[style] ?: return false
    packageManager.setComponentEnabledSetting(
        ComponentName(context.packageName, target),
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
        PackageManager.DONT_KILL_APP,
    )
    for ((otherStyle, alias) in aliases) {
        if (otherStyle == style) continue
        packageManager.setComponentEnabledSetting(
            ComponentName(context.packageName, alias),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }
    true
} catch (_: Exception) {
    false
}

@Composable
internal fun NotificationScreen(env: AppearanceScreenEnv) {
    val context = LocalContext.current
    var running by remember { mutableStateOf(env.data.notificationRunningText) }
    var stopped by remember { mutableStateOf(env.data.notificationStoppedText) }
    val scope = rememberCoroutineScope()
    var refreshJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun scheduleRefresh() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            delay(300)
            refreshNotificationPlane(context.applicationContext)
        }
    }
    LaunchedEffect(Unit) {
        env.store.writeNotificationStatLabels(env.ui.strings)
    }
    val items = env.data.notificationStats
    val hidden = NotificationStatItem.entries.filter { it !in items }
    fun toggleStat(item: NotificationStatItem) {
        val next = items.toMutableList()
        if (!next.remove(item)) next.add(item)
        env.update(false) { env.store.saveNotificationStats(next, env.ui.strings) }
        scheduleRefresh()
    }
    fun moveStat(oldIndex: Int, newIndex: Int) {
        if (oldIndex !in items.indices || newIndex !in items.indices || oldIndex == newIndex) return
        val next = items.toMutableList()
        next.add(newIndex, next.removeAt(oldIndex))
        env.update(false) { env.store.saveNotificationStats(next, env.ui.strings) }
        scheduleRefresh()
    }
    AppearancePage(
        title = env.ui.text("appearanceNotification"),
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topInset = env.topInset,
        listTopPadding = env.listTopPadding,
        bottomSpace = env.bottomSpace,
        onBack = env.back,
    ) {
        AppearanceSection(
            title = env.ui.text("notificationPersistentSection"),
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
        ) {
            ComposeCardList(count = 1, colors = env.colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                AppearanceToggleRow(
                    title = env.ui.text("notificationPersistent"),
                    value = env.data.notificationPersistent,
                    onChanged = { value ->
                        env.update(false) { env.store.setNotificationPersistent(value) }
                        scheduleRefresh()
                    },
                    glyph = ComposeGlyphs.BELL,
                    colors = env.colors,
                    textScale = env.textScale,
                    styles = env.styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    onPressedChange = onPressedChange,
                )
            }
        }

        AppearanceSectionHeader(
            title = env.ui.text("notificationStatsSection"),
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
        )
        if (items.isEmpty()) {
            AppearanceSection(
                title = null,
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
            ) {
                ComposeCardList(count = 1, colors = env.colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    ComposeListRow(
                        title = env.ui.text("notificationStatsEmpty"),
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        leadingGlyph = ComposeGlyphs.INFO_CIRCLE,
                        leadingIconSize = ComposeTokens.LIST_ROW_ICON_SIZE,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                    )
                }
            }
        } else {
            com.haoze.diting.composeshared.ComposeSectionCard {
                ComposeReorderableCardList(
                    count = items.size,
                    colors = env.colors,
                    styles = env.styles,
                    enabled = env.data.notificationPersistent,
                    onReorder = { oldIndex, newIndex -> moveStat(oldIndex, newIndex) },
                ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange, dragHandle ->
                    val item = items[index]
                    val enabled = env.data.notificationPersistent
                    ComposeListRow(
                        title = env.ui.text(item.labelKey),
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        leadingGlyph = item.glyph,
                        leadingIconSize = ComposeTokens.LIST_ROW_ICON_SIZE,
                        contentPaddingEnd = 4f,
                        onPressedChange = onPressedChange,
                        onClick = if (enabled) {
                            { toggleStat(item) }
                        } else {
                            null
                        },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ComposeSwitch(
                                    value = true,
                                    colors = env.colors,
                                    onChanged = if (enabled) {
                                        { toggleStat(item) }
                                    } else {
                                        null
                                    },
                                )
                                dragHandle()
                            }
                        },
                    )
                }
            }
        }
        if (hidden.isNotEmpty()) {
            AppearanceSection(
                title = env.ui.text("notificationStatsHidden"),
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
            ) {
                ComposeCardList(count = hidden.size, colors = env.colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                    val item = hidden[index]
                    val enabled = env.data.notificationPersistent
                    AppearanceToggleRow(
                        title = env.ui.text(item.labelKey),
                        value = false,
                        onChanged = if (enabled) {
                            { toggleStat(item) }
                        } else {
                            null
                        },
                        glyph = item.glyph,
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        topRadius = topRadius,
                        bottomRadius = bottomRadius,
                        separatorVisible = separatorVisible,
                        onPressedChange = onPressedChange,
                    )
                }
            }
        }

        AppearanceSectionHeader(
            title = env.ui.text("notificationTextSection"),
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
        )
        Box(Modifier.padding(horizontal = 16.dp)) {
            ComposeCard(colors = env.colors, padding = PaddingValues(16.dp)) {
                Column(Modifier.fillMaxWidth()) {
                    AppearanceLabeledTextField(
                        label = env.ui.text("notificationTextRunning"),
                        value = running,
                        onValueChange = { value ->
                            running = value
                            env.update(false) { env.store.setNotificationTexts(running = value) }
                            scheduleRefresh()
                        },
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        hint = env.ui.text("notificationTextHint"),
                        minLines = 2,
                    )
                    Spacer(Modifier.height(16.dp))
                    AppearanceLabeledTextField(
                        label = env.ui.text("notificationTextStopped"),
                        value = stopped,
                        onValueChange = { value ->
                            stopped = value
                            env.update(false) { env.store.setNotificationTexts(stopped = value) }
                            scheduleRefresh()
                        },
                        colors = env.colors,
                        textScale = env.textScale,
                        styles = env.styles,
                        hint = env.ui.text("notificationTextHint"),
                        minLines = 2,
                    )
                }
            }
        }

        AppearanceSection(
            title = env.ui.text("notificationPermissions"),
            colors = env.colors,
            textScale = env.textScale,
            styles = env.styles,
        ) {
            ComposeCardList(count = 1, colors = env.colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                AppearanceNavRow(
                    title = env.ui.text("notificationSystemPermission"),
                    glyph = ComposeGlyphs.LOCK,
                    colors = env.colors,
                    textScale = env.textScale,
                    styles = env.styles,
                    topRadius = topRadius,
                    bottomRadius = bottomRadius,
                    separatorVisible = separatorVisible,
                    onPressedChange = onPressedChange,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                },
                            )
                        }
                    },
                )
            }
        }
    }
}
