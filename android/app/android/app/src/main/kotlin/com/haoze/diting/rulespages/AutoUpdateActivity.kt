package com.haoze.diting.rulespages

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeColors
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.RoundedSuperellipseShape
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.composeBundlePayload
import kotlinx.coroutines.launch

/** 「自动更新」设置页面。 */
class AutoUpdateActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = RulesUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        setContent {
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            val dialogEnv = rememberRulesDialogEnv(ui)
            var state by remember {
                mutableStateOf(
                    AutoUpdateState(
                        enabled = false,
                        intervalHours = 24,
                        schedule = "interval",
                        timeMinutes = 0,
                        isCustom = false,
                        groups = null,
                        nextText = ui.text("autoUpdateDisabled"),
                        lastText = ui.text("autoUpdateNoRunYet"),
                        presetHours = listOf(6, 12, 24, 48),
                        minInterval = 1,
                        maxInterval = 168,
                    ),
                )
            }
            var intervalDialog by remember { mutableStateOf(false) }
            var timePicker by remember { mutableStateOf<Pair<String, Int>?>(null) }

            fun load() {
                scope.launch {
                    val result = RulesPageChannel.request("subs.autoUpdate.load")
                    if (result.isNotEmpty()) state = AutoUpdateState.from(result)
                }
            }

            fun setEnabled(enabled: Boolean) {
                scope.launch {
                    RulesPageChannel.request(
                        "subs.autoUpdate.setEnabled",
                        mapOf("enabled" to enabled),
                    )
                    load()
                }
            }

            fun setIntervalHours(hours: Int) {
                scope.launch {
                    RulesPageChannel.request(
                        "subs.autoUpdate.setIntervalHours",
                        mapOf("hours" to hours),
                    )
                    load()
                }
            }

            fun setTimedSchedule(schedule: String, timeMinutes: Int) {
                scope.launch {
                    RulesPageChannel.request(
                        "subs.autoUpdate.setTimedSchedule",
                        mapOf("schedule" to schedule, "timeMinutes" to timeMinutes),
                    )
                    load()
                }
            }

            fun setGroupEnabled(groupId: Int, enabled: Boolean) {
                scope.launch {
                    RulesPageChannel.request(
                        "subs.autoUpdate.setGroupEnabled",
                        mapOf("groupId" to groupId, "enabled" to enabled),
                    )
                    load()
                }
            }

            LaunchedEffect(Unit) { load() }
            BackHandler(enabled = true) { finish() }

            val enabled = state.enabled
            val interval = state.schedule == "interval"
            val groups = state.groups
            val hasLastRun = state.lastText != ui.text("autoUpdateNoRunYet")

