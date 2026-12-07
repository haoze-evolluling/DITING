package com.haoze.diting.vpn

import android.content.Context
import android.os.PowerManager
import android.util.Log

internal class SpeedTicker(
    private val context: Context,
    private val active: () -> Boolean,
    private val onTick: () -> Unit,
) {
    private val lock = Any()

    @Volatile
    private var thread: Thread? = null

    fun start() {
        synchronized(lock) {
            if (thread?.isAlive == true) return
            thread = Thread({ loop() }, THREAD_NAME).apply {
                isDaemon = true
                start()
            }
        }
    }

    fun stop() {
        val worker = synchronized(lock) {
            val current = thread
            thread = null
            current
        }
        worker?.interrupt()
    }

    private fun loop() {
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        while (active()) {
            val onScreen = power?.isInteractive ?: true
            try {
                Thread.sleep(if (onScreen) SCREEN_ON_INTERVAL_MS else SCREEN_OFF_INTERVAL_MS)
            } catch (interrupted: InterruptedException) {
                return
            }
            runCatching(onTick).onFailure { Log.w(TAG, "speed tick failed", it) }
        }
    }

    private companion object {
        const val TAG = "SpeedTicker"
        const val THREAD_NAME = "diting-speed-ticker"
        const val SCREEN_ON_INTERVAL_MS = 1000L
        const val SCREEN_OFF_INTERVAL_MS = 10_000L
    }
}
