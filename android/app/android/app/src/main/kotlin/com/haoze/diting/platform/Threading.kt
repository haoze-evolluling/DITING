package com.haoze.diting.platform

import android.os.Handler
import android.os.Looper
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService

internal fun singleThreadExecutor(name: String): ExecutorService =
    Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, name).apply { isDaemon = true }
    }

internal fun singleThreadScheduledExecutor(name: String): ScheduledExecutorService =
    Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, name).apply { isDaemon = true }
    }

internal fun mainThreadHandler(): Handler = Handler(Looper.getMainLooper())

internal fun mainThreadHandler(callback: Handler.Callback): Handler =
    Handler(Looper.getMainLooper(), callback)
