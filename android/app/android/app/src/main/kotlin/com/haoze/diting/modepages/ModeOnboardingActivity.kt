package com.haoze.diting.modepages

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.haoze.diting.MainActivity
import com.haoze.diting.composeshared.ComposeAlertDialog
import com.haoze.diting.composeshared.ComposeBanner
import com.haoze.diting.composeshared.ComposeBannerLevel
import com.haoze.diting.composeshared.ComposeNoticeState
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.composeBundlePayload
import com.haoze.diting.composeshared.composeIntent
import com.haoze.diting.composeshared.fillTemplate
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.composeshared.rememberComposeTextStyles
import com.haoze.diting.composeshared.showAppSnack
import com.haoze.diting.platform.BatteryOptimizationProbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 「使用向导」页的独立 Activity：权限状态与请求直接在原生侧完成。 */
class ModeOnboardingActivity : ComponentActivity() {
    private val permissionStates = mutableStateOf<Map<ModePermission, Boolean>>(emptyMap())
    private val notice = ComposeNoticeState()
    private var pendingPermission: ModePermission? = null

    private val settingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val permission = pendingPermission ?: return@registerForActivityResult
        if (permission == ModePermission.BATTERY) {
            BatteryOptimizationProbe.awaitSettled(this) {
                lifecycleScope.launch {
                    refreshStates()
                    pendingPermission = null
                    finishPermissionRequest(permission)
                }
            }
        } else {
            lifecycleScope.launch {
                refreshStates()
                pendingPermission = null
                finishPermissionRequest(permission)
            }
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        val permission = pendingPermission ?: return@registerForActivityResult
        lifecycleScope.launch {
            refreshStates()
            pendingPermission = null
            finishPermissionRequest(permission)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = ModeOnboardingUiState.fromPayload(composeBundlePayload(intent.extras))
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(base.colors.page.toArgb()))
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val lightBars = base.colors.page.luminance() > 0.5f
        controller.isAppearanceLightStatusBars = lightBars
        controller.isAppearanceLightNavigationBars = lightBars
        val levelTitles = mapOf(
            ComposeBannerLevel.INFO to base.strings.noticeInfo,
            ComposeBannerLevel.SUCCESS to base.strings.noticeSuccess,
            ComposeBannerLevel.WARNING to base.strings.noticeWarning,
            ComposeBannerLevel.ERROR to base.strings.noticeError,
        )
        currentState = base
        currentLevelTitles = levelTitles
        setContent {
            val density = LocalDensity.current
            val bars = WindowInsets.systemBars
            val topInset = with(density) { bars.getTop(this).toDp().value }
            val bottomInset = with(density) { bars.getBottom(this).toDp().value }
            val state = remember(base, topInset, bottomInset) {
                base.copy(
                    chrome = base.chrome.copy(
                        topInset = topInset,
                        listTopPadding = topInset + ComposeTokens.PAGE_TOOLBAR_HEIGHT,
                        bottomInset = bottomInset + ComposeTokens.PAGE_BOTTOM_GAP,
                    ),
                )
            }
            val styles = rememberComposeTextStyles(state.fontFamily, state.fontPath, state.locale)
            val modeKey = remember { ModePrefs.workMode(this@ModeOnboardingActivity) }

            LaunchedEffect(Unit) { refreshStates() }

            fun handleBack() {
                if (state.showBack) finish() else finishAffinity()
            }

            BackHandler(enabled = true) {
                if (notice.dialog != null) notice.dialog = null else handleBack()
            }
            DisposableEffect(Unit) { onDispose { notice.dialog = null } }

            Box(Modifier.fillMaxSize().background(state.colors.page)) {
                ModeOnboardingScreen(
                    state = state,
                    modeKey = modeKey,
                    permissionStates = permissionStates.value,
                    colors = state.colors,
                    styles = styles,
                    actions = ModeOnboardingActions(
                        onBack = { handleBack() },
                        onSkip = {
                            ModePrefs.setOnboardingCompleted(this@ModeOnboardingActivity, true)
                            goHome()
                        },
                        onFinish = {
                            ModePrefs.setWorkModeSelected(this@ModeOnboardingActivity, true)
                            ModePrefs.setOnboardingCompleted(this@ModeOnboardingActivity, true)
                            goHome()
                        },
                        onRequestPermission = { permission -> requestPermission(permission, state, levelTitles) },
                    ),
                )
                ComposeBanner(
                    message = notice.banner,
                    visible = notice.showBanner,
                    colors = state.colors,
                    textScale = state.textScale,
                    styles = styles,
                    topInset = state.topInset,
                    onHidden = { notice.showBanner = false },
                )
                val dialog = notice.dialog
                if (dialog != null) {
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

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { refreshStates() }
    }

    private suspend fun refreshStates() {
        val states = withContext(Dispatchers.IO) {
            ModePermissions.readStates(applicationContext)
        }
        permissionStates.value = states
    }

    private fun requestPermission(
        permission: ModePermission,
        state: ModeOnboardingUiState,
        levelTitles: Map<Int, String>,
    ) {
        if (pendingPermission != null) return
        when (permission) {
            ModePermission.VPN -> {
                val prepare = runCatching { VpnService.prepare(this) }.getOrNull()
                if (prepare == null) {
                    lifecycleScope.launch { refreshStates() }
                    return
                }
                pendingPermission = permission
                runCatching { settingsLauncher.launch(prepare) }
                    .onFailure {
                        pendingPermission = null
                        showStillDenied(permission, state, levelTitles)
                    }
            }
            ModePermission.NOTIFICATION -> {
                if (ModePermissions.isNotificationGranted(this)) {
                    lifecycleScope.launch { refreshStates() }
                    return
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    runCatching { startActivity(ModePermissions.notificationSettingsIntent(this)) }
                    showStillDenied(permission, state, levelTitles)
                    return
                }
                pendingPermission = permission
                permissionLauncher.launch(ModePermissions.PERMISSION_POST_NOTIFICATIONS)
            }
            ModePermission.APP_LIST -> {
                if (ModePermissions.isAppListGranted(this)) {
                    lifecycleScope.launch { refreshStates() }
                    return
                }
                pendingPermission = permission
                permissionLauncher.launch(ModePermissions.PERMISSION_GET_INSTALLED_APPS)
            }
            ModePermission.BATTERY -> {
                if (BatteryOptimizationProbe.isIgnoring(this)) {
                    lifecycleScope.launch { refreshStates() }
                    return
                }
                pendingPermission = permission
                runCatching { settingsLauncher.launch(ModePermissions.batteryRequestIntent(this)) }
                    .onFailure {
                        pendingPermission = null
                        showStillDenied(permission, state, levelTitles)
                    }
            }
        }
    }

    private fun finishPermissionRequest(permission: ModePermission) {
        val state = currentState ?: return
        val levelTitles = currentLevelTitles ?: return
        if (permissionStates.value[permission] == true) return
        if (permission == ModePermission.BATTERY || permission == ModePermission.VPN) {
            showStillDenied(permission, state, levelTitles)
            return
        }
        val opened = runCatching {
            val intent = if (permission == ModePermission.NOTIFICATION) {
                ModePermissions.notificationSettingsIntent(this)
            } else {
                ModePermissions.appSettingsIntent(this)
            }
            startActivity(intent)
            true
        }.getOrDefault(false)
        if (opened) showStillDenied(permission, state, levelTitles)
    }

    private var currentState: ModeOnboardingUiState? = null
    private var currentLevelTitles: Map<Int, String>? = null

    private fun permissionName(permission: ModePermission, state: ModeOnboardingUiState): String =
        when (permission) {
            ModePermission.VPN -> state.strings.permVpn
            ModePermission.NOTIFICATION -> state.strings.permNotification
            ModePermission.APP_LIST -> state.strings.permAppList
            ModePermission.BATTERY -> state.strings.permBattery
        }

    private fun showStillDenied(
        permission: ModePermission,
        state: ModeOnboardingUiState,
        levelTitles: Map<Int, String>,
    ) {
        val message = state.strings.permStillDeniedTemplate.fillTemplate(
            mapOf("name" to permissionName(permission, state)),
        )
        notice.showAppSnack(
            message = message,
            levelTitles = levelTitles,
            gotItLabel = state.strings.gotIt,
            level = ComposeBannerLevel.INFO,
            durationMillis = 2600L,
        )
    }

    private fun goHome() {
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(MainActivity.EXTRA_OPEN_ROUTE, "/")
            },
        )
        finish()
    }

    companion object {
        fun intent(context: Context, payload: Map<*, *>?): Intent =
            composeIntent(context, ModeOnboardingActivity::class.java, payload)
    }
}
