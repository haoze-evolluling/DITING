package com.haoze.diting.rulespages

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haoze.diting.automation.AutomationContract
import com.haoze.diting.automation.StateBroadcaster
import com.haoze.diting.composeshared.ComposeCard
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeIconBadge
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeMenuItem
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposePopupMenuBox
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.control.BlockPauseLink
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class BlockPauseUiState(
    val pausedUntilMs: Long,
    val allowlistOnly: Boolean,
) {
    fun paused(now: Long): Boolean = pausedUntilMs > now
    fun remaining(now: Long): Long = (pausedUntilMs - now).coerceAtLeast(0L)
}

/** 「临时暂停」页面。 */
class BlockPauseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = RulesUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        setContent {
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            val dialogEnv = rememberRulesDialogEnv(ui)
            fun readState(): BlockPauseUiState {
                val prefs = BlockPauseLink.prefs(applicationContext)
                return BlockPauseUiState(
                    pausedUntilMs = prefs.getLong(AutomationContract.KEY_PAUSED_UNTIL_MS, 0L),
                    allowlistOnly = prefs.getBoolean(AutomationContract.KEY_ALLOWLIST_ONLY, false),
                )
            }

            var state by remember { mutableStateOf(readState()) }
            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
            var busy by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf<String?>(null) }
            var selectedMinutes by remember { mutableStateOf(15) }
            var customDialog by remember { mutableStateOf(false) }

            fun applyState(next: BlockPauseUiState) {
                val prefs = BlockPauseLink.prefs(applicationContext)
                prefs.edit()
                    .putLong(AutomationContract.KEY_PAUSED_UNTIL_MS, next.pausedUntilMs)
                    .putBoolean(AutomationContract.KEY_ALLOWLIST_ONLY, next.allowlistOnly)
                    .apply()
                BlockPauseLink.apply(applicationContext)
                StateBroadcaster.broadcast(applicationContext)
                state = next
                now = System.currentTimeMillis()
            }

            fun pause(minutes: Int) {
                selectedMinutes = minutes
                busy = true
                error = null
                scope.launch {
                    runCatching {
                        applyState(
                            state.copy(
                                pausedUntilMs = System.currentTimeMillis() + minutes * 60_000L,
                            ),
                        )
                    }.onFailure { error = ui.text("blockPauseFailed") }
                    busy = false
                }
            }

            fun resume() {
                busy = true
                error = null
                scope.launch {
                    runCatching {
                        applyState(state.copy(pausedUntilMs = 0L))
                    }.onFailure { error = ui.text("blockPauseFailed") }
                    busy = false
                }
            }

            fun setAllowlistOnly(enabled: Boolean) {
                busy = true
                error = null
                scope.launch {
                    runCatching {
                        applyState(state.copy(allowlistOnly = enabled))
                    }.onFailure { error = ui.text("blockPauseFailed") }
                    busy = false
                }
            }

            val paused = state.paused(now)
            LaunchedEffect(paused) {
                while (paused) {
                    delay(1000L)
                    now = System.currentTimeMillis()
                }
            }
            BackHandler(enabled = true) { finish() }

            RulesPageShell(
                ui = ui,
                title = ui.text("blockPauseTitle"),
                notice = notice,
                onBack = { finish() },
            ) { env ->
                RulesScrollPage(
                    listTopPadding = env.listTopPadding,
                    bottomSpace = env.bottomSpace,
                ) {
                    val remaining = state.remaining(now)
                    val statusColor = if (paused) env.colors.warning else env.colors.success
                    val title = if (paused) {
                        "${env.text("blockPauseRunningLabel")} ${formatRemaining(remaining)}"
                    } else {
                        env.text("blockPauseInactive")
                    }
                    val hint = if (paused) {
                        env.text("blockPauseStatusPausedHint")
                    } else {
                        env.text("blockPauseStatusActiveHint")
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    ) {
                        ComposeCard(
                            colors = env.colors,
                            modifier = Modifier.fillMaxWidth(),
                            padding = androidx.compose.foundation.layout.PaddingValues(
                                start = 16.dp,
                                top = 16.dp,
                                end = 12.dp,
                                bottom = 16.dp,
                            ),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                ComposeIconBadge(
                                    glyph = if (paused) ComposeGlyphs.PLAYER_PAUSE else ComposeGlyphs.CIRCLE_CHECK,
                                    color = statusColor.copy(alpha = 0.14f),
                                    foregroundColor = statusColor,
                                    styles = env.styles,
                                )
                                Column(
                                    Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    ComposeText(
                                        text = title,
                                        style = env.styles.cardTitle(env.textScale, env.colors.onSurface)
                                            .copy(fontFeatureSettings = "tnum"),
                                    )
                                    ComposeText(
                                        text = hint,
                                        style = env.styles.supporting(env.textScale, env.colors.onSurfaceVariant),
                                    )
                                }
                                if (paused) {
                                    RulesTextButton(
                                        label = env.text("blockPauseResume"),
                                        env = env,
                                        onClick = if (busy) null else ({ resume() }),
                                    )
                                }
                            }
                        }
                    }
                    RulesRowsSection(
                        title = env.text("blockPauseControlSectionTitle"),
                        count = 2,
                        env = env,
                    ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                        if (index == 0) {
                            PauseDurationRow(
                                busy = busy,
                                selectedMinutes = selectedMinutes,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                env = env,
                                onPressedChange = onPressedChange,
                                onPause = { pause(it) },
                                onCustom = { customDialog = true },
                            )
                        } else {
                            RulesSwitchRow(
                                title = env.text("blockPauseAllowlistTitle"),
                                value = state.allowlistOnly,
                                onChanged = if (busy) null else ({ setAllowlistOnly(it) }),
                                leadingGlyph = ComposeGlyphs.ROSETTE_DISCOUNT_CHECK,
                                leadingIconSize = 22f,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                env = env,
                                onPressedChange = onPressedChange,
                            )
                        }
                    }
                    error?.let { message ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 8.dp),
                        ) {
                            ComposeText(
                                text = message,
                                style = env.styles.body(env.textScale, env.colors.error),
                            )
                        }
                    }
                }
            }

            if (customDialog) {
                RulesCustomPauseDialog(
                    env = dialogEnv,
                    onConfirm = { minutes ->
                        customDialog = false
                        pause(minutes)
                    },
                    onDismiss = { customDialog = false },
                )
            }
        }
    }
}

