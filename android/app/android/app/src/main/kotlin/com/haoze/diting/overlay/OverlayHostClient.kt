package com.haoze.diting.overlay

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.util.Log
import com.haoze.diting.platform.mainThreadHandler

/**
 * 主进程到 [OverlayHostService] 的绑定客户端。
 *
 * 使用绑定而不是 `startService`：应用退到后台时正是要显示浮窗的时刻，后台
 * `startService` 会被系统限制；绑定允许后台创建服务，且绑定关系在浮窗显示
 * 期间保持 `:overlay` 进程存活。
 */
internal object OverlayHostClient {
    private const val TAG = "OverlayHostClient"

    private val main = mainThreadHandler()
    private var appContext: Context? = null
    private var connection: ServiceConnection? = null
    private var messenger: Messenger? = null
    private var wantShow = false
    private var onLost: (() -> Unit)? = null

    fun show(context: Context, lost: () -> Unit) = post(context) {
        wantShow = true
        onLost = lost
        bind()
        send(OverlayHostService.MSG_SHOW)
    }

    fun hide(context: Context) = post(context) {
        wantShow = false
        onLost = null
        send(OverlayHostService.MSG_HIDE)
        unbind()
    }

    private fun post(context: Context, block: () -> Unit) {
        val app = context.applicationContext
        main.post {
            appContext = app
            block()
        }
    }

    private fun bind() {
        if (connection != null) return
        val app = appContext ?: return
        val listener = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                messenger = binder?.let(::Messenger)
                if (wantShow) send(OverlayHostService.MSG_SHOW)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                messenger = null
                reportLost()
            }

            override fun onBindingDied(name: ComponentName?) {
                messenger = null
                disconnect()
                reportLost()
            }
        }
        runCatching {
            app.bindService(
                Intent(app, OverlayHostService::class.java),
                listener,
                Context.BIND_AUTO_CREATE,
            )
        }.onSuccess {
            connection = listener
        }.onFailure {
            Log.w(TAG, "bind overlay host failed", it)
        }
    }

    private fun unbind() {
        val active = connection
        connection = null
        messenger = null
        val app = appContext
        if (active != null && app != null) {
            runCatching { app.unbindService(active) }
                .onFailure { Log.w(TAG, "unbind overlay host failed", it) }
        }
    }

    private fun disconnect() {
        val active = connection
        connection = null
        val app = appContext
        if (active != null && app != null) {
            runCatching { app.unbindService(active) }
        }
    }

    private fun send(what: Int) {
        val target = messenger ?: run {
            bind()
            return
        }
        runCatching {
            target.send(Message.obtain(null, what))
        }.onFailure { Log.w(TAG, "overlay host message $what failed", it) }
    }

    /** 宿主进程断开：交给上层重新求值是否需要再次显示。 */
    private fun reportLost() {
        wantShow = false
        val callback = onLost
        onLost = null
        main.post { callback?.invoke() }
    }
}
