package com.haoze.diting.overlay

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.Messenger
import android.util.Log
import com.haoze.diting.platform.mainThreadHandler

/**
 * `:overlay` 进程里的浮窗宿主。
 *
 * 浮窗会创建一个独立的 Flutter 引擎；把它放在主进程里会让主 UI 进程多背一份
 * Dart VM，引擎崩溃还会连带主进程。这里由主进程的
 * [com.haoze.diting.overlay.FloatingLogOverlay] 通过绑定控制显示/隐藏。
 *
 * 只支持绑定（`BIND_AUTO_CREATE`），不常驻，也不在前台。
 */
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
        // 只支持绑定式调用；被显式 start 时立即退出。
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
        // 通知主进程「用户已关闭浮窗」，避免它在下一次状态同步时立刻重新显示。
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
