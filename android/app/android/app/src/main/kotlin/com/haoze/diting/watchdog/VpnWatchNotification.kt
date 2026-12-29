package com.haoze.diting.watchdog

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.haoze.diting.MainActivity
import com.haoze.diting.R

object VpnWatchNotification {
    enum class Phase { CHECKING, OCCUPIED, NEEDS_CONSENT }

    private const val REQUEST_OPEN = 2
    private const val REQUEST_STOP = 3

    fun show(
        context: Context,
        channelId: String,
        notificationId: Int,
        modeTitle: String,
        stopIntent: Intent,
        phase: Phase,
    ) {
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (phase == Phase.NEEDS_CONSENT) putExtra(MainActivity.EXTRA_AUTO_START_VPN, true)
        }
        val openPending = PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopPending = PendingIntent.getService(
            context,
            REQUEST_STOP,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val label = context.applicationInfo.loadLabel(context.packageManager).toString()
        val body = when (phase) {
            Phase.CHECKING -> context.getString(R.string.vpn_watch_checking)
            Phase.OCCUPIED -> context.getString(R.string.vpn_watch_occupied)
            Phase.NEEDS_CONSENT -> context.getString(R.string.vpn_watch_needs_consent)
        }
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$label · $modeTitle")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openPending)
            .addAction(0, context.getString(R.string.vpn_notification_stop), stopPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching {
            context.getSystemService(NotificationManager::class.java)
                ?.notify(notificationId, notification)
        }
    }
}
