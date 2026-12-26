package com.haoze.diting.rulespages

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposePopupSelectButton
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.showAppSnack
import kotlinx.coroutines.launch

/** 「订阅版本历史」页面。 */
class SubscriptionVersionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val ui = RulesUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        setContent {
            val scope = rememberCoroutineScope()
            val notice = remember { ComposeNoticeState() }
            val dialogEnv = rememberRulesDialogEnv(ui)
            var loading by remember { mutableStateOf(true) }
            var entries by remember { mutableStateOf<List<SubscriptionEntry>>(emptyList()) }
            var loadError by remember { mutableStateOf<String?>(null) }
            var selectedId by remember { mutableStateOf<Int?>(null) }
            var busy by remember { mutableStateOf(false) }
            var historyLoading by remember { mutableStateOf(true) }
            var historyAvailable by remember { mutableStateOf(true) }
            var versions by remember { mutableStateOf<List<RuleVersion>>(emptyList()) }
            var diff by remember { mutableStateOf<VersionDiffState?>(null) }
            var rollbackTarget by remember { mutableStateOf<RuleVersion?>(null) }

            val titles = mapOf(
                ComposeBannerLevel.INFO to ui.text("errorSeverityInfo", ui.text("commonGotIt")),
                ComposeBannerLevel.SUCCESS to ui.text("commonSuccess", ui.text("commonGotIt")),
                ComposeBannerLevel.WARNING to ui.text("errorSeverityWarning", ui.text("commonGotIt")),
                ComposeBannerLevel.ERROR to ui.text("errorSeverityError", ui.text("commonGotIt")),
            )
            val gotIt = ui.text("commonGotIt")
            fun showSnack(message: String, level: Int = ComposeBannerLevel.INFO, duration: Long = 4000L) {
                notice.showAppSnack(message, titles, gotIt, level, duration)
            }

            fun loadEntries() {
                scope.launch {
                    val result = RulesPageChannel.request("subs.versions.load")
                    if (result.isEmpty()) {
                        loadError = ui.text("ruleVersionsUnavailable")
                        entries = emptyList()
                    } else {
                        val state = VersionsLoadState.from(result)
                        entries = state.entries
                        loadError = state.error
                    }
                    loading = false
                }
            }

            fun loadHistory(subscriptionId: Int) {
                scope.launch {
                    historyLoading = true
                    val result = RulesPageChannel.request(
                        "subs.versions.history",
                        mapOf("subscriptionId" to subscriptionId),
                    )
                    val state = VersionsHistoryState.from(result)
                    historyAvailable = state.available
                    versions = state.versions
                    historyLoading = false
                }
            }

            fun compare(current: RuleVersion, other: RuleVersion, subscriptionId: Int) {
                scope.launch {
                    val result = RulesPageChannel.request(
                        "subs.versions.compare",
                        mapOf(
                            "subscriptionId" to subscriptionId,
                            "currentId" to current.id,
                            "otherId" to other.id,
                        ),
                    )
                    val error = result.strOrNull("error")
                    if (error != null) {
                        showSnack(error)
                    } else {
                        diff = VersionDiffState.from(result)
                    }
                }
            }

            fun rollback(version: RuleVersion, subscriptionId: Int) {
                busy = true
                scope.launch {
                    val result = RulesPageChannel.request(
                        "subs.versions.rollback",
                        mapOf("subscriptionId" to subscriptionId, "versionId" to version.id),
                    )
                    busy = false
                    if (result.bool("ok")) {
                        showSnack(ui.text("ruleVersionsRollbackDone"))
                    } else {
                        showSnack(result.strOrNull("error") ?: ui.text("ruleVersionsUnavailable"))
                    }
                    loadEntries()
                    loadHistory(subscriptionId)
                }
            }

            LaunchedEffect(Unit) { loadEntries() }
            BackHandler(enabled = true) { finish() }

            val resolvedId = selectedId?.takeIf { id -> entries.any { it.id == id } }
                ?: entries.firstOrNull()?.id
            LaunchedEffect(resolvedId) {
                if (resolvedId != null) loadHistory(resolvedId)
            }

