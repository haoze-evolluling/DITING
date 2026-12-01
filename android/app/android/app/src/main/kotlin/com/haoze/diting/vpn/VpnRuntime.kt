package com.haoze.diting.vpn

import android.content.Context
import com.haoze.diting.dataplane.DataPlaneState
import com.haoze.diting.engine.Engine
import com.haoze.diting.log.EngineStats
import com.haoze.diting.log.TrafficRateMonitor
import com.haoze.diting.tile.QuickSettingsTileUpdater

/**
 * 一种工作模式的运行时状态与持久化标记。
 *
 * 普通模式与简洁模式各持一个实例，偏好容器与运行标记键都保持原值，
 * 因此两种模式的数据互不影响。
 *
 * 这些字段只在 `:dataplane` 进程内有意义；其他进程通过
 * [DataPlaneState] 读取跨进程状态。
 */
internal class VpnRuntime(
    val mode: DataPlaneState.Mode,
    val prefsName: String,
    private val runningKey: String,
) {
    @Volatile
    var isRunning: Boolean = false

    @Volatile
    var startedAt: Long = 0L

    @Volatile
    var engine: Engine? = null

    @Volatile
    var lastError: String? = null

    @Volatile
    var reclaiming: Boolean = false

    /**
     * 运行标记单独落一个只由 `:dataplane` 进程写的文件。
     *
     * 不能继续写在 [prefsName]（例如 `dns_vpn_prefs`）：那个文件同时保存用户设置，
     * 由主进程写；两个进程写同一个 SharedPreferences 会互相覆盖。
     */
    private fun statePrefs(context: Context) =
        context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)

    fun isPersistedRunning(context: Context): Boolean {
        val current = statePrefs(context)
        if (current.contains(runningKey)) {
            return current.getBoolean(runningKey, false)
        }
        // 旧版本把标记写在设置文件里，升级后读一次做兼容。
        return context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            .getBoolean(runningKey, false)
    }

    fun setPersistedRunning(context: Context, value: Boolean) {
        statePrefs(context).edit()
            .putBoolean(runningKey, value)
            .apply()
        QuickSettingsTileUpdater.requestTileUpdate(context)
    }

    /**
     * 把当前状态发布给其他进程。
     *
     * [broadcast] 为 false 时表示只是统计心跳（1Hz），只写文件不发广播。
     */
    fun publish(
        context: Context,
        startConfig: Map<String, Any?>? = null,
        broadcast: Boolean = true,
    ) {
        val detail = status(context) + mapOf("rates" to trafficRates())
        if (broadcast) {
            DataPlaneState.publish(context, mode, detail, startConfig)
        } else {
            DataPlaneState.publishStats(context, mode, detail)
        }
    }

    fun status(context: Context): Map<String, Any?> = mapOf(
        "running" to isRunning,
        "reclaiming" to reclaiming,
        "persisted" to isPersistedRunning(context),
        "error" to lastError,
        "startedAt" to startedAt,
        "stats" to EngineStats.snapshot(engine),
    )

    fun trafficRates(): Map<String, Any?> {
        if (!isRunning) {
            return mapOf("running" to false, "txBps" to 0L, "rxBps" to 0L)
        }
        val (tx, rx) = TrafficRateMonitor.snapshot()
        return mapOf("running" to true, "txBps" to tx, "rxBps" to rx)
    }

    companion object {
        private const val STATE_PREFS = "vpn_runtime_state"

        const val NORMAL_PREFS = "dns_vpn_prefs"
        const val EXPRESS_PREFS = "express_vpn_prefs"

        val NORMAL = VpnRuntime(DataPlaneState.Mode.NORMAL, NORMAL_PREFS, "vpn_running")

        val EXPRESS = VpnRuntime(DataPlaneState.Mode.EXPRESS, EXPRESS_PREFS, "express_vpn_running")
    }
}
