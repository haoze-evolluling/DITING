package com.haoze.diting.rootpages

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.haoze.diting.MainActivity
import com.haoze.diting.server.ServerActivity
import com.haoze.diting.tools.ToolsActivity
import com.haoze.diting.traffic.TrafficActivity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Flutter 与「应用流量 / 网络工具箱 / 服务器」页面 Activity 的桥。 */
class RootPagesBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    fun register(messenger: BinaryMessenger) {
        RootPageChannel.attach(messenger)
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        val payload = call.arguments as? Map<*, *> ?: emptyMap<String, Any?>()
        val intent = when (call.method) {
            METHOD_OPEN_TRAFFIC -> TrafficActivity.intent(activity, payload)
            METHOD_OPEN_TOOLS -> ToolsActivity.intent(activity, payload)
            METHOD_OPEN_SERVER -> ServerActivity.intent(activity, payload)
            else -> {
                result.notImplemented()
                return
            }
        }
        runCatching { activity.startActivity(intent) }
            .onSuccess { result.success(null) }
            .onFailure { result.error("open_failed", it.message, null) }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/root_pages"
        const val METHOD_OPEN_TRAFFIC = "openTraffic"
        const val METHOD_OPEN_TOOLS = "openTools"
        const val METHOD_OPEN_SERVER = "openServer"
    }
}

/** 原生 Activity 侧向 Dart 取快照 / 转发动作的静态通道。 */
internal object RootPageChannel {
    private const val METHOD_SNAPSHOT = "snapshot"
    private const val METHOD_ACTION = "action"
    private const val KEY_PAGE = "page"
    private const val KEY_SCREEN = "screen"
    private const val KEY_ACTION = "action"

    @Volatile
    private var messenger: BinaryMessenger? = null

    fun attach(messenger: BinaryMessenger) {
        this.messenger = messenger
    }

    suspend fun snapshot(page: String, screen: String): Map<String, Any?>? =
        request(METHOD_SNAPSHOT, mapOf(KEY_PAGE to page, KEY_SCREEN to screen))

    suspend fun action(
        page: String,
        screen: String,
        action: String,
        args: Map<String, Any?> = emptyMap(),
    ): Map<String, Any?>? = request(
        METHOD_ACTION,
        mapOf(KEY_PAGE to page, KEY_SCREEN to screen, KEY_ACTION to action) + args,
    )

    private suspend fun request(method: String, args: Map<String, Any?>): Map<String, Any?>? =
        suspendCancellableCoroutine { continuation ->
            val binaryMessenger = messenger
            if (binaryMessenger == null) {
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }
            runCatching {
                MethodChannel(binaryMessenger, RootPagesBridge.CHANNEL).invokeMethod(
                    method,
                    args,
                    object : MethodChannel.Result {
                        override fun success(result: Any?) {
                            if (continuation.isActive) {
                                continuation.resume(result.asAnyMap())
                            }
                        }

                        override fun error(
                            errorCode: String,
                            errorMessage: String?,
                            errorDetails: Any?,
                        ) {
                            if (continuation.isActive) continuation.resume(null)
                        }

                        override fun notImplemented() {
                            if (continuation.isActive) continuation.resume(null)
                        }
                    },
                )
            }.onFailure {
                if (continuation.isActive) continuation.resume(null)
            }
        }
}

internal fun Any?.asAnyMap(): Map<String, Any?> =
    (this as? Map<*, *>)?.entries?.associate { (it.key?.toString() ?: "") to it.value } ?: emptyMap()

/** 用 `MainActivity` 的 `EXTRA_OPEN_ROUTE` 回到 Flutter 路由（清掉其上的原生页面）。 */
internal fun openFlutterRoute(activity: Activity, route: String) {
    activity.startActivity(
        Intent(activity, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_OPEN_ROUTE, route)
        },
    )
    activity.finish()
}

internal fun startRootActivity(activity: Activity, intent: Intent) {
    activity.startActivity(intent)
    activity.overridePendingTransition(0, 0)
}
