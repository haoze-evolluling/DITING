package com.haoze.diting.logmode

import android.content.Context
import com.haoze.diting.networkpages.WorkModePrefs

/** 「日志模式 / 自动清理」直接读写 Flutter 侧使用的偏好容器。 */
internal class LogModePrefs(context: Context) {
    private val app = context.applicationContext

    private fun uiPrefs() = app.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)

    private fun datasetPrefs() =
        app.getSharedPreferences(WorkModePrefs.datasetContainer(app), Context.MODE_PRIVATE)

    fun logMode(): String =
        datasetPrefs().getString(KEY_DNS_LOG_MODE, null)?.takeIf { it.isNotEmpty() } ?: "all"

    fun setLogMode(value: String) {
        datasetPrefs().edit().putString(KEY_DNS_LOG_MODE, value).apply()
    }

    fun floatingLogEnabled(): Boolean = uiPrefs().getBoolean(KEY_FLOATING_ENABLED, false)

    fun setFloatingLogEnabled(value: Boolean) {
        uiPrefs().edit().putBoolean(KEY_FLOATING_ENABLED, value).apply()
    }

    fun floatingLogPanelSize(): Int =
        (number(uiPrefs().all[KEY_FLOATING_SIZE])?.toInt() ?: 1).coerceIn(0, 2)

    fun setFloatingLogPanelSize(value: Int) {
        uiPrefs().edit().putInt(KEY_FLOATING_SIZE, value.coerceIn(0, 2)).apply()
    }

    fun floatingLogOpacity(): Float =
        (number(uiPrefs().all[KEY_FLOATING_OPACITY])?.toFloat() ?: 1f).coerceIn(0.3f, 1f)

    fun setFloatingLogOpacity(value: Float) {
        uiPrefs().edit().putFloat(KEY_FLOATING_OPACITY, value.coerceIn(0.3f, 1f)).apply()
    }

    private fun number(value: Any?): Number? = value as? Number

    companion object {
        const val UI_PREFS = "dns_vpn_prefs"
        const val KEY_DNS_LOG_MODE = "dns_log_mode"
        const val KEY_FLOATING_ENABLED = "floating_log_enabled"
        const val KEY_FLOATING_SIZE = "floating_log_panel_size"
        const val KEY_FLOATING_OPACITY = "floating_log_opacity"
    }
}
