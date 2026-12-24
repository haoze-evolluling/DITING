package com.haoze.diting.about

import android.content.Context

internal object AboutPrefs {
    private const val CONTAINER = "dns_vpn_prefs"
    private const val KEY_DISABLE_STARTUP_UPDATE_CHECK = "disable_startup_update_check"

    fun readAutoUpdate(context: Context): Boolean {
        val prefs = context.getSharedPreferences(CONTAINER, Context.MODE_PRIVATE)
        return !prefs.getBoolean(KEY_DISABLE_STARTUP_UPDATE_CHECK, true)
    }

    fun writeAutoUpdate(context: Context, enabled: Boolean) {
        context.getSharedPreferences(CONTAINER, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DISABLE_STARTUP_UPDATE_CHECK, !enabled)
            .apply()
    }
}
