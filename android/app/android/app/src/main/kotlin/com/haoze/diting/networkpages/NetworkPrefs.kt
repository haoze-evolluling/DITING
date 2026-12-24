package com.haoze.diting.networkpages

import android.content.Context

internal const val UI_PREFS = "dns_vpn_prefs"
internal const val WORK_MODE_PREFS = "diting_settings"
internal const val EXPRESS_PREFS = "diting_express_prefs"
internal const val SERVER_PREFS = "diting_server_prefs"
internal const val NOTIFICATION_PREFS = "notification_settings_prefs"
internal const val RUNTIME_STATE_PREFS = "vpn_runtime_state"

internal const val KEY_BLOCK_HTTPS_SVCB = "block_https_svcb_record_types"
internal const val KEY_REBINDING_PROTECTION = "dns_rebinding_protection"
internal const val KEY_DNS64_ENABLED = "dns64_enabled"
internal const val KEY_RATE_LIMIT_ENABLED = "connection_rate_limit_enabled"
internal const val KEY_RATE_LIMIT_RATE = "connection_rate_limit_rate"
internal const val KEY_RATE_LIMIT_BURST = "connection_rate_limit_burst"

internal data class RateLimitSettings(
    val enabled: Boolean = false,
    val rate: Int = DEFAULT_RATE,
    val burst: Int = DEFAULT_BURST,
) {
    companion object {
        const val MIN_RATE = 5
        const val MAX_RATE = 1000
        const val MIN_BURST = 10
        const val MAX_BURST = 2000
        const val DEFAULT_RATE = 50
        const val DEFAULT_BURST = 100

        fun clampRate(value: Int): Int = value.coerceIn(MIN_RATE, MAX_RATE)
        fun clampBurst(value: Int): Int = value.coerceIn(MIN_BURST, MAX_BURST)
    }
}

internal data class PrivacySettings(
    val blockHttpsSvcb: Boolean = false,
    val rebindingProtection: Boolean = false,
)

internal interface RateLimitStore {
    fun read(): RateLimitSettings
    fun setEnabled(value: Boolean)
    fun setRate(value: Int)
    fun setBurst(value: Int)
}

internal interface PrivacyStore {
    fun read(): PrivacySettings
    fun setBlockHttpsSvcb(value: Boolean)
    fun setRebindingProtection(value: Boolean)
}

/** 直接读写 Flutter 侧 `dns_vpn_prefs` 中与连接限速相关的键。 */
internal class PrefsRateLimitStore(context: Context) : RateLimitStore {
    private val prefs = context.applicationContext
        .getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)

    override fun read(): RateLimitSettings = RateLimitSettings(
        enabled = prefs.getBoolean(KEY_RATE_LIMIT_ENABLED, false),
        rate = RateLimitSettings.clampRate(
            prefs.getInt(KEY_RATE_LIMIT_RATE, RateLimitSettings.DEFAULT_RATE),
        ),
        burst = RateLimitSettings.clampBurst(
            prefs.getInt(KEY_RATE_LIMIT_BURST, RateLimitSettings.DEFAULT_BURST),
        ),
    )

    override fun setEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_RATE_LIMIT_ENABLED, value).apply()
    }

    override fun setRate(value: Int) {
        prefs.edit().putInt(KEY_RATE_LIMIT_RATE, RateLimitSettings.clampRate(value)).apply()
    }

    override fun setBurst(value: Int) {
        prefs.edit().putInt(KEY_RATE_LIMIT_BURST, RateLimitSettings.clampBurst(value)).apply()
    }
}

/** 直接读写 Flutter 侧 `dns_vpn_prefs` 中与隐私保护相关的键。 */
internal class PrefsPrivacyStore(context: Context) : PrivacyStore {
    private val prefs = context.applicationContext
        .getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)

    override fun read(): PrivacySettings = PrivacySettings(
        blockHttpsSvcb = prefs.getBoolean(KEY_BLOCK_HTTPS_SVCB, false),
        rebindingProtection = prefs.getBoolean(KEY_REBINDING_PROTECTION, false),
    )

    override fun setBlockHttpsSvcb(value: Boolean) {
        prefs.edit().putBoolean(KEY_BLOCK_HTTPS_SVCB, value).apply()
    }

    override fun setRebindingProtection(value: Boolean) {
        prefs.edit().putBoolean(KEY_REBINDING_PROTECTION, value).apply()
    }
}

/** 运行模式与数据集容器映射，与 Flutter 侧 `AppWorkMode` / `DataSet` 对齐。 */
internal object WorkModePrefs {
    fun workMode(context: Context): String =
        context.applicationContext
            .getSharedPreferences(WORK_MODE_PREFS, Context.MODE_PRIVATE)
            .getString("app_work_mode", "normal")
            ?.takeIf { it.isNotEmpty() } ?: "normal"

    fun isExpress(context: Context): Boolean = workMode(context) == "express"

    fun datasetContainer(context: Context): String = when (workMode(context)) {
        "express" -> EXPRESS_PREFS
        "server" -> SERVER_PREFS
        else -> UI_PREFS
    }

    fun isRunning(context: Context, express: Boolean): Boolean {
        val app = context.applicationContext
        val key = if (express) "express_vpn_running" else "vpn_running"
        val state = app.getSharedPreferences(RUNTIME_STATE_PREFS, Context.MODE_PRIVATE)
        if (state.contains(key)) return state.getBoolean(key, false)
        val fallback = if (express) EXPRESS_PREFS else UI_PREFS
        return app.getSharedPreferences(fallback, Context.MODE_PRIVATE)
            .getBoolean(key, false)
    }
}
