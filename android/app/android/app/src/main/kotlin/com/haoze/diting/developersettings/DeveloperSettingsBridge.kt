package com.haoze.diting.developersettings

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/**
 * Flutter 与「开发者选项」独立 Activity 的桥：
 *
 * - Dart → 原生：`open` 启动 Activity；
 * - 原生 → Dart：`perform` 复用 Flutter 侧既有清理/压测实现并取回结果文案。
 */
class DeveloperSettingsBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    private var channel: MethodChannel? = null

    fun register(messenger: BinaryMessenger) {
        Companion.messenger = messenger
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
        runCatching { activity.startActivity(DeveloperActivity.intent(activity, payload)) }
            .onSuccess { result.success(null) }
            .onFailure { result.error("open_failed", it.message, null) }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/developer_settings"
        const val METHOD_OPEN = "open"
        const val METHOD_PERFORM = "perform"
        const val KEY_ACTION = "action"

        @Volatile
        private var messenger: BinaryMessenger? = null

        /**
         * 调用 Dart 侧执行开发者动作并取回本地化结果文案。
         * 没有可用 Flutter 引擎时返回失败，由调用方降级展示错误。
         */
        fun performAction(
            action: String,
            onResult: (Result<String>) -> Unit,
        ) {
            val binaryMessenger = messenger
            if (binaryMessenger == null) {
                onResult(Result.failure(IllegalStateException("Flutter engine unavailable")))
                return
            }
            runCatching {
                MethodChannel(binaryMessenger, CHANNEL).invokeMethod(
                    METHOD_PERFORM,
                    mapOf(KEY_ACTION to action),
                    object : MethodChannel.Result {
                        override fun success(result: Any?) {
                            onResult(Result.success(result as? String ?: ""))
                        }

                        override fun error(errorCode: String, errorMessage: String?, errorDetails: Any?) {
                            onResult(Result.failure(IllegalStateException(errorMessage ?: errorCode)))
                        }

                        override fun notImplemented() {
                            onResult(Result.failure(IllegalStateException("not implemented")))
                        }
                    },
                )
            }.onFailure { onResult(Result.failure(it)) }
        }
    }
}
