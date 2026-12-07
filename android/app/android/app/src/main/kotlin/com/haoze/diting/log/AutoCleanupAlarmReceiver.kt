package com.haoze.diting.log

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AutoCleanupAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AutoCleanupScheduler.ACTION_TICK) return
        AutoCleanupScheduler.enqueueNow(context.applicationContext)
    }
}
