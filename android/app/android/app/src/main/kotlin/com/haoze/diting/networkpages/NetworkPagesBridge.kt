package com.haoze.diting.networkpages

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/** Flutter 与「连接限速 / 隐私保护 / 连接监控」三个独立 Activity 的启动桥。 */
class NetworkPagesBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    private var channel: MethodChannel? = null

    fun register(messenger: BinaryMessenger) {
        val methodChannel = MethodChannel(messenger, CHANNEL)
        methodChannel.setMethodCallHandler(this)
        channel = methodChannel
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        val payload = call.arguments as? Map<*, *>
        val intent = when (call.method) {
            METHOD_OPEN_RATE_LIMIT -> ConnectionRateLimitActivity.intent(activity, payload)
            METHOD_OPEN_PRIVACY -> PrivacySuiteActivity.intent(activity, payload)
            METHOD_OPEN_MONITOR -> ConnectionMonitorActivity.intent(activity, payload)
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
        const val CHANNEL = "com.haoze.diting/network_pages"
        const val METHOD_OPEN_RATE_LIMIT = "openRateLimit"
        const val METHOD_OPEN_PRIVACY = "openPrivacy"
        const val METHOD_OPEN_MONITOR = "openConnectionMonitor"
    }
}
