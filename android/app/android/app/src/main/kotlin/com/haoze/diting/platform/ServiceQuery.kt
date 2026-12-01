package com.haoze.diting.platform

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/** 一次绑定式服务查询的结果。 */
internal sealed interface ServiceReply {
    data class Data(val bundle: Bundle) : ServiceReply
    data object NotBound : ServiceReply
    data object Timeout : ServiceReply
}

/** 绑定失败时的文案，由调用方按服务命名。 */
internal class ServiceBindErrors(
    val noBinder: String,
    val disconnected: String,
    val died: String,
    val nullBinding: String,
)

/**
 * 绑定 [service]、发送 [what] 并等待一条回复，随后立即解绑。
 *
 * 回复经主线程 [Messenger] 分发，因此只能在后台线程调用；[onError] 把错误文案
 * 转成与服务约定的回复 Bundle。
 */
internal fun queryService(
    context: Context,
    service: Class<*>,
    what: Int,
    payload: Bundle,
    timeoutMs: Long,
    errors: ServiceBindErrors,
    onError: (String) -> Bundle,
): ServiceReply {
    val app = context.applicationContext
    val queue = ArrayBlockingQueue<Bundle>(1)
    val reply = Messenger(
        mainThreadHandler { message ->
            queue.offer(message.data ?: Bundle())
            true
        },
    )
    val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null) {
                queue.offer(onError(errors.noBinder))
                return
            }
            runCatching {
                Messenger(binder).send(
                    Message.obtain(null, what).apply {
                        this.data = payload
                        replyTo = reply
                    },
                )
            }.onFailure { queue.offer(onError(it.message ?: it.javaClass.simpleName)) }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            queue.offer(onError(errors.disconnected))
        }

        override fun onBindingDied(name: ComponentName?) {
            queue.offer(onError(errors.died))
        }

        override fun onNullBinding(name: ComponentName?) {
            queue.offer(onError(errors.nullBinding))
        }
    }
    val bound = runCatching {
        app.bindService(Intent(app, service), connection, Context.BIND_AUTO_CREATE)
    }.getOrDefault(false)
    if (!bound) return ServiceReply.NotBound
    val replyBundle = try {
        queue.poll(timeoutMs, TimeUnit.MILLISECONDS)
    } finally {
        runCatching { app.unbindService(connection) }
    }
    return replyBundle?.let(ServiceReply::Data) ?: ServiceReply.Timeout
}
