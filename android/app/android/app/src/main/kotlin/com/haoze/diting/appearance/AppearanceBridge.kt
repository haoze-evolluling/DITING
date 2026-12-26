package com.haoze.diting.appearance

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

class AppearanceBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    private var channel: MethodChannel? = null

    fun register(messenger: BinaryMessenger) {
        val methodChannel = MethodChannel(messenger, CHANNEL)
        methodChannel.setMethodCallHandler(this)
        channel = methodChannel
        relay = this
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            METHOD_OPEN -> {
                val payload = call.arguments as? Map<*, *>
                runCatching { activity.startActivity(AppearanceActivity.intent(activity, payload)) }
                    .onSuccess { result.success(null) }
                    .onFailure { result.error("open_failed", it.message, null) }
            }
            else -> result.notImplemented()
        }
    }

    internal fun requestSnapshot(callback: (AppearanceUiState?) -> Unit) {
        val methodChannel = channel
        if (methodChannel == null) {
            callback(null)
            return
        }
        runCatching {
            methodChannel.invokeMethod(
                METHOD_SNAPSHOT,
                null,
                object : MethodChannel.Result {
                    override fun success(result: Any?) {
                        val map = result as? Map<*, *>
                        callback(if (map == null) null else AppearanceUiState.fromPayload(map))
                    }

                    override fun error(errorCode: String, errorMessage: String?, errorDetails: Any?) {
                        callback(null)
                    }

                    override fun notImplemented() {
                        callback(null)
                    }
                },
            )
        }.onFailure { callback(null) }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/appearance"
        const val METHOD_OPEN = "open"
        const val METHOD_SNAPSHOT = "snapshot"
        @Volatile
        var relay: AppearanceBridge? = null
    }
}
