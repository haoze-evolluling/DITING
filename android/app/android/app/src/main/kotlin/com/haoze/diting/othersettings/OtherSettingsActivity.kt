package com.haoze.diting.othersettings

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import com.haoze.diting.MainActivity
import com.haoze.diting.composeshared.composeJsonPayload
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.developersettings.DeveloperActivity
import com.haoze.diting.languagesettings.LanguageActivity
import com.haoze.diting.modepages.ModeOnboardingActivity
import com.haoze.diting.modepages.ModeSelectActivity

/**
 * 「其他设置」页的独立 Activity：直接以 Jetpack Compose 渲染 [OtherSettingsScreen]，
 * 不再经过 Flutter 平台视图，因此触摸事件无需经过 Flutter 手势竞技场。
 *
 * 主题、字体、字号缩放与本地化文案仍由 Flutter 侧组装成快照，通过 [intent] 的 extras
 * 传入；状态栏/导航栏内边距与返回按钮由本 Activity 自己决定。
 */
class OtherSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = OtherSettingsUiState.fromPayload(payloadOf(intent.extras))
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(base.pageColor.toArgb()))
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val lightBars = base.pageColor.luminance() > 0.5f
        controller.isAppearanceLightStatusBars = lightBars
        controller.isAppearanceLightNavigationBars = lightBars
        setContent {
            val density = LocalDensity.current
            val bars = WindowInsets.systemBars
            val topInset = with(density) { bars.getTop(this).toDp().value }
            val bottomInset = with(density) { bars.getBottom(this).toDp().value }
            val state = remember(base, topInset, bottomInset) {
                base.copy(
                    topInset = topInset,
                    listTopPadding = topInset + OtherSettingsTokens.PAGE_TOOLBAR_HEIGHT,
                    bottomInset = bottomInset + OtherSettingsTokens.PAGE_BOTTOM_GAP,
                    showBack = true,
                )
            }
            OtherSettingsScreen(state = state, onAction = ::handleAction)
        }
    }

    private fun handleAction(action: String) {
        if (action == OtherSettingsActions.BACK) {
            finish()
            return
        }
        // 子页面已迁移为独立 Activity：直接携带内嵌快照启动，返回时仍停留在「其他设置」。
        val embedded = when (action) {
            OtherSettingsActions.MODE_SELECT -> KEY_SUB_MODE_SELECT
            OtherSettingsActions.MODE_ONBOARDING -> KEY_SUB_ONBOARDING
            OtherSettingsActions.LANGUAGE -> KEY_SUB_LANGUAGE
            OtherSettingsActions.DEVELOPER -> KEY_SUB_DEVELOPER
            else -> null
        }
        if (embedded != null) {
            val payload = composeJsonPayload(intent?.getStringExtra(embedded))
            if (payload != null) {
                val target = when (action) {
                    OtherSettingsActions.MODE_SELECT -> ModeSelectActivity.intent(this, payload)
                    OtherSettingsActions.MODE_ONBOARDING -> ModeOnboardingActivity.intent(this, payload)
                    OtherSettingsActions.LANGUAGE -> LanguageActivity.intent(this, payload)
                    else -> DeveloperActivity.intent(this, payload)
                }
                startActivity(target)
                return
            }
        }
        val route = routeOf(action) ?: return
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(MainActivity.EXTRA_OPEN_ROUTE, route)
            },
        )
        finish()
    }

    companion object {
        const val KEY_SUB_MODE_SELECT = "subModeSelect"
        const val KEY_SUB_ONBOARDING = "subOnboarding"
        const val KEY_SUB_LANGUAGE = "subLanguage"
        const val KEY_SUB_DEVELOPER = "subDeveloper"

        private const val ROUTE_MODE_SELECT = "/mode/select"
        private const val ROUTE_MODE_ONBOARDING = "/mode/onboarding"
        private const val ROUTE_LANGUAGE = "/settings/language"
        private const val ROUTE_DEVELOPER = "/developer"

        /** 把 Flutter 下发的界面快照写入 Intent extras。 */
        fun intent(context: Context, payload: Map<*, *>?): Intent {
            val extras = Bundle()
            payload?.forEach { (rawKey, value) ->
                val key = rawKey as? String ?: return@forEach
                when (value) {
                    null -> Unit
                    is Boolean -> extras.putBoolean(key, value)
                    is Int -> extras.putInt(key, value)
                    is Long -> extras.putLong(key, value)
                    is Float -> extras.putFloat(key, value)
                    is Double -> extras.putDouble(key, value)
                    is String -> extras.putString(key, value)
                    is Number -> extras.putDouble(key, value.toDouble())
                }
            }
            return Intent(context, OtherSettingsActivity::class.java).putExtras(extras)
        }

        @Suppress("DEPRECATION")
        private fun payloadOf(bundle: Bundle?): Map<String, Any?> {
            if (bundle == null) {
                return emptyMap()
            }
            val payload = HashMap<String, Any?>(bundle.size())
            for (key in bundle.keySet()) {
                payload[key] = bundle.get(key)
            }
            return payload
        }

        private fun routeOf(action: String): String? = when (action) {
            OtherSettingsActions.MODE_SELECT -> ROUTE_MODE_SELECT
            OtherSettingsActions.MODE_ONBOARDING -> ROUTE_MODE_ONBOARDING
            OtherSettingsActions.LANGUAGE -> ROUTE_LANGUAGE
            OtherSettingsActions.DEVELOPER -> ROUTE_DEVELOPER
            else -> null
        }
    }
}
