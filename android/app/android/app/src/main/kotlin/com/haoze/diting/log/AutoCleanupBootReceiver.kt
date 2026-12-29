package com.haoze.diting.log

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AutoCleanupBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in HANDLED_ACTIONS) return
        val appContext = context.applicationContext
        val pending = goAsync()
        Thread({
            try {
                AutoCleanupScheduler.install(appContext)
                AutoCleanupScheduler.enqueueNow(appContext)
            } finally {
                pending.finish()
            }
        }, "diting-auto-cleanup-boot").apply { isDaemon = true }.start()
    }

    companion object {
        private val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}
