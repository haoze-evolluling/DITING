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

    private var executor: ScheduledExecutorService? = null

    @Synchronized
    fun start(context: Context) {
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
    fun stop() {
        executor?.shutdownNow()
        executor = null
    }
}
