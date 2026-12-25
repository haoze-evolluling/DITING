package com.haoze.diting.apprules

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Flutter 与「应用规则」独立 Activity 的桥：
 * - Dart → 原生：`open` 启动 Activity；
 * - 原生 → Dart：`request` 复用 Flutter 侧既有规则库读写与索引刷新实现。
 */
class AppRulesBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    private var channel: MethodChannel? = null

    fun register(messenger: BinaryMessenger) {
        Companion.messenger = messenger
        val methodChannel = MethodChannel(messenger, CHANNEL)
        methodChannel.setMethodCallHandler(this)
        channel = methodChannel
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            METHOD_OPEN -> {
                val payload = call.arguments as? Map<*, *>
                runCatching { activity.startActivity(AppRulesActivity.intent(activity, payload)) }
                    .onSuccess { result.success(null) }
                    .onFailure { result.error("open_failed", it.message, null) }
            }
            else -> result.notImplemented()
        }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/app_rules"
        const val METHOD_OPEN = "open"
        const val METHOD_REQUEST = "request"

        @Volatile
        private var messenger: BinaryMessenger? = null

        suspend fun request(method: String, args: Map<String, Any?>): Result<Map<String, Any?>> =
            suspendCancellableCoroutine { continuation ->
                val binaryMessenger = messenger
                if (binaryMessenger == null) {
                    continuation.resume(
                        Result.failure(IllegalStateException("Flutter engine unavailable")),
                    )
                    return@suspendCancellableCoroutine
                }
                runCatching {
                    MethodChannel(binaryMessenger, CHANNEL).invokeMethod(
                        METHOD_REQUEST,
                        mapOf("method" to method, "args" to args),
                        object : MethodChannel.Result {
                            override fun success(result: Any?) {
                                if (continuation.isActive) {
                                    val map = (result as? Map<*, *>)?.toStringKeys() ?: emptyMap()
                                    continuation.resume(Result.success(map))
                                }
                            }

                            override fun error(
                                errorCode: String,
                                errorMessage: String?,
                                errorDetails: Any?,
                            ) {
                                if (continuation.isActive) {
                                    continuation.resume(
                                        Result.failure(
                                            IllegalStateException(errorMessage ?: errorCode),
                                        ),
                                    )
                                }
                            }

                            override fun notImplemented() {
                                if (continuation.isActive) {
                                    continuation.resume(
                                        Result.failure(IllegalStateException("not implemented")),
                                    )
                                }
                            }
                        },
                    )
                }.onFailure { error ->
                    if (continuation.isActive) continuation.resume(Result.failure(error))
                }
            }
    }
}

private fun Map<*, *>.toStringKeys(): Map<String, Any?> =
    entries.associate { (key, value) -> key.toString() to value }
