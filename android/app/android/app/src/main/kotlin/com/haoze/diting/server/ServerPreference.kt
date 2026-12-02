package com.haoze.diting.server

import android.content.Context
import com.haoze.diting.dataplane.DataPlaneState

/** 服务器模式的持久化偏好与最近一次启动配置。 */
object ServerPreference {
    private const val PREFS = "server_mode_prefs"
    private const val RUNTIME_PREFS = "server_runtime_prefs"
    private const val KEY_PREFER_ROOT = "prefer_root"
    private const val KEY_LOCAL_TAKEOVER = "local_takeover"
    private const val KEY_BLOCK_DOT = "block_dot"
    private const val KEY_AUTO_START = "auto_start"
    private const val KEY_AUTO_RESTART = "auto_restart"
    private const val KEY_LAST_DNS_CONFIG = "last_dns_config"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun runtimePrefs(context: Context) =
        context.getSharedPreferences(RUNTIME_PREFS, Context.MODE_PRIVATE)

    private fun putRuntimeBoolean(context: Context, key: String, value: Boolean) {
        runtimePrefs(context).edit().putBoolean(key, value).apply()
    }

    private fun putBoolean(context: Context, key: String, value: Boolean) {
        prefs(context).edit().putBoolean(key, value).apply()
    }

    /**
     * Root 与监听偏好由配置保存和数据面启动时写入 runtime 偏好；开机自启优先读
     * 它，再回退到跨进程状态里的最近一次启动参数与旧设置文件。
     *
     * 读取顺序固定：runtime 偏好 → 跨进程状态中的最近启动参数 → 旧设置文件。
     */
    private fun resolve(
        context: Context,
        key: String,
        stateKey: String,
        default: Boolean,
    ): Boolean {
        val runtime = runtimePrefs(context)
        if (runtime.contains(key)) return runtime.getBoolean(key, default)
        val fromState = DataPlaneState
            .startConfig(context, DataPlaneState.Mode.SERVER)
            ?.get(stateKey) as? Boolean
        if (fromState != null) return fromState
        return prefs(context).getBoolean(key, default)
    }

    fun preferRoot(context: Context): Boolean =
        resolve(context, KEY_PREFER_ROOT, "preferRoot", true)

    fun setPreferRoot(context: Context, value: Boolean) =
        putRuntimeBoolean(context, KEY_PREFER_ROOT, value)

    /** 是否在 Root 下同时接管本机 DNS（不建立 VPN）。 */
    fun localTakeover(context: Context): Boolean =
        resolve(context, KEY_LOCAL_TAKEOVER, "localTakeover", false)

    fun setLocalTakeover(context: Context, value: Boolean) =
        putRuntimeBoolean(context, KEY_LOCAL_TAKEOVER, value)

    /** 本机接管时是否拒绝 TCP 853，阻止应用绕过 53 端口。 */
    fun blockDot(context: Context): Boolean =
        resolve(context, KEY_BLOCK_DOT, "blockDot", true)

    fun setBlockDot(context: Context, value: Boolean) =
        putRuntimeBoolean(context, KEY_BLOCK_DOT, value)

    /** 开机或应用更新后是否自动启动服务器模式。 */
    fun autoStart(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_START, false)

    fun setAutoStart(context: Context, value: Boolean) =
        putBoolean(context, KEY_AUTO_START, value)

    /** 服务器进程意外退出后是否自动重新拉起，默认开启。 */
    fun autoRestart(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_RESTART, true)

    fun setAutoRestart(context: Context, value: Boolean) =
        putBoolean(context, KEY_AUTO_RESTART, value)

    /**
     * 最近一次应用的 DNS 配置文档，供开机自启与进程内重启复用。
     *
     * 数据面进程会把最近一次启动配置发布到跨进程状态里（进程结束后仍保留），
     * 优先读它；偏好文件只作为旧版本与手工缓存（`cache_dns_config`）的回退。
     */
    fun lastDnsConfig(context: Context): String? {
        val fromState = DataPlaneState
            .startConfig(context, DataPlaneState.Mode.SERVER)
            ?.get("dnsConfig") as? String
        if (!fromState.isNullOrBlank()) return fromState
        return prefs(context).getString(KEY_LAST_DNS_CONFIG, null)
    }

    fun setLastDnsConfig(context: Context, value: String) {
        prefs(context).edit().putString(KEY_LAST_DNS_CONFIG, value).apply()
    }
}
