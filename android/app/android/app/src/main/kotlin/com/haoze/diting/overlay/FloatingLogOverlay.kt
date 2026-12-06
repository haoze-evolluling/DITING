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

object FloatingLogOverlay {
    private const val TAG = "FloatingLogOverlay"
    internal const val UI_PREFS = "dns_vpn_prefs"
    private const val KEY_ENABLED = "floating_log_enabled"

    private val main = mainThreadHandler()
    private var appContext: Context? = null
    private var vpnRunning = false

    private var appForeground = false
    private var dismissed = false

    private var shown = false
    private var receiverRegistered = false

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
