package com.haoze.diting.overlay

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.Messenger
import android.util.Log
import com.haoze.diting.platform.mainThreadHandler

class OverlayHostService : Service() {
    private var window: FloatingLogWindow? = null

    private val messenger = Messenger(
        mainThreadHandler { message ->
            when (message.what) {
                MSG_SHOW -> {
                    show()
                    true
                }
                MSG_HIDE -> {
                    hide()
                    true
                }
                else -> false
            }
        },
    )

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        stopSelf(startId)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        hide()
        super.onDestroy()
    }

    private fun show() {
        if (window != null) return
        if (!FloatingLogOverlay.canDrawOverlays(this)) {
            Log.w(TAG, "overlay permission unavailable")
            return
        }
        val created = FloatingLogWindow(this, ::onDismissed)
        if (created.show()) {
            window = created
        } else {
            created.destroy()
            Log.w(TAG, "floating log window could not be shown")
        }
    }

    private fun hide() {
        window?.destroy()
        window = null
    }

    private fun onDismissed() {
        hide()
        runCatching {
            sendBroadcast(Intent(ACTION_DISMISSED).setPackage(packageName))
        }.onFailure { Log.w(TAG, "dismiss broadcast failed", it) }
    }

    companion object {
        const val ACTION_DISMISSED = "com.haoze.diting.overlay.DISMISSED"
        const val MSG_SHOW = 1
        const val MSG_HIDE = 2

        private const val TAG = "OverlayHostService"
    }
}
