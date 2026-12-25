package com.haoze.diting.datacleanup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeBanner
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeCardList
import com.haoze.diting.composeshared.ComposeCircleLoading
import com.haoze.diting.composeshared.ComposeGlyphs
import com.haoze.diting.composeshared.ComposeListRow
import com.haoze.diting.composeshared.ComposeNoticeDialog
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeSectionCard
import com.haoze.diting.composeshared.ComposeSectionHeader
import com.haoze.diting.composeshared.ComposeText
import com.haoze.diting.composeshared.ComposeTextStyles
import com.haoze.diting.composeshared.ComposeTopBar
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.TablerIcon
import com.haoze.diting.composeshared.showAppSnack
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

internal sealed interface DataCleanupAppScreen {
    data object Main : DataCleanupAppScreen
    data class Category(val id: String) : DataCleanupAppScreen
}

@Composable
internal fun DataCleanupApp(
    state: DataCleanupUiState,
    styles: ComposeTextStyles,
    initialScreen: DataCleanupAppScreen,
    onQuit: () -> Unit,
    onFinish: () -> Unit,
) {
    ProvideFontScale(fontScale = 1f) {
        val colors = state.colors
        val textScale = state.textScale
        val strings = state.strings
        val stack = remember {
            mutableStateListOf<DataCleanupAppScreen>().apply { add(initialScreen) }
        }
        val notice = remember { ComposeNoticeState() }
        val scope = rememberCoroutineScope()
        var running by remember { mutableStateOf<CleanupActionSpec?>(null) }
        val levelTitles = remember(strings) {
            mapOf(
                ComposeBannerLevel.INFO to strings.infoTitle,
                ComposeBannerLevel.SUCCESS to strings.successTitle,
                ComposeBannerLevel.WARNING to strings.warningTitle,
                ComposeBannerLevel.ERROR to strings.errorTitle,
            )
        }
        fun leaveTop() {
            if (stack.size > 1) stack.removeAt(stack.lastIndex) else onFinish()
        }
        fun runAction(action: CleanupActionSpec) {
            if (running != null) return
            notice.showDialog(
                ComposeNoticeDialog(
                    title = action.title,
                    body = action.confirm,
                    confirmLabel = strings.commonConfirm,
                    cancelLabel = strings.cancel,
                    destructive = true,
                    onConfirm = {
                        scope.launch {
                            running = action
                            val result = runCleanup(action.name)
                            running = null
                            val message = result.getOrNull()?.get("message") as? String
                            val exits = (result.getOrNull()?.get("exitsApp") as? Boolean) ?: action.exitsApp
                            if (message != null) {
                                notice.showAppSnack(message, levelTitles, strings.gotIt)
                            } else {
                                notice.showAppSnack(
                                    result.exceptionOrNull()?.message ?: strings.errorTitle,
                                    levelTitles,
                                    strings.gotIt,
                                    level = ComposeBannerLevel.ERROR,
                                )
                            }
                            if (exits) {
                                notice.showDialog(
                                    ComposeNoticeDialog(
                                        title = strings.restartTitle,
                                        body = strings.restartBody,
                                        confirmLabel = strings.quitNow,
                                        onConfirm = onQuit,
                                    ),
                                )
                            }
                        }
                    },
                ),
            )
        }
        BackHandler(onBack = { leaveTop() })
        Box(Modifier.fillMaxSize().background(colors.page)) {
            when (val screen = stack.last()) {
                DataCleanupAppScreen.Main -> {
                    CleanupPage(
                        state = state,
                        styles = styles,
                        title = strings.title,
                        running = running,
                        onBack = { leaveTop() },
                    ) {
                        if (running != null) {
                            RunningBanner(state = state, styles = styles, action = running!!)
                        }
                        ComposeSectionHeader(
                            title = strings.categorySection,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                        ComposeSectionCard {
                            ComposeCardList(count = state.categories.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                                val item = state.categories[index]
                                ComposeListRow(
                                    title = item.title,
                                    subtitle = state.itemCountText(item.actions.size),
                                    colors = colors,
                                    textScale = textScale,
                                    styles = styles,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    leadingGlyph = categoryGlyph(item.id),
                                    leadingIconSize = 20f,
                                    trailing = {
                                        TablerIcon(
                                            glyph = ComposeGlyphs.CHEVRON_RIGHT,
                                            size = 18f,
                                            color = colors.onSurfaceVariant,
                                            styles = styles,
                                        )
                                    },
                                    onClick = { stack.add(DataCleanupAppScreen.Category(item.id)) },
                                    onPressedChange = onPressedChange,
                                )
                            }
                        }
                        state.danger?.let { danger ->
                            ComposeSectionHeader(
                                title = strings.dangerSection,
                                colors = colors,
                                textScale = textScale,
                                styles = styles,
                            )
                            ComposeSectionCard {
                                ComposeCardList(count = 1, colors = colors) { _, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                                    ActionRow(
                                        action = danger,
                                        enabled = running == null,
                                        state = state,
                                        styles = styles,
                                        topRadius = topRadius,
                                        bottomRadius = bottomRadius,
                                        separatorVisible = separatorVisible,
                                        onPressedChange = onPressedChange,
                                        onClick = { runAction(danger) },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        Spacer(Modifier.height(state.bottomInset.dp))
                    }
                }
                is DataCleanupAppScreen.Category -> {
                    val category = state.category(screen.id)
                    val active = running?.takeIf { action ->
                        category.actions.any { it.name == action.name }
                    }
                    CleanupPage(
                        state = state,
                        styles = styles,
                        title = category.title,
                        running = active,
                        onBack = { leaveTop() },
                    ) {
                        if (active != null) {
                            RunningBanner(state = state, styles = styles, action = active)
                        }
                        ComposeSectionHeader(
                            title = strings.itemsSection,
                            colors = colors,
                            textScale = textScale,
                            styles = styles,
                        )
                        ComposeSectionCard {
                            ComposeCardList(count = category.actions.size, colors = colors) { index, topRadius, bottomRadius, separatorVisible, onPressedChange ->
                                val action = category.actions[index]
                                ActionRow(
                                    action = action,
                                    enabled = running == null,
                                    state = state,
                                    styles = styles,
                                    topRadius = topRadius,
                                    bottomRadius = bottomRadius,
                                    separatorVisible = separatorVisible,
                                    onPressedChange = onPressedChange,
                                    onClick = { runAction(action) },
                                )
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        Spacer(Modifier.height(state.bottomInset.dp))
                    }
                }
            }
            ComposeBanner(
                message = notice.banner,
                visible = notice.showBanner,
                colors = colors,
                textScale = textScale,
                styles = styles,
                topInset = state.topInset,
                onHidden = { notice.showBanner = false },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
        notice.dialog?.let { dialog ->
            ComposeAlertDialog(
                dialog = dialog,
                colors = colors,
                textScale = textScale,
                styles = styles,
                onDismiss = { notice.dialog = null },
            )
        }
    }
}

@Composable
private fun CleanupPage(
    state: DataCleanupUiState,
    styles: ComposeTextStyles,
    title: String,
    running: CleanupActionSpec?,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = state.colors
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = state.listTopPadding.dp),
        ) {
            content()
        }
        ComposeTopBar(
            title = title,
            colors = colors,
            textScale = state.textScale,
            styles = styles,
            topInset = state.topInset,
            modifier = Modifier.align(Alignment.TopCenter),
            showBack = true,
            onBack = onBack,
        )
    }
}

@Composable
private fun RunningBanner(
    state: DataCleanupUiState,
    styles: ComposeTextStyles,
    action: CleanupActionSpec,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 12.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ComposeCircleLoading(color = state.colors.primary, size = 16f)
        ComposeText(
            text = state.runningText(action),
            modifier = Modifier.weight(1f),
            style = styles.supporting(state.textScale, state.colors.onSurfaceVariant),
        )
    }
}

@Composable
private fun ActionRow(
    action: CleanupActionSpec,
    enabled: Boolean,
    state: DataCleanupUiState,
    styles: ComposeTextStyles,
    topRadius: Float,
    bottomRadius: Float,
    separatorVisible: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val colors = state.colors
    ComposeListRow(
        title = action.title,
        colors = colors,
        textScale = state.textScale,
        styles = styles,
        topRadius = topRadius,
        bottomRadius = bottomRadius,
        separatorVisible = separatorVisible,
        leadingGlyph = ComposeGlyphs.TRASH,
        leadingIconSize = 20f,
        leadingColor = colors.error,
        titleColor = colors.error,
        onClick = if (enabled) onClick else null,
        onPressedChange = onPressedChange,
    )
}

private fun categoryGlyph(id: String): Int = when (id) {
    "weights" -> ComposeGlyphs.SCALE
    "rules" -> ComposeGlyphs.FILTER
    "storage" -> ComposeGlyphs.DATABASE
    "guides" -> ComposeGlyphs.SETTINGS
    else -> ComposeGlyphs.LOGS
}

private suspend fun runCleanup(action: String): Result<Map<String, Any?>> =
    suspendCancellableCoroutine { continuation ->
        DataCleanupBridge.runAction(action) { result ->
            if (continuation.isActive) continuation.resume(result)
        }
    }
