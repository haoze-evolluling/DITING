package com.haoze.diting.httpsinspection

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/** Flutter 与「HTTPS 检查」独立 Activity 的启动桥。 */
class HttpsInspectionBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    private var channel: MethodChannel? = null

    fun register(messenger: BinaryMessenger) {
        val methodChannel = MethodChannel(messenger, CHANNEL)
        methodChannel.setMethodCallHandler(this)
        channel = methodChannel
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        if (call.method != METHOD_OPEN) {
            result.notImplemented()
            return
        }
        val payload = call.arguments as? Map<*, *>
        runCatching { activity.startActivity(HttpsInspectionActivity.intent(activity, payload)) }
            .onSuccess { result.success(null) }
            .onFailure { result.error("open_failed", it.message, null) }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/https_inspection_page"
        const val METHOD_OPEN = "open"
    }
}
