package com.haoze.diting.log

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AutoCleanupAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AutoCleanupScheduler.ACTION_TICK) return
        val appContext = context.applicationContext
        val pending = goAsync()
        Thread({
            try {
                AutoCleanupScheduler.enqueueNow(appContext)
            } finally {
                pending.finish()
            }
        }, "diting-auto-cleanup-alarm").apply { isDaemon = true }.start()
    }
}
