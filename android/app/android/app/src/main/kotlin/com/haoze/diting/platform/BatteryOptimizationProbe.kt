package com.haoze.diting.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * 部分 ROM（如 HyperOS）从系统设置页返回的瞬间尚未把“忽略电池优化”同步给
 * PowerManager，立即读取会得到旧值。这里在有限时间内短间隔轮询，等待状态稳定。
 */
internal object BatteryOptimizationProbe {

    private const val POLL_INTERVAL_MS = 100L

    private const val POLL_TIMEOUT_MS = 1200L

    fun isIgnoring(context: Context): Boolean {
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return false
        return power.isIgnoringBatteryOptimizations(context.packageName)
    }

    /** 优先直达本应用的忽略电池优化页，不支持时退回系统列表页。 */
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
