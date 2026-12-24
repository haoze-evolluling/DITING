package com.haoze.diting.modepages

import android.content.Context
import com.haoze.diting.networkpages.WorkModePrefs

internal const val MODE_PREFS = "diting_settings"
internal const val KEY_WORK_MODE = "app_work_mode"
internal const val KEY_WORK_MODE_SELECTED = "work_mode_initial_selected"
internal const val KEY_ONBOARDING_COMPLETED = "mode_onboarding_completed"

internal object ModePrefs {
    fun workMode(context: Context): String = WorkModePrefs.workMode(context)

    fun isOnboardingCompleted(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ONBOARDING_COMPLETED, false)

    fun setWorkMode(context: Context, value: String) {
        prefs(context).edit().putString(KEY_WORK_MODE, value).apply()
    }

    fun setWorkModeSelected(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_WORK_MODE_SELECTED, value).apply()
    }

    fun setOnboardingCompleted(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_ONBOARDING_COMPLETED, value).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(MODE_PREFS, Context.MODE_PRIVATE)
}
