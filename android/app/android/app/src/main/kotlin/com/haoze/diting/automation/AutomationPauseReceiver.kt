package com.haoze.diting.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AutomationPauseReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext: Context = context.applicationContext
        when (intent.action) {
            AutomationContract.ACTION_PAUSE -> {
                val minutes: Int = intent.getIntExtra(
                    AutomationContract.EXTRA_PAUSE_MINUTES,
                    AutomationContract.DEFAULT_PAUSE_MINUTES,
                )
                AutomationPause.pause(appContext, minutes)
            }
            AutomationContract.ACTION_CANCEL_PAUSE -> AutomationPause.resume(appContext)
            else -> return
        }
        StateBroadcaster.broadcast(appContext)
    }
}
