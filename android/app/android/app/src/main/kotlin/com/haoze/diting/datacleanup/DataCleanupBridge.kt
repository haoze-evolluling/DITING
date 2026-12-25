package com.haoze.diting.datacleanup

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/**
 * Flutter 与「数据清理」独立 Activity 的桥：
 * - Dart → 原生：启动 Activity；
 * - 原生 → Dart：`runCleanup` 复用 Flutter 侧既有清理实现并回传结果文案。
 */
class DataCleanupBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    fun register(messenger: BinaryMessenger) {
        Companion.messenger = messenger
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        val payload = call.arguments as? Map<*, *>
        val intent = when (call.method) {
            METHOD_OPEN_DATA_CLEANUP -> DataCleanupActivity.intent(activity, payload)
            METHOD_OPEN_DATA_CLEANUP_CATEGORY -> DataCleanupActivity.intent(
                activity,
                (payload ?: emptyMap<String, Any?>()) + mapOf(
                    "screen" to "category",
                    "categoryId" to (payload?.get("categoryId") as? String ?: "runtime"),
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
        const val CHANNEL = "com.haoze.diting/data_cleanup"
        const val METHOD_OPEN_DATA_CLEANUP = "openDataCleanup"
        const val METHOD_OPEN_DATA_CLEANUP_CATEGORY = "openDataCleanupCategory"
        const val METHOD_RUN_CLEANUP = "runCleanup"
        const val KEY_ACTION = "action"

        @Volatile
        private var messenger: BinaryMessenger? = null

        fun runAction(
            action: String,
            onResult: (Result<Map<String, Any?>>) -> Unit,
        ) {
            val binaryMessenger = messenger
            if (binaryMessenger == null) {
                onResult(Result.failure(IllegalStateException("Flutter engine unavailable")))
                return
            }
            runCatching {
                MethodChannel(binaryMessenger, CHANNEL).invokeMethod(
                    METHOD_RUN_CLEANUP,
                    mapOf(KEY_ACTION to action),
                    object : MethodChannel.Result {
                        override fun success(result: Any?) {
                            @Suppress("UNCHECKED_CAST")
                            val map = (result as? Map<*, *>)?.entries
                                ?.associate { it.key.toString() to it.value }
                                ?: emptyMap()
                            onResult(Result.success(map))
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
