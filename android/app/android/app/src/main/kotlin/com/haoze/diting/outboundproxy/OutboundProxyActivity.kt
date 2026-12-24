package com.haoze.diting.outboundproxy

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
import com.haoze.diting.composeshared.ComposeTokens
import com.haoze.diting.composeshared.ProvideFontScale
import com.haoze.diting.composeshared.luminance
import com.haoze.diting.proxy.PrefsProxyConfigStore
import com.haoze.diting.proxy.ProxyConfigStore

/**
 * 「出站代理」页的独立 Activity：主页面与两个应用选择子页面均以 Jetpack Compose 渲染，
 * 配置直接读写原生 SharedPreferences，不经过 Flutter 平台视图。
 *
 * 主题、字体、字号缩放与本地化文案由 Flutter 侧组装成快照通过 Intent extras 传入。
 */
class OutboundProxyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val base = OutboundProxyUiState.fromPayload(payloadOf(intent.extras))
        val store: ProxyConfigStore = PrefsProxyConfigStore(this)
        enableEdgeToEdge()
        window.setBackgroundDrawable(ColorDrawable(base.colors.page.toArgb()))
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val lightBars = base.colors.page.luminance() > 0.5f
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
                    listTopPadding = topInset + ComposeTokens.PAGE_TOOLBAR_HEIGHT,
                    bottomInset = bottomInset + ComposeTokens.PAGE_BOTTOM_GAP,
                    showBack = true,
                )
            }
            ProvideFontScale(fontScale = 1f) {
                OutboundProxyApp(
                    state = state,
                    store = store,
                    selfPackage = packageName,
                    onFinish = { finish() },
                )
            }
        }
    }

    companion object {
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
            return Intent(context, OutboundProxyActivity::class.java).putExtras(extras)
        }

        private fun payloadOf(bundle: Bundle?): Map<String, Any?> {
            if (bundle == null) return emptyMap()
            val payload = HashMap<String, Any?>(bundle.size())
            for (key in bundle.keySet()) {
                payload[key] = bundle.get(key)
            }
            return payload
        }
    }
}
