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
