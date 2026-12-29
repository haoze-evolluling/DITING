package com.haoze.diting.log

import android.content.Context
import android.util.Log
import com.haoze.diting.platform.singleThreadScheduledExecutor
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

internal object AutoCleanupServiceLoop {
    private const val TAG = "AutoCleanupServiceLoop"
    private const val INITIAL_DELAY_MS = 30 * 1000L
    private const val INTERVAL_MS = 60 * 60 * 1000L

    const val OWNER_VPN = "vpn"
    const val OWNER_SERVER = "server"

    private val owners = HashSet<String>()
    private var executor: ScheduledExecutorService? = null

    @Synchronized
    fun acquire(context: Context, owner: String) {
        owners.add(owner)
        if (executor != null) return
        val appContext = context.applicationContext
        val scheduler = singleThreadScheduledExecutor("diting-auto-cleanup")
        executor = scheduler
        scheduler.scheduleWithFixedDelay(
            {
                runCatching {
                    AutoCleanupRunner.runDue(appContext, source = "service")
                }.onFailure { Log.w(TAG, "cleanup sweep failed", it) }
            },
            INITIAL_DELAY_MS,
            INTERVAL_MS,
            TimeUnit.MILLISECONDS,
        )
    }

    @Synchronized
    fun release(owner: String) {
        if (!owners.remove(owner)) return
        if (owners.isNotEmpty()) return
        executor?.shutdownNow()
        executor = null
    }

    @Synchronized
    internal fun isRunning(): Boolean = executor != null
}
