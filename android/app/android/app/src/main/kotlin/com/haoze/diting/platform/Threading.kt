package com.haoze.diting.platform

import android.os.Handler
import android.os.Looper
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService

/** 单线程 daemon executor，线程名用于排查。 */
internal fun singleThreadExecutor(name: String): ExecutorService =
    Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, name).apply { isDaemon = true }
    }

/** 单线程 daemon 定时 executor，线程名用于排查。 */
internal fun singleThreadScheduledExecutor(name: String): ScheduledExecutorService =
    Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, name).apply { isDaemon = true }
    }

/** 主线程 Handler。 */
internal fun mainThreadHandler(): Handler = Handler(Looper.getMainLooper())

/** 带回调的主线程 Handler。 */
internal fun mainThreadHandler(callback: Handler.Callback): Handler =
    Handler(Looper.getMainLooper(), callback)
