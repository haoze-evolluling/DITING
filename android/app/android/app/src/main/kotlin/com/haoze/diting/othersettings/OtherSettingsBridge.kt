package com.haoze.diting.othersettings

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/**
 * Flutter 与「其他设置」Activity 之间的桥：
 *
 * - Dart → 原生：`open` 启动 Activity（参数为界面快照）、`consumeInitialRoute` 取走待处理路由；
 * - 原生 → Dart：`onRoute`，Activity 点击子入口后由 MainActivity 转发要推入的 Flutter 路由。
 */
class OtherSettingsBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/other_settings"
        const val METHOD_OPEN = "open"
        const val METHOD_CONSUME_INITIAL_ROUTE = "consumeInitialRoute"
        const val METHOD_ON_ROUTE = "onRoute"
    }

    private var channel: MethodChannel? = null
    private var pendingRoute: String? = null

    fun register(messenger: BinaryMessenger) {
        val methodChannel = MethodChannel(messenger, CHANNEL)
        methodChannel.setMethodCallHandler(this)
        channel = methodChannel
    }

    /** MainActivity 首次创建时调用：路由先暂存，等 Dart 侧启动后主动取走。 */
    fun setPendingRoute(route: String?) {
        pendingRoute = route
    }

    /** MainActivity 已在前台时调用：直接下发给 Dart 侧。 */
    fun deliverRoute(route: String) {
        pendingRoute = null
        channel?.invokeMethod(METHOD_ON_ROUTE, route)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            METHOD_OPEN -> {
                val payload = call.arguments as? Map<*, *>
                runCatching { activity.startActivity(OtherSettingsActivity.intent(activity, payload)) }
                    .onSuccess { result.success(null) }
                    .onFailure { result.error("open_failed", it.message, null) }
            }
            METHOD_CONSUME_INITIAL_ROUTE -> {
                val route = pendingRoute
                pendingRoute = null
                result.success(route)
            }
            else -> result.notImplemented()
        }
    }
}