            RulesPageShell(
                ui = ui,
                title = ui.text("autoUpdateTitle"),
                notice = notice,
                onBack = { finish() },
                overlay = { env ->
                    if (intervalDialog) {
                        RulesIntervalDialog(
                            initial = state.intervalHours,
                            minInterval = state.minInterval,
                            maxInterval = state.maxInterval,
                            env = dialogEnv,
                            onConfirm = { hours ->
                                intervalDialog = false
                                setIntervalHours(hours)
                            },
                            onDismiss = { intervalDialog = false },
                        )
                    }
                    timePicker?.let { (schedule, minutes) ->
                        RulesTimePickerDialog(
                            initialMinutes = minutes,
                            env = dialogEnv,
                            onConfirm = { picked ->
                                timePicker = null
                                setTimedSchedule(schedule, picked)
                            },
                            onDismiss = { timePicker = null },
                        )
                    }
                },
            ) { env ->
                RulesScrollPage(
                    listTopPadding = env.listTopPadding,
                    bottomSpace = env.bottomSpace,
                ) {
                    RulesRowsSection(
                        title = env.text("autoUpdateSection"),
                        count = 1,
                        env = env,
                    ) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        RulesSwitchRow(
                            title = env.text("autoUpdateRulesSwitch"),
                            value = enabled,
                            onChanged = { setEnabled(it) },
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            env = env,
                            leadingGlyph = ComposeGlyphs.REFRESH,
                            leadingIconSize = 24f,
                            onPressedChange = onPressedChange,
                            backgroundColor = null,
                        )
                    }
                    RulesRowsSection(
                        title = env.text("autoUpdateIntervalSection"),
                        count = 2,
                        env = env,
                    ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        if (index == 0) {
                            RulesOptionsRow(
                                title = env.text("autoUpdateIntervalSection"),
                                value = if (interval && !state.isCustom) state.intervalHours else -1,
                                options = state.presetHours,
                                optionLabel = { hours ->
                                    if (hours < 0) {
                                        env.text("autoUpdateCustomInterval")
                                    } else {
                                        env.template("autoUpdateEveryHours", mapOf("hours" to hours))
                                    }
                                },
                                onSelected = { hours ->
                                    if (enabled) setIntervalHours(hours)
                                },
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                env = env,
                                leadingGlyph = ComposeGlyphs.CLOCK,
                                leadingIconSize = 24f,
                                onPressedChange = onPressedChange,
                                backgroundColor = null,
                            )
                        } else {
                            val customSelected = interval && state.isCustom
                            RulesNavRow(
                                title = env.text("autoUpdateCustomInterval"),
                                subtitle = if (state.isCustom) {
                                    env.template("autoUpdateEveryHours", mapOf("hours" to state.intervalHours))
                                } else {
                                    env.text("autoUpdateCustomHint")
                                },
                                leadingGlyph = if (customSelected) {
                                    ComposeGlyphs.CIRCLE_CHECK
                                } else {
                                    ComposeGlyphs.ADJUSTMENTS
                                },
                                leadingIconSize = 20f,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                env = env,
                                onPressedChange = onPressedChange,
                                onClick = if (enabled) ({ intervalDialog = true }) else null,
                                trailing = if (customSelected) {
                                    {
                                        TablerIcon(
                                            glyph = ComposeGlyphs.CHECK,
                                            size = 24f,
                                            color = env.colors.primary,
                                            styles = env.styles,
                                        )
                                    }
                                } else {
                                    null
                                },
                                backgroundColor = null,
                            )
                        }
                    }
                    RulesRowsSection(
                        title = env.text("autoUpdateTimedSection"),
                        count = 2,
                        env = env,
                    ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        val schedule = if (index == 0) "daily" else "every_other_day"
                        val selected = state.schedule == schedule
                        val clock = clockText(state.timeMinutes)
                        RulesNavRow(
                            title = env.template(
                                if (index == 0) "autoUpdateDailyAt" else "autoUpdateEveryOtherDayAt",
                                mapOf("time" to clock),
                            ),
                            leadingGlyph = if (selected) ComposeGlyphs.CIRCLE_CHECK else ComposeGlyphs.CLOCK,
                            leadingIconSize = 20f,
                            topRadius = topRadius,
                            bottomRadius = bottomRadius,
                            separatorVisible = separatorVisible,
                            env = env,
                            onPressedChange = onPressedChange,
                            onClick = if (enabled) ({ timePicker = schedule to state.timeMinutes }) else null,
                            trailing = if (selected) {
                                {
                                    TablerIcon(
                                        glyph = ComposeGlyphs.CHECK,
                                        size = 24f,
                                        color = env.colors.primary,
                                        styles = env.styles,
                                    )
                                }
                            } else {
                                null
                            },
                            backgroundColor = null,
                        )
                    }
                    RulesRowsSection(
                        title = env.text("autoUpdateStatusSection"),
                        count = 2,
                        env = env,
                    ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        if (index == 0) {
                            RulesNavRow(
                                title = env.text("autoUpdateNext"),
                                subtitle = state.nextText,
                                leadingGlyph = ComposeGlyphs.CLOCK,
                                leadingIconSize = 24f,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                env = env,
                                onPressedChange = onPressedChange,
                                onClick = null,
                                backgroundColor = null,
                            )
                        } else {
                            RulesNavRow(
                                title = env.text("autoUpdateLast"),
                                subtitle = state.lastText,
                                leadingGlyph = if (hasLastRun) {
                                    ComposeGlyphs.CIRCLE_CHECK
                                } else {
                                    ComposeGlyphs.INFO_CIRCLE
                                },
                                leadingIconSize = 20f,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                env = env,
                                onPressedChange = onPressedChange,
                                onClick = null,
                                backgroundColor = null,
                            )
                        }
                    }
                    RulesRowsSection(
                        title = env.text("autoUpdateGroupsSection"),
                        count = when {
                            groups == null -> 1
                            groups.isEmpty() -> 1
                            else -> groups.size
                        },
                        env = env,
                    ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        if (groups == null) {
                            RulesNavRow(
                                title = env.text("autoUpdateReadingGroups"),
                                leadingGlyph = ComposeGlyphs.FOLDER,
                                leadingIconSize = 24f,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                env = env,
                                onPressedChange = onPressedChange,
                                onClick = null,
                                backgroundColor = null,
                            )
                        } else if (groups.isEmpty()) {
                            RulesNavRow(
                                title = env.text("autoUpdateNoGroups"),
                                subtitle = env.text("autoUpdateNoGroupsSubtitle"),
                                leadingGlyph = ComposeGlyphs.FOLDER,
                                leadingIconSize = 24f,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                env = env,
                                onPressedChange = onPressedChange,
                                onClick = null,
                                backgroundColor = null,
                            )
                        } else {
                            val group = groups[index]
                            RulesSwitchRow(
                                title = group.name,
                                value = group.autoUpdateEnabled,
                                onChanged = if (enabled) {
                                    { value -> setGroupEnabled(group.id, value) }
                                } else {
                                    null
                                },
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                env = env,
                                leadingGlyph = ComposeGlyphs.FOLDER,
                                leadingIconSize = 24f,
                                onPressedChange = onPressedChange,
                                backgroundColor = null,
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

private fun clockText(minutes: Int): String {
    fun two(value: Int) = value.toString().padStart(2, '0')
    return "${two(minutes / 60)}:${two(minutes % 60)}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RulesTimePickerDialog(
    initialMinutes: Int,
    env: RulesEnv,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val pickerState = rememberTimePickerState(
        initialHour = initialMinutes / 60,
        initialMinute = initialMinutes % 60,
        is24Hour = true,
    )
    val density = LocalDensity.current.density
    val shape = remember(density) {
        val radius = ComposeTokens.CORNER_STANDARD * density
        RoundedSuperellipseShape(radius, radius, radius, radius)
    }
    RulesMaterialTheme(colors = env.colors) {
        TimePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = { onConfirm(pickerState.hour * 60 + pickerState.minute) }) {
                    Text(
                        text = env.text("materialOk"),
                        style = env.styles.button(env.textScale, env.colors.primary),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = env.text("materialCancel"),
                        style = env.styles.button(env.textScale, env.colors.primary),
                    )
                }
            },
            title = {
                ComposeText(
                    text = env.text("materialTimePickerTitle"),
                    style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant),
                )
            },
            shape = shape,
        ) {
            TimePicker(state = pickerState)
        }
    }
}

@Composable
private fun RulesMaterialTheme(
    colors: ComposeColors,
    content: @Composable () -> Unit,
) {
    val scheme = if (colors.brightnessDark) {
        darkColorScheme(
            primary = colors.primary,
            onPrimary = colors.onPrimary,
            primaryContainer = colors.primaryContainer,
            onPrimaryContainer = colors.onPrimaryContainer,
            secondary = colors.secondary,
            onSecondary = colors.onSecondary,
            secondaryContainer = colors.secondaryContainer,
            onSecondaryContainer = colors.onSecondaryContainer,
            tertiary = colors.tertiary,
            onTertiary = colors.onPrimary,
            tertiaryContainer = colors.tertiaryContainer,
            onTertiaryContainer = colors.onPrimaryContainer,
            error = colors.error,
            onError = colors.onError,
            errorContainer = colors.errorContainer,
            onErrorContainer = colors.onErrorContainer,
            background = colors.page,
            onBackground = colors.onSurface,
            surface = colors.card,
            onSurface = colors.onSurface,
            surfaceVariant = colors.block,
            onSurfaceVariant = colors.onSurfaceVariant,
            outline = colors.outline,
            outlineVariant = colors.outlineVariant,
            scrim = colors.scrim,
            inverseSurface = colors.onSurface,
            inverseOnSurface = colors.page,
            inversePrimary = colors.inversePrimary,
            surfaceDim = colors.page,
            surfaceBright = colors.card,
            surfaceContainerLowest = colors.surfaceContainerLowest,
            surfaceContainerLow = colors.card,
            surfaceContainer = colors.card,
            surfaceContainerHigh = colors.surfaceContainerHigh,
            surfaceContainerHighest = colors.surfaceContainerHighest,
        )
    } else {
        lightColorScheme(
            primary = colors.primary,
            onPrimary = colors.onPrimary,
            primaryContainer = colors.primaryContainer,
            onPrimaryContainer = colors.onPrimaryContainer,
            secondary = colors.secondary,
            onSecondary = colors.onSecondary,
            secondaryContainer = colors.secondaryContainer,
            onSecondaryContainer = colors.onSecondaryContainer,
            tertiary = colors.tertiary,
            onTertiary = colors.onPrimary,
            tertiaryContainer = colors.tertiaryContainer,
            onTertiaryContainer = colors.onPrimaryContainer,
            error = colors.error,
            onError = colors.onError,
            errorContainer = colors.errorContainer,
            onErrorContainer = colors.onErrorContainer,
            background = colors.page,
            onBackground = colors.onSurface,
            surface = colors.card,
            onSurface = colors.onSurface,
            surfaceVariant = colors.block,
            onSurfaceVariant = colors.onSurfaceVariant,
            outline = colors.outline,
            outlineVariant = colors.outlineVariant,
            scrim = colors.scrim,
            inverseSurface = colors.onSurface,
            inverseOnSurface = colors.page,
            inversePrimary = colors.inversePrimary,
            surfaceDim = colors.page,
            surfaceBright = colors.card,
            surfaceContainerLowest = colors.surfaceContainerLowest,
            surfaceContainerLow = colors.card,
            surfaceContainer = colors.card,
            surfaceContainerHigh = colors.surfaceContainerHigh,
            surfaceContainerHighest = colors.surfaceContainerHighest,
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