@Composable
private fun PauseDurationRow(
    busy: Boolean,
    selectedMinutes: Int,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    env: RulesEnv,
    onPressedChange: (Boolean) -> Unit,
    onPause: (Int) -> Unit,
    onCustom: () -> Unit,
) {
    var openMenu: (() -> Unit)? = null
    val items = buildList {
        for (minutes in listOf(15, 30, 60)) {
            add(
                ComposeMenuItem(
                    label = env.template("blockPausePresetOption", mapOf("minutes" to minutes)),
                    glyph = ComposeGlyphs.CLOCK,
                    onPressed = if (busy) null else ({ onPause(minutes) }),
                ),
            )
        }
        add(
            ComposeMenuItem(
                label = env.text("blockPauseCustomOption"),
                glyph = ComposeGlyphs.PENCIL,
                sectionBefore = true,
                onPressed = if (busy) null else ({ onCustom() }),
            ),
        )
    }
    ComposeListRow(
        title = env.text("blockPauseDurationTitle"),
        colors = env.colors,
        textScale = env.textScale,
        styles = env.styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        leadingGlyph = ComposeGlyphs.CLOCK,
        leadingIconSize = 22f,
        contentPaddingEnd = 8f,
        onPressedChange = onPressedChange,
        onClick = if (busy) null else ({ openMenu?.invoke() }),
        trailing = {
            ComposePopupMenuBox(
                items = items,
                colors = env.colors,
                textScale = env.textScale,
                styles = env.styles,
            ) { open ->
                openMenu = open
                RulesTextButton(
                    label = env.template("blockPauseMinutesValue", mapOf("minutes" to selectedMinutes)),
                    env = env,
                    onClick = if (busy) null else open,
                    textStyle = env.styles.rowTitle(env.textScale, env.colors.onSurfaceVariant),
                    foregroundColor = env.colors.onSurfaceVariant,
                    glyph = ComposeGlyphs.SELECTOR,
                    glyphSize = 24f,
                    gap = 4f,
                    paddingH = 8f,
                )
            }
        },
    )
}

private fun formatRemaining(remainingMs: Long): String {
    fun two(value: Long) = value.toString().padStart(2, '0')
    val hours = remainingMs / 3_600_000L
    val minutes = (remainingMs / 60_000L) % 60L
    val seconds = (remainingMs / 1000L) % 60L
    return if (hours > 0) {
        "$hours:${two(minutes)}:${two(seconds)}"
    } else {
        "$minutes:${two(seconds)}"
    }
}
