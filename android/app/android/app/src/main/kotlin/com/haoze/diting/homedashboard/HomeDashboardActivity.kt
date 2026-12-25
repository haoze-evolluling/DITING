package com.haoze.diting.homedashboard

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeBanner
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.composeIntent
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.composeshared.showAppSnack
import com.haoze.diting.overlay.FloatingLogOverlay
import com.haoze.diting.tabpages.TabPageChannel
import com.haoze.diting.tabpages.TabPageKey
import com.haoze.diting.tabpages.openDockDestination
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 「首页」的独立 Activity。 */
class HomeDashboardActivity : ComponentActivity() {
    private val refreshTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = HomeDashboardUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(base.colors.page.toArgb()))
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val lightBars = base.colors.page.luminance() > 0.5f
        controller.isAppearanceLightStatusBars = lightBars
        controller.isAppearanceLightNavigationBars = lightBars
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (base.editing) return
                    openDockDestination(this@HomeDashboardActivity, TabPageKey.HOME, TabPageKey.HOME)
                }
            },
        )
        setContent {
            val density = LocalDensity.current
            val bars = WindowInsets.systemBars
            val topInset = with(density) { bars.getTop(this).toDp().value }
            val bottomInset = with(density) { bars.getBottom(this).toDp().value }
            var latest by remember { mutableStateOf<HomeDashboardUiState?>(null) }
            var localEditing by remember { mutableStateOf<Boolean?>(null) }
            var localOrder by remember { mutableStateOf<List<String>?>(null) }
            val notice = remember { ComposeNoticeState() }
            val scope = rememberCoroutineScope()

            LaunchedEffect(refreshTick.intValue) {
                if (refreshTick.intValue == 0) return@LaunchedEffect
                val snapshot = TabPageChannel.snapshot(TabPageKey.HOME) ?: return@LaunchedEffect
                val next = HomeDashboardUiState.fromPayload(snapshot)
                if (next.cards.isEmpty() && next.dock.isEmpty()) return@LaunchedEffect
                latest = next
                if (localOrder != null && next.cards.map { it.kind } == localOrder) localOrder = null
                if (localEditing != null && next.editing == localEditing) localEditing = null
            }

            // 首页承载动态数据（速率曲线、运行时长、内存占用），约 1s 刷新一次。
            LaunchedEffect(Unit) {
                while (true) {
                    delay(SNAPSHOT_INTERVAL_MILLIS)
                    refreshTick.intValue += 1
                }
            }

            val snapshotState = latest ?: base
            val editing = localEditing ?: snapshotState.editing
            val state = snapshotState
                .withWindowInsets(topInset, bottomInset)
                .let { if (editing) it.copy(title = it.editTitle, editing = true) else it }
            val board = homeBoardOf(snapshotState, localOrder)
            val styles = rememberComposeTextStyles(
                state.chrome.fontFamily,
                state.chrome.fontPath,
                state.chrome.locale,
            )

            fun send(action: String, args: Map<String, Any?> = emptyMap(), then: () -> Unit = {}) {
                scope.launch {
                    val result = TabPageChannel.action(action, args)
                    then()
                    if (result?.get("flutter") == true) finish()
                }
            }

            ComposePopupHost {
                Box(Modifier.fillMaxSize()) {
                HomeDashboardScreen(
                    state = state,
                    board = board,
                    bottomInset = bottomInset,
                    styles = styles,
                    actions = HomeDashboardActions(
                        onTogglePower = { send(ACTION_TOGGLE_POWER) { refreshTick.intValue += 1 } },
                        onToggleEdit = {
                            val next = !editing
                            localEditing = next
                            send(ACTION_SET_EDITING, mapOf("value" to next)) {
                                refreshTick.intValue += 1
                            }
                        },
                        onSwitchMode = { send(ACTION_OPEN_MODE_SELECT) },
                        onSelectDock = { key ->
                            openDockDestination(this@HomeDashboardActivity, TabPageKey.HOME, key)
                        },
                        onCardAction = { action, args ->
                            when (action) {
                                ACTION_COPY -> {
                                    val text = args["text"] as? String ?: ""
                                    copyToClipboard(text, state.strings, notice)
                                }
                                ACTION_MIN_PROVIDERS -> {
                                    notice.showAppSnack(
                                        message = state.providerSheet.strings.minProviders,
                                        levelTitles = state.strings.levelTitles(),
                                        gotItLabel = state.strings.gotIt,
                                    )
                                }
                                else -> send(action, args) { refreshTick.intValue += 1 }
                            }
                        },
                        onReorder = { kinds ->
                            localOrder = kinds
                            send(ACTION_SET_WIDGETS, mapOf("kinds" to kinds)) {
                                refreshTick.intValue += 1
                            }
                        },
                    ),
                )
                ComposeBanner(
                    message = notice.banner,
                    visible = notice.showBanner,
                    colors = state.colors,
                    textScale = state.textScale,
                    styles = styles,
                    topInset = state.chrome.topInset,
                    onHidden = { notice.showBanner = false },
                )
                notice.dialog?.let { dialog ->
                    ComposeAlertDialog(
                        dialog = dialog,
                        colors = state.colors,
                        textScale = state.textScale,
                        styles = styles,
                        onDismiss = { notice.dialog = null },
                    )
                }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshTick.intValue += 1
    }

    override fun onStart() {
        super.onStart()
        FloatingLogOverlay.setAppForeground(this, true)
    }

    override fun onStop() {
        FloatingLogOverlay.setAppForeground(this, false)
        super.onStop()
    }

    companion object {
        const val ACTION_TOGGLE_POWER = "togglePower"
        const val ACTION_SET_EDITING = "setDashboardEditing"
        const val ACTION_SET_WIDGETS = "setDashboardWidgets"
        const val ACTION_OPEN_MODE_SELECT = "openModeSelect"

        private const val SNAPSHOT_INTERVAL_MILLIS = 1000L

        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, HomeDashboardActivity::class.java, payload)
    }
}

