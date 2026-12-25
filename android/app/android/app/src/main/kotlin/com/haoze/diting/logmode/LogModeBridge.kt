package com.haoze.diting.logmode

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/** Flutter 与「日志模式 / 自动清理」独立 Activity 的启动桥。 */
class LogModeBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        val payload = call.arguments as? Map<*, *>
        val intent = when (call.method) {
            METHOD_OPEN_LOG_MODE -> LogModeActivity.intent(activity, payload)
            METHOD_OPEN_AUTO_CLEANUP -> LogModeActivity.intent(
                activity,
                (payload ?: emptyMap<String, Any?>()) + mapOf("screen" to "autoCleanup"),
            )
            METHOD_OPEN_AUTO_CLEANUP_CATEGORY -> LogModeActivity.intent(
                activity,
                (payload ?: emptyMap<String, Any?>()) + mapOf(
                    "screen" to "autoCleanupCategory",
                    "categoryId" to (payload?.get("categoryId") as? String ?: "dnsLogs"),
                ),
            )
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
        const val CHANNEL = "com.haoze.diting/log_mode"
        const val METHOD_OPEN_LOG_MODE = "openLogMode"
        const val METHOD_OPEN_AUTO_CLEANUP = "openAutoCleanup"
        const val METHOD_OPEN_AUTO_CLEANUP_CATEGORY = "openAutoCleanupCategory"
    }
}
