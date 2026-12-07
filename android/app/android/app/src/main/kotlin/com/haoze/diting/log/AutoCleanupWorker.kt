package com.haoze.diting.log

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

class AutoCleanupWorker(
    context: Context,
    params: WorkerParameters,
) : Worker(context, params) {
    override fun doWork(): Result {
        runCatching {
            AutoCleanupScheduler.runDue(applicationContext, "worker")
        }
        return Result.success()
    }
}
