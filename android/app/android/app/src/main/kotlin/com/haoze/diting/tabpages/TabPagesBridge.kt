package com.haoze.diting.tabpages

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.haoze.diting.featurehub.FeatureHubActivity
import com.haoze.diting.homedashboard.HomeDashboardActivity
import com.haoze.diting.logpages.LogDashboardActivity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Flutter 与「首页 / 功能中心 / 日志仪表盘」三个 tab Activity 的桥：
 *
 * - Dart → 原生：`open` 启动对应 Activity（参数为界面快照）；
 * - 原生 → Dart：`snapshot` 拉取最新快照、`route` 推入 Flutter 路由、`action` 复用既有实现。
 */
class TabPagesBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    fun register(messenger: BinaryMessenger) {
        TabPageChannel.attach(messenger)
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            METHOD_OPEN -> {
                val payload = call.arguments as? Map<*, *> ?: emptyMap<String, Any?>()
                val page = payload[KEY_PAGE] as? String ?: ""
                val intent = TabPageIntents.intent(activity, page, payload)
                if (intent == null) {
                    result.notImplemented()
                    return
                }
                runCatching { activity.startActivity(intent) }
                    .onSuccess { result.success(null) }
                    .onFailure { result.error("open_failed", it.message, null) }
            }
            else -> result.notImplemented()
        }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/tab_pages"
        const val METHOD_OPEN = "open"
        const val KEY_PAGE = "page"
    }
}

/** tab 页面在 Flutter 侧的键名。 */
internal object TabPageKey {
    const val HOME = "home"
    const val HUB = "hub"
    const val LOGS = "logs"
}

/** 由 [TabPageKey] 找到对应 Activity 的 Intent。 */
internal object TabPageIntents {
    fun intent(context: Context, page: String, payload: Map<*, *>?): Intent? = when (page) {
        TabPageKey.HUB -> FeatureHubActivity.intent(context, payload)
        TabPageKey.HOME -> HomeDashboardActivity.intent(context, payload)
        TabPageKey.LOGS -> LogDashboardActivity.intent(context, payload)
        else -> null
    }

    /** 该 tab 页面是否已迁移为独立 Activity。 */
    fun isMigrated(page: String): Boolean = when (page) {
        TabPageKey.HUB -> true
        TabPageKey.HOME -> true
        TabPageKey.LOGS -> true
        else -> false
    }

    /** tab 页面在 Flutter 路由里的根路径（未迁移的页面仍由 Flutter 承载）。 */
    fun routeOf(key: String): String = when (key) {
        TabPageKey.HOME -> "/"
        TabPageKey.HUB -> "/hub"
        TabPageKey.LOGS -> "/logs"
        "traffic" -> "/traffic"
        "tools" -> "/tools"
        "settings" -> "/settings"
        else -> "/"
    }
}

/** 原生 Activity 侧向 Dart 取快照 / 转发动作的静态通道。 */
internal object TabPageChannel {
    private const val METHOD_SNAPSHOT = "snapshot"
    private const val METHOD_ROUTE = "route"
    private const val METHOD_ACTION = "action"
    private const val KEY_PAGE = "page"
    private const val KEY_ROUTE = "route"
    private const val KEY_ACTION = "action"

    @Volatile
    private var messenger: BinaryMessenger? = null

    fun attach(messenger: BinaryMessenger) {
        this.messenger = messenger
    }

    fun isAttached(): Boolean = messenger != null

    /** 取某个 tab 页面的最新快照。 */
    suspend fun snapshot(page: String): Map<String, Any?>? =
        request(METHOD_SNAPSHOT, mapOf(KEY_PAGE to page))

    /** 让 Flutter 侧处理路由（未迁移的 tab 页面与子页面跳转）。 */
    suspend fun route(route: String): Boolean = send(METHOD_ROUTE, mapOf(KEY_ROUTE to route))

    /** 复用 Flutter 侧既有实现执行一个动作，回传动作结果。 */
    suspend fun action(action: String, args: Map<String, Any?> = emptyMap()): Map<String, Any?>? =
        request(METHOD_ACTION, mapOf(KEY_ACTION to action) + args)

    private fun send(method: String, args: Any?): Boolean {
        val binaryMessenger = messenger ?: return false
        return runCatching {
            MethodChannel(binaryMessenger, TabPagesBridge.CHANNEL).invokeMethod(method, args)
            true
        }.getOrDefault(false)
    }

    private suspend fun request(method: String, args: Any?): Map<String, Any?>? =
        suspendCancellableCoroutine<Map<*, *>?> { continuation ->
            val binaryMessenger = messenger
            if (binaryMessenger == null) {
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }
            runCatching {
                MethodChannel(binaryMessenger, TabPagesBridge.CHANNEL).invokeMethod(
                    method,
                    args,
                    object : MethodChannel.Result {
                        override fun success(result: Any?) {
                            if (continuation.isActive) {
                                continuation.resume(result as? Map<*, *>)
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
            }.onFailure { error ->
                if (continuation.isActive) continuation.resume(null)
            }
        }?.let { raw -> raw.entries.associate { (key, value) -> key.toString() to value } }
}