            RulesPageShell(
                ui = ui,
                title = ui.text("ruleVersionsTitle"),
                notice = notice,
                onBack = { finish() },
                overlay = { env ->
                    diff?.let { state ->
                        RulesDiffDialog(
                            addedCount = state.addedCount,
                            removedCount = state.removedCount,
                            added = state.added,
                            removed = state.removed,
                            env = dialogEnv,
                            onDismiss = { diff = null },
                        )
                    }
                    rollbackTarget?.let { version ->
                        RulesConfirmDialog(
                            title = ui.text("ruleVersionsRollback"),
                            message = ui.text("ruleVersionsRollbackConfirm"),
                            confirmLabel = ui.text("ruleVersionsRollback"),
                            env = dialogEnv,
                            destructive = false,
                            onConfirm = {
                                rollbackTarget = null
                                resolvedId?.let { rollback(version, it) }
                            },
                            onDismiss = { rollbackTarget = null },
                        )
                    }
                },
            ) { env ->
                if (loading) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            color = env.colors.primary,
                            strokeWidth = 4.dp,
                            trackColor = Color.Transparent,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    return@RulesPageShell
                }
                val error = loadError
                if (error != null) {
                    RulesScrollPage(
                        listTopPadding = env.listTopPadding,
                        bottomSpace = env.bottomSpace,
                    ) {
                        RulesErrorNotice(message = error, env = env)
                    }
                    return@RulesPageShell
                }
                val currentEntries = entries
                val currentId = resolvedId
                if (currentEntries.isEmpty() || currentId == null) {
                    RulesScrollPage(
                        listTopPadding = env.listTopPadding,
                        bottomSpace = env.bottomSpace,
                    ) {}
                    return@RulesPageShell
                }
                val entry = currentEntries.first { it.id == currentId }
                val wide = LocalConfiguration.current.screenWidthDp >= 720
                RulesScrollPage(
                    listTopPadding = env.listTopPadding,
                    bottomSpace = env.bottomSpace,
                ) {
                    if (wide) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(Modifier.width(320.dp)) {
                                SubscriptionPicker(
                                    entries = currentEntries,
                                    selectedId = currentId,
                                    env = env,
                                    onSelect = { selectedId = it },
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Box(Modifier.weight(1f)) {
                                VersionHistorySection(
                                    loading = historyLoading,
                                    available = historyAvailable,
                                    versions = versions,
                                    busy = busy,
                                    env = env,
                                    onCompare = { current, other ->
                                        compare(current, other, entry.id)
                                    },
                                    onRollback = { rollbackTarget = it },
                                )
                            }
                        }
                    } else {
                        RulesRowsSection(
                            title = env.text("ruleVersionsPick"),
                            count = 1,
                            env = env,
                        ) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                            RulesNavRow(
                                title = env.text("ruleVersionsPick"),
                                leadingGlyph = ComposeGlyphs.LINK,
                                leadingIconSize = 24f,
                                topRadius = topRadius,
                                bottomRadius = bottomRadius,
                                separatorVisible = separatorVisible,
                                env = env,
                                onPressedChange = onPressedChange,
                                onClick = null,
                                trailing = {
                                    ComposePopupSelectButton(
                                        value = currentId,
                                        items = currentEntries.map { it.id to it.name },
                                        onChanged = { selectedId = it },
                                        colors = env.colors,
                                        textScale = env.textScale,
                                        styles = env.styles,
                                    )
                                },
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        VersionHistorySection(
                            loading = historyLoading,
                            available = historyAvailable,
                            versions = versions,
                            busy = busy,
                            env = env,
                            onCompare = { current, other -> compare(current, other, entry.id) },
                            onRollback = { rollbackTarget = it },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubscriptionPicker(
    entries: List<SubscriptionEntry>,
    selectedId: Int,
    env: RulesEnv,
    onSelect: (Int) -> Unit,
) {
    RulesRowsSection(
        title = env.text("ruleVersionsPick"),
        count = entries.size,
        env = env,
    ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
        val entry = entries[index]
        RulesNavRow(
            title = entry.name,
            leadingGlyph = ComposeGlyphs.LINK,
            leadingIconSize = 24f,
            topRadius = topRadius,
            bottomRadius = bottomRadius,
            separatorVisible = separatorVisible,
            env = env,
            onPressedChange = onPressedChange,
            onClick = { onSelect(entry.id) },
            trailing = if (entry.id == selectedId) {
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
        )
    }
}

@Composable
private fun VersionHistorySection(
    loading: Boolean,
    available: Boolean,
    versions: List<RuleVersion>,
    busy: Boolean,
    env: RulesEnv,
    onCompare: (RuleVersion, RuleVersion) -> Unit,
    onRollback: (RuleVersion) -> Unit,
) {
    if (loading) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                color = env.colors.primary,
                strokeWidth = 4.dp,
                trackColor = Color.Transparent,
                modifier = Modifier.size(36.dp),
            )
        }
        return
    }
    if (!available) {
        RulesErrorNotice(message = env.text("ruleVersionsUnavailable"), env = env)
        return
    }
    if (versions.isEmpty()) return
    val current = versions.first()
    RulesRowsSection(
        title = env.text("ruleVersionsHistory"),
        count = versions.size,
        env = env,
    ) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
        val version = versions[index]
        val isCurrent = index == 0
        RulesNavRow(
            title = "${version.hash} · " + env.template(
                "ruleVersionsRuleCount",
                mapOf("count" to version.ruleCount),
            ),
            subtitle = formatVersionTime(version.createdAt),
            leadingGlyph = if (isCurrent) ComposeGlyphs.CIRCLE_CHECK else ComposeGlyphs.CLOCK,
            leadingIconSize = 20f,
            topRadius = topRadius,
            bottomRadius = bottomRadius,
            separatorVisible = separatorVisible,
            env = env,
            onPressedChange = onPressedChange,
            onClick = null,
            trailing = if (isCurrent) {
                {
                    ComposeText(
                        text = env.text("ruleVersionsCurrent"),
                        style = env.styles.body(env.textScale, env.colors.onSurface),
                    )
                }
            } else {
                {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RulesTextButton(
                            label = env.text("ruleVersionsCompare"),
                            env = env,
                            onClick = if (busy) null else ({ onCompare(current, version) }),
                            minWidth = 64f,
                            minHeight = 40f,
                            paddingH = 12f,
                        )
                        RulesTextButton(
                            label = env.text("ruleVersionsRollback"),
                            env = env,
                            onClick = if (busy) null else ({ onRollback(version) }),
                            minWidth = 64f,
                            minHeight = 40f,
                            paddingH = 12f,
                        )
                    }
                }
            },
        )
    }
}
