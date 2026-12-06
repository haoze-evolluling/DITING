package com.haoze.diting.vpn

import android.content.Context
import com.haoze.diting.dataplane.DataPlaneState
import com.haoze.diting.engine.Engine
import com.haoze.diting.log.EngineStats
import com.haoze.diting.log.TrafficRateMonitor
import com.haoze.diting.tile.QuickSettingsTileUpdater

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

    private fun statePrefs(context: Context) =
        context.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)

    fun isPersistedRunning(context: Context): Boolean {
        val current = statePrefs(context)
        if (current.contains(runningKey)) {
            return current.getBoolean(runningKey, false)
        }
        return context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            .getBoolean(runningKey, false)
    }

    fun setPersistedRunning(context: Context, value: Boolean) {
        statePrefs(context).edit()
            .putBoolean(runningKey, value)
            .apply()
        QuickSettingsTileUpdater.requestTileUpdate(context)
    }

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
