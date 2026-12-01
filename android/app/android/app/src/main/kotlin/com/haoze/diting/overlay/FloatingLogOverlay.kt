package com.haoze.diting.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.haoze.diting.platform.mainThreadHandler

/**
 * 浮窗的显示决策（主进程）。
 *
 * 真正的浮窗与第二个 Flutter 引擎在 `:overlay` 进程的 [OverlayHostService]
 * 里创建；这里只根据「VPN 运行 / 应用前后台 / 用户是否关闭 / 权限」决定
 * 何时让宿主显示或隐藏，避免把一份 Dart VM 塞进主 UI 进程。
 */
object FloatingLogOverlay {
    private const val TAG = "FloatingLogOverlay"
    internal const val UI_PREFS = "dns_vpn_prefs"
    private const val KEY_ENABLED = "floating_log_enabled"

    private val main = mainThreadHandler()
    private var appContext: Context? = null
    private var vpnRunning = false

    private var appForeground = false
    private var dismissed = false

    /** 已经要求宿主显示（不等于宿主一定成功创建了窗口）。 */
    private var shown = false
    private var receiverRegistered = false

    /** 注册「用户关闭浮窗」广播；在主进程初始化时调用一次。 */
    fun register(context: Context) = post(context) { registerDismissReceiver(context) }

    fun setVpnRunning(context: Context, running: Boolean) = post(context) {
        vpnRunning = running
        if (!running) dismissed = false
        sync()
    }

    fun setAppForeground(context: Context, foreground: Boolean) = post(context) {
        appForeground = foreground
        if (foreground) dismissed = false
        sync()
    }

    private fun post(context: Context, block: () -> Unit) {
        val app = context.applicationContext
        main.post {
            appContext = app
            block()
        }
    }

    private fun sync() {
        val context = appContext ?: return
        val show = vpnRunning && !appForeground && !dismissed &&
            isEnabled(context) && canDrawOverlays(context)
        if (!show) {
            if (shown) {
                shown = false
                OverlayHostClient.hide(context)
            }
            return
        }
        if (shown) return
        shown = true
        OverlayHostClient.show(context) {
            // 宿主进程断开：只标记为未显示，等下一次状态/前后台变化重新求值。
            shown = false
        }
    }

    private fun registerDismissReceiver(context: Context) {
        if (receiverRegistered) return
        receiverRegistered = true
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                dismissed = true
                sync()
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(OverlayHostService.ACTION_DISMISSED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }.onFailure {
            Log.w(TAG, "register overlay dismiss receiver failed", it)
            receiverRegistered = false
        }
    }

    private fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun canDrawOverlays(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
}
