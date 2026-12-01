package com.haoze.diting.server

import android.content.Context
import com.haoze.diting.dataplane.DataPlaneState
import java.util.concurrent.CopyOnWriteArraySet

object ServerProcessState {
    private val lock = Any()
    private val listeners = CopyOnWriteArraySet<(Map<String, Any?>) -> Unit>()

    @Volatile private var runningFlag = false
    @Volatile private var startingFlag = false
    @Volatile private var stoppingFlag = false
    @Volatile private var restartingFlag = false
    @Volatile private var rootFlag = false
    @Volatile private var localFlag = false
    @Volatile private var ipv6BypassFlag = false
    @Volatile private var portValue = 1053
    @Volatile private var addressesValue = listOf<String>()
    @Volatile private var startedAtValue = 0L
    @Volatile private var errorValue: String? = null
    @Volatile private var pidValue = 0L

    val running: Boolean get() = runningFlag
    val starting: Boolean get() = startingFlag
    val stopping: Boolean get() = stoppingFlag
    val restarting: Boolean get() = restartingFlag
    val active: Boolean get() = runningFlag || startingFlag || stoppingFlag || restartingFlag
    val pid: Long get() = pidValue

    fun addListener(listener: (Map<String, Any?>) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (Map<String, Any?>) -> Unit) {
        listeners.remove(listener)
    }

    fun begin(preferRoot: Boolean, localTakeover: Boolean = false) {
        val current = synchronized(lock) {
            runningFlag = false
            startingFlag = true
            stoppingFlag = false
            restartingFlag = false
            rootFlag = preferRoot
            localFlag = localTakeover
            ipv6BypassFlag = false
            portValue = if (preferRoot) 53 else 1053
            addressesValue = emptyList()
            startedAtValue = 0L
            errorValue = null
            pidValue = 0L
            snapshotLocked()
        }
        notifyListeners(current)
    }

    fun ready(
        root: Boolean,
        port: Int,
        addresses: List<String>,
        pid: Long,
        localTakeover: Boolean = false,
        localIpv6Bypass: Boolean = false,
    ) {
        val current = synchronized(lock) {
            runningFlag = true
            startingFlag = false
            stoppingFlag = false
            restartingFlag = false
            rootFlag = root
            localFlag = localTakeover
            ipv6BypassFlag = localTakeover && localIpv6Bypass
            portValue = port
            addressesValue = addresses
            startedAtValue = System.currentTimeMillis()
            errorValue = null
            pidValue = pid
            snapshotLocked()
        }
        notifyListeners(current)
    }

    /** 运行中本机接管状态变化（例如 VPN 连上/断开后重装规则）时更新。 */
    fun updateLocalTakeover(value: Boolean) {
        val current = synchronized(lock) {
            localFlag = value
            if (!value) ipv6BypassFlag = false
            snapshotLocked()
        }
        notifyListeners(current)
    }

    /** 运行中 IPv6 DNS 是否能被接管发生变化（网络切换等）时更新。 */
    fun updateLocalIpv6Bypass(value: Boolean) {
        val current = synchronized(lock) {
            ipv6BypassFlag = localFlag && value
            snapshotLocked()
        }
        notifyListeners(current)
    }

    fun stopping() {
        val current = synchronized(lock) {
            runningFlag = false
            startingFlag = false
            stoppingFlag = true
            restartingFlag = false
            localFlag = false
            ipv6BypassFlag = false
            snapshotLocked()
        }
        notifyListeners(current)
    }

    fun failed(
        message: String,
        root: Boolean = rootFlag,
        port: Int = portValue,
        localTakeover: Boolean = false,
    ) {
        val current = synchronized(lock) {
            runningFlag = false
            startingFlag = false
            stoppingFlag = false
            restartingFlag = false
            rootFlag = root
            localFlag = localTakeover
            ipv6BypassFlag = false
            portValue = port
            addressesValue = emptyList()
            startedAtValue = 0L
            errorValue = message
            pidValue = 0L
            snapshotLocked()
        }
        notifyListeners(current)
    }

    /** 进程意外退出、等待自动重启：保留失败原因，但对外仍是进行中的状态。 */
    fun restarting(
        message: String,
        root: Boolean = rootFlag,
        port: Int = portValue,
        localTakeover: Boolean = localFlag,
    ) {
        val current = synchronized(lock) {
            runningFlag = false
            startingFlag = false
            stoppingFlag = false
            restartingFlag = true
            rootFlag = root
            localFlag = localTakeover
            portValue = port
            addressesValue = emptyList()
            startedAtValue = 0L
            errorValue = message
            pidValue = 0L
            snapshotLocked()
        }
        notifyListeners(current)
    }

    fun stopped() {
        val current = synchronized(lock) {
            runningFlag = false
            startingFlag = false
            stoppingFlag = false
            restartingFlag = false
            localFlag = false
            ipv6BypassFlag = false
            addressesValue = emptyList()
            startedAtValue = 0L
            pidValue = 0L
            snapshotLocked()
        }
        notifyListeners(current)
    }

    fun snapshot(): Map<String, Any?> = synchronized(lock) { snapshotLocked() }

    /**
     * 把状态发布给其他进程。只在 `:dataplane` 进程内调用；主进程只读
     * [DataPlaneState] 的结果。
     */
    fun publish(context: Context, startConfig: Map<String, Any?>? = null) {
        DataPlaneState.publish(
            context,
            DataPlaneState.Mode.SERVER,
            synchronized(lock) { snapshotLocked() },
            startConfig,
        )
    }

    private fun snapshotLocked(): Map<String, Any?> = mapOf(
        "running" to runningFlag,
        "starting" to startingFlag,
        "stopping" to stoppingFlag,
        "restarting" to restartingFlag,
        "root" to rootFlag,
        "localTakeover" to localFlag,
        "localTakeoverIpv6Bypass" to ipv6BypassFlag,
        "port" to portValue,
        "pid" to pidValue,
        "bindAddress" to "0.0.0.0",
        "addresses" to addressesValue,
        "startedAt" to startedAtValue,
        "error" to errorValue,
    )

    private fun notifyListeners(state: Map<String, Any?>) {
        for (listener in listeners) {
            runCatching { listener(state) }
        }
    }
}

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
