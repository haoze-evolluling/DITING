package com.haoze.diting.foregroundbackground

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/** Flutter 与「前后台行为」独立 Activity 的启动桥。 */
class ForegroundBackgroundBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        if (call.method != METHOD_OPEN) {
            result.notImplemented()
            return
        }
        val payload = call.arguments as? Map<*, *>
        runCatching { activity.startActivity(ForegroundBackgroundActivity.intent(activity, payload)) }
            .onSuccess { result.success(null) }
            .onFailure { result.error("open_failed", it.message, null) }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/foreground_background"
        const val METHOD_OPEN = "open"
    }
}
