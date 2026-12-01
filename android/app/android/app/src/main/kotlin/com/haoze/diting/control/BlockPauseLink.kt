package com.haoze.diting.control

import android.content.Context
import android.content.SharedPreferences
import com.haoze.diting.automation.AutomationContract
import com.haoze.diting.dataplane.DataPlaneClient
import com.haoze.diting.dataplane.DataPlaneQueryService
import com.haoze.diting.dataplane.DataPlaneState
import com.haoze.diting.engine.TunnelEngine

internal object BlockPauseLink {

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(AutomationContract.PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * 自动化在主进程里执行，引擎位于 `:dataplane`；这里异步下发，不阻塞广播/主线程。
     * 暂停偏好本身由主进程写入，数据面收到请求后再读同一份值下发给引擎。
     */
    fun apply(context: Context) {
        val app = context.applicationContext
        // 主进程刚写过暂停设置，这里把值一并带给数据面，避免对面读到过期缓存。
        val prefs = prefs(app)
        val pausedUntil = prefs.getLong(AutomationContract.KEY_PAUSED_UNTIL_MS, 0L)
        val allowlistOnly = prefs.getBoolean(AutomationContract.KEY_ALLOWLIST_ONLY, false)
        Thread({
            for (mode in DataPlaneState.Mode.entries) {
                if (!DataPlaneState.isRunning(app, mode)) continue
                DataPlaneClient.call(
                    app,
                    mode,
                    DataPlaneQueryService.OP_APPLY_PAUSE,
                    org.json.JSONObject()
                        .put("pausedUntil", pausedUntil)
                        .put("allowlistOnly", allowlistOnly),
                )
            }
        }, "diting-pause-link").apply { isDaemon = true }.start()
    }

    fun applyTo(context: Context, engine: TunnelEngine) {
        val prefs = prefs(context)
        engine.setBlockPause(prefs.getLong(AutomationContract.KEY_PAUSED_UNTIL_MS, 0L))
        engine.setAllowlistOnly(prefs.getBoolean(AutomationContract.KEY_ALLOWLIST_ONLY, false))
    }
}
