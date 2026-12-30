package com.haoze.diting.server

import android.content.Context
import com.haoze.diting.dataplane.DataPlaneState

object ServerPreference {
    private const val PREFS = "server_mode_prefs"
    private const val RUNTIME_PREFS = "server_runtime_prefs"
    private const val KEY_PREFER_ROOT = "prefer_root"
    private const val KEY_LOCAL_TAKEOVER = "local_takeover"
    private const val KEY_BLOCK_DOT = "block_dot"
    private const val KEY_PORT = "port"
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

    fun localTakeover(context: Context): Boolean =
        resolve(context, KEY_LOCAL_TAKEOVER, "localTakeover", false)

    fun setLocalTakeover(context: Context, value: Boolean) =
        putRuntimeBoolean(context, KEY_LOCAL_TAKEOVER, value)

    fun blockDot(context: Context): Boolean =
        resolve(context, KEY_BLOCK_DOT, "blockDot", true)

    fun setBlockDot(context: Context, value: Boolean) =
        putRuntimeBoolean(context, KEY_BLOCK_DOT, value)

    fun port(
        context: Context,
        preferRoot: Boolean = preferRoot(context),
    ): Int {
        val runtime = runtimePrefs(context)
        if (runtime.contains(KEY_PORT)) {
            return ServerPorts.normalize(runtime.getInt(KEY_PORT, 0), preferRoot)
        }
        val fromState = (DataPlaneState
            .startConfig(context, DataPlaneState.Mode.SERVER)
            ?.get("port") as? Number)?.toInt()
        if (fromState != null) {
            return ServerPorts.normalize(fromState, preferRoot)
        }
        val stored = prefs(context).getInt(KEY_PORT, 0)
        if (stored != 0) {
            return ServerPorts.normalize(stored, preferRoot)
        }
        return if (preferRoot) ServerPorts.DEFAULT_ROOT_PORT else ServerPorts.INTERNAL_PORT
    }

    fun setPort(context: Context, value: Int) {
        if (!ServerPorts.isValid(value)) return
        runtimePrefs(context).edit().putInt(KEY_PORT, value).apply()
    }

    fun autoStart(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_START, false)

    fun setAutoStart(context: Context, value: Boolean) =
        putBoolean(context, KEY_AUTO_START, value)

    fun autoRestart(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_RESTART, true)

    fun setAutoRestart(context: Context, value: Boolean) =
        putBoolean(context, KEY_AUTO_RESTART, value)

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
