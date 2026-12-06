package com.haoze.diting.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

internal object BatteryOptimizationProbe {

    private const val POLL_INTERVAL_MS = 100L

    private const val POLL_TIMEOUT_MS = 1200L

    fun isIgnoring(context: Context): Boolean {
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return false
        return power.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun requestIntent(context: Context): Intent {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(Uri.parse("package:${context.packageName}"))
        if (direct.resolveActivity(context.packageManager) != null) return direct
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    }

    fun awaitSettled(context: Context, onSettled: (Boolean) -> Unit) {
        val handler = mainThreadHandler()
        val deadline = System.currentTimeMillis() + POLL_TIMEOUT_MS

        fun poll() {
            val granted = isIgnoring(context)
            if (granted || System.currentTimeMillis() >= deadline) {
                onSettled(granted)
            } else {
                handler.postDelayed(::poll, POLL_INTERVAL_MS)
            }
        }

        poll()
    }
}
