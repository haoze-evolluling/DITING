package com.haoze.diting.languagesettings

import android.content.Context
import java.util.Locale

internal const val LANGUAGE_PREFS = "dns_vpn_prefs"
internal const val KEY_APP_LANGUAGE_MODE = "app_language_mode"

internal object LanguagePrefs {
    fun read(context: Context): String =
        prefs(context).getString(KEY_APP_LANGUAGE_MODE, "system")
            ?.takeIf { it in setOf("system", "chinese", "english") }
            ?: "system"

    fun write(context: Context, value: String) {
        prefs(context).edit().putString(KEY_APP_LANGUAGE_MODE, value).apply()
    }

    /** 跟随系统时的语言解析：仅 zh / en 受支持，其余回退到首选项 zh（与 Flutter 一致）。 */
    fun systemLanguage(): String =
        if (Locale.getDefault().language == "en") "en" else "zh"

    fun effectiveLanguage(mode: String): String = when (mode) {
        "chinese" -> "zh"
        "english" -> "en"
        else -> systemLanguage()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(LANGUAGE_PREFS, Context.MODE_PRIVATE)
}
