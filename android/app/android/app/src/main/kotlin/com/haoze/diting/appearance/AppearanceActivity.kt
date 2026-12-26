package com.haoze.diting.appearance

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeBanner
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposePopupHost
import com.haoze.diting.composeshared.ComposeTextInputDialog
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.composeIntent
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.composeshared.showAppSnack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 「外观」及其全部子页面的独立 Activity：直接读写原生 SharedPreferences，主题快照由 Flutter 侧生成。 */
class AppearanceActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = AppearanceUiState.fromPayload(composeBundlePayload(intent.extras))
        val store = AppearanceStore(applicationContext)
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(base.chrome.colors.page.toArgb()))
        setContent {
            val density = LocalDensity.current
            val bars = WindowInsets.systemBars
            val topInset = with(density) { bars.getTop(this).toDp().value }
            val bottomInset = with(density) { bars.getBottom(this).toDp().value }
            val context = LocalContext.current
            val scope = rememberCoroutineScope()

            var uiState by remember { mutableStateOf(base) }
            var dataState by remember { mutableStateOf(store.load(base.strings)) }
            val stack = remember { mutableStateOf(listOf(base.initialScreen.ifEmpty { "main" })) }
            val screen = stack.value.last()

            val chrome = uiState.chrome
            val resolvedChrome = chrome.copy(
                topInset = topInset,
                listTopPadding = topInset + ComposeTokens.PAGE_TOOLBAR_HEIGHT,
                bottomInset = bottomInset + ComposeTokens.PAGE_BOTTOM_GAP,
                showBack = stack.value.size > 1 || base.chrome.showBack,
            )
            val state = uiState.copy(chrome = resolvedChrome)
            val colors = resolvedChrome.colors
            val styles = rememberComposeTextStyles(
                resolvedChrome.fontFamily,
                resolvedChrome.fontPath,
                resolvedChrome.locale,
            )
            val notice = remember { ComposeNoticeState() }
            val currentData = dataState

            fun reloadLocal() {
                val next = store.load(uiState.strings)
                dataState = next
                val chromeNow = uiState.chrome
                uiState = uiState.copy(
                    chrome = chromeNow.copy(
                        textScale = next.textScale,
                        fontFamily = next.fontFamily,
                        fontPath = next.fontPath(),
                    ),
                )
            }

            fun refreshSnapshot() {
                val bridge = AppearanceBridge.relay ?: return
                bridge.requestSnapshot { fresh ->
                    if (fresh != null) {
                        runOnUiThread {
                            val merged = fresh.copy(initialScreen = uiState.initialScreen)
                            uiState = merged
                            dataState = store.load(merged.strings)
                        }
                    }
                }
            }

            fun showMessage(message: String, level: Int = ComposeBannerLevel.INFO, duration: Long = 1800L) {
                val current = uiState
                val titles = mapOf(
                    ComposeBannerLevel.INFO to current.text("errorSeverityInfo", current.text("commonGotIt")),
                    ComposeBannerLevel.SUCCESS to current.text("commonSuccess", current.text("commonGotIt")),
                    ComposeBannerLevel.WARNING to current.text("errorSeverityWarning", current.text("commonGotIt")),
                    ComposeBannerLevel.ERROR to current.text("errorSeverityError", current.text("commonGotIt")),
                )
                notice.showAppSnack(
                    message = message,
                    levelTitles = titles,
                    gotItLabel = current.text("commonGotIt"),
                    level = level,
                    durationMillis = duration,
                )
            }

            SideEffect {
                window.setBackgroundDrawable(ColorDrawable(colors.page.toArgb()))
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                val lightBars = colors.page.luminance() > 0.5f
                controller.isAppearanceLightStatusBars = lightBars
                controller.isAppearanceLightNavigationBars = lightBars
            }

            var addColorOpen by remember { mutableStateOf(false) }
            var addColor by remember { mutableIntStateOf(0xFF1E293B.toInt()) }
            var hexOpen by remember { mutableStateOf(false) }
            var pendingDeleteColor by remember { mutableStateOf<Int?>(null) }
            var pendingDeleteFont by remember { mutableStateOf<ImportedFont?>(null) }
            var fontImporting by remember { mutableStateOf(false) }

            val wallpaperPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    val imported = withContext(Dispatchers.IO) { store.importWallpaper(uri) }
                    reloadLocal()
                    if (imported == null) {
                        showMessage(uiState.text("backgroundImportFailed"), ComposeBannerLevel.INFO, 2200L)
                    }
                }
            }

            val fontPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri == null) {
                    fontImporting = false
                    return@rememberLauncherForActivityResult
                }
                scope.launch {
                    val strings = uiState.strings
                    val result = withContext(Dispatchers.IO) {
                        store.importFont(uri, strings)
                    }
                    fontImporting = false
                    val imported = result.font
                    if (imported != null) {
                        store.setFontFamily(imported.family)
                        reloadLocal()
                        showMessage(
                            uiState.template("appearanceFontImported", mapOf("name" to imported.label)),
                            ComposeBannerLevel.INFO,
                            1800L,
                        )
                    } else {
                        val message = result.error
                            ?: uiState.text("fontParseFailed")
                        showMessage(message, ComposeBannerLevel.INFO, 1800L)
                    }
                }
            }

            fun navigate(target: String) {
                if (target == screen) return
                stack.value = stack.value + target
            }

            fun back() {
                val current = stack.value
                if (current.size > 1) {
                    stack.value = current.dropLast(1)
                } else {
                    finish()
                }
            }

            fun update(themeChanged: Boolean, block: () -> Unit) {
                block()
                reloadLocal()
                if (themeChanged) refreshSnapshot()
            }

            val env = AppearanceScreenEnv(
                context = context,
                store = store,
                ui = state,
                data = currentData,
                colors = colors,
                textScale = resolvedChrome.textScale,
                styles = styles,
                topInset = resolvedChrome.topInset,
                listTopPadding = resolvedChrome.listTopPadding,
                bottomSpace = resolvedChrome.bottomInset,
                update = ::update,
                snack = { message, level, duration -> showMessage(message, level, duration) },
                navigate = ::navigate,
                back = ::back,
            )

            BackHandler(enabled = true) {
                when {
                    hexOpen -> hexOpen = false
                    addColorOpen -> addColorOpen = false
                    pendingDeleteColor != null -> pendingDeleteColor = null
                    pendingDeleteFont != null -> pendingDeleteFont = null
                    notice.dialog != null -> notice.dialog = null
                    else -> back()
                }
            }
            DisposableEffect(Unit) {
                onDispose { notice.dialog = null }
            }

            ProvideFontScale(fontScale = 1f) {
                ComposePopupHost {
                    Box(Modifier.fillMaxSize().background(colors.page)) {
                        when (screen) {
                            "dayNight" -> DayNightScreen(env, onThemeChanged = ::refreshSnapshot)
                            "color" -> ColorScreen(
                                env = env,
                                swatches = state.swatches,
                                onAddColor = {
                                    addColor = 0xFF1E293B.toInt()
                                    addColorOpen = true
                                },
                                onDeleteColor = { pendingDeleteColor = it },
                                onThemeChanged = ::refreshSnapshot,
                            )
                            "homeOpacity" -> HomeOpacityScreen(env)
                            "bottomBar" -> BottomBarScreen(env)
                            "homeSentence" -> HomeSentenceScreen(env)
                            "notification" -> NotificationScreen(env)
                            "background" -> BackgroundScreen(
                                env = env,
                                onPickImage = { wallpaperPicker.launch(arrayOf("image/*")) },
                            )
                            "feedbackMotion" -> FeedbackMotionScreen(env, onThemeChanged = ::refreshSnapshot)
                            "launcherIcon" -> LauncherIconScreen(env)
                            "fontFamily" -> FontFamilyScreen(
                                env = env,
                                isImporting = fontImporting,
                                onPickFont = {
                                    if (!fontImporting) {
                                        fontImporting = true
                                        runCatching { fontPicker.launch(arrayOf("*/*")) }
                                            .onFailure { fontImporting = false }
                                    }
                                },
                                onDeleteFont = { pendingDeleteFont = it },
                            )
                            "fontSize" -> FontSizeScreen(env)
                            else -> ThemeScreen(
                                ui = state,
                                data = currentData,
                                colors = colors,
                                textScale = resolvedChrome.textScale,
                                styles = styles,
                                topInset = resolvedChrome.topInset,
                                listTopPadding = resolvedChrome.listTopPadding,
                                bottomSpace = resolvedChrome.bottomInset,
                                onBack = ::back,
                                onNavigate = ::navigate,
                                onBottomBarStyle = { style ->
                                    store.setBottomBarStyle(style)
                                    reloadLocal()
                                },
                            )
                        }

                        if (addColorOpen) {
                            AddColorDialog(
                                color = addColor,
                                onColorChange = { addColor = it },
                                onEditHex = { hexOpen = true },
                                onSave = {
                                    val added = store.addColor(addColor)
                                    addColorOpen = false
                                    reloadLocal()
                                    if (!added) {
                                        showMessage(
                                            uiState.text("appearanceColorExists"),
                                            ComposeBannerLevel.INFO,
                                            1800L,
                                        )
                                    } else {
                                        refreshSnapshot()
                                    }
                                },
                                onCancel = { addColorOpen = false },
                                env = env,
                            )
                        }
                        if (hexOpen) {
                            ComposeTextInputDialog(
                                title = uiState.text("appearanceColor"),
                                label = "",
                                hint = "#000000 / rgb(0,0,0)",
                                helper = "",
                                confirmLabel = uiState.text("commonSave"),
                                cancelLabel = uiState.text("uiCancel"),
                                colors = colors,
                                textScale = resolvedChrome.textScale,
                                styles = styles,
                                initialValue = themeColorHex(addColor),
                                validate = { raw ->
                                    if (parseColorInput(raw) == null) {
                                        uiState.text("appearanceColorFormatError")
                                    } else {
                                        null
                                    }
                                },
                                onConfirm = { raw ->
                                    parseColorInput(raw)?.let { addColor = it }
                                    hexOpen = false
                                },
                                onDismiss = { hexOpen = false },
                            )
                        }
                        val deletingColor = pendingDeleteColor
                        if (deletingColor != null) {
                            ConfirmDeleteDialog(
                                title = uiState.text("appearanceColorDeleteTitle"),
                                message = uiState.text("appearanceColorDeleteMessage"),
                                confirmLabel = uiState.text("commonDelete"),
                                env = env,
                                onDismiss = { pendingDeleteColor = null },
                                onConfirm = {
                                    store.removeColor(deletingColor)
                                    pendingDeleteColor = null
                                    reloadLocal()
                                    refreshSnapshot()
                                },
                            )
                        }
                        val deletingFont = pendingDeleteFont
                        if (deletingFont != null) {
                            ConfirmDeleteDialog(
                                title = uiState.text("fontFamilyDeleteTitle"),
                                message = uiState.template(
                                    "fontFamilyDeleteConfirm",
                                    mapOf("name" to deletingFont.label),
                                ),
                                confirmLabel = uiState.text("commonDelete"),
                                env = env,
                                onDismiss = { pendingDeleteFont = null },
                                onConfirm = {
                                    store.deleteFont(deletingFont)
                                    pendingDeleteFont = null
                                    reloadLocal()
                                    showMessage(
                                        uiState.template(
                                            "appearanceFontDeleted",
                                            mapOf("name" to deletingFont.label),
                                        ),
                                        ComposeBannerLevel.INFO,
                                        1800L,
                                    )
                                },
                            )
                        }

                        ComposeBanner(
                            message = notice.banner,
                            visible = notice.showBanner,
                            colors = colors,
                            textScale = resolvedChrome.textScale,
                            styles = styles,
                            topInset = resolvedChrome.topInset,
                            onHidden = { notice.showBanner = false },
                        )
                        val dialog = notice.dialog
                        if (dialog != null) {
                            ComposeAlertDialog(
                                dialog = dialog,
                                colors = colors,
                                textScale = resolvedChrome.textScale,
                                styles = styles,
                                onDismiss = { notice.dialog = null },
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, AppearanceActivity::class.java, payload)
    }
}