private fun HomeDashboardActivity.copyToClipboard(
    text: String,
    strings: HomeStrings,
    notice: ComposeNoticeState,
) {
    val manager = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    manager.setPrimaryClip(android.content.ClipData.newPlainText("diting", text))
    notice.showAppSnack(
        message = homeTemplateText(strings.copied, text),
        levelTitles = strings.levelTitles(),
        gotItLabel = strings.gotIt,
        durationMillis = 1600L,
    )
}

private fun HomeStrings.levelTitles(): Map<Int, String> = mapOf(
    ComposeBannerLevel.INFO to bannerInfo,
    ComposeBannerLevel.SUCCESS to bannerSuccess,
    ComposeBannerLevel.WARNING to bannerWarning,
    ComposeBannerLevel.ERROR to bannerError,
)

/** 本地顺序优先于快照顺序，其余卡片数据仍来自最新快照。 */
private fun homeBoardOf(
    state: HomeDashboardUiState,
    localOrder: List<String>?,
): HomeBoardState {
    if (localOrder == null) {
        return HomeBoardState(cards = state.cards, available = state.available)
    }
    val byKind = state.cards.associateBy { it.kind }
    val cards = localOrder.mapNotNull { byKind[it] }
    val kinds = cards.map { it.kind }.toSet()
    return HomeBoardState(
        cards = cards,
        available = state.available.filterNot { it.kind in kinds },
    )
}

/** 卡片模板文案（`commonCopied('{value}')`）。 */
private fun homeTemplateText(template: String, value: String): String =
    template.replace("{value}", value)

/** 用真实窗口边距覆盖 Flutter 侧下发的快照值（与其它迁移页面一致）。 */
internal fun HomeDashboardUiState.withWindowInsets(
    topInset: Float,
    bottomInset: Float,
): HomeDashboardUiState = copy(
    chrome = chrome.copy(
        topInset = topInset,
        listTopPadding = topInset + ComposeTokens.PAGE_TOOLBAR_HEIGHT,
        bottomInset = bottomInset + ComposeTokens.PAGE_BOTTOM_GAP,
        showBack = false,
    ),
)
