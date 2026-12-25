package com.haoze.diting.configtransfer

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Flutter 与「备份与迁移」及其子页面的桥：
 * - Dart → 原生：`open` 启动 Activity，`updateState` 推送自动备份、历史与 WebDAV 状态；
 * - 原生 → Dart：`request` 让 Flutter 侧复用既有的导出/导入/备份/恢复/WebDAV 实现，
 *   并取回界面文案与结果对话框数据。
 */
class ConfigTransferBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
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
                runCatching { activity.startActivity(ConfigTransferActivity.intent(activity, payload)) }
                    .onSuccess { result.success(null) }
                    .onFailure { result.error("open_failed", it.message, null) }
            }
            METHOD_UPDATE_STATE -> {
                val payload = (call.arguments as? Map<*, *>)?.toStringKeys()
                stateListener?.invoke(payload ?: emptyMap())
                result.success(null)
            }
            else -> result.notImplemented()
        }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/config_transfer"
        const val METHOD_OPEN = "open"
        const val METHOD_UPDATE_STATE = "updateState"
        const val METHOD_REQUEST = "request"

        @Volatile
        private var messenger: BinaryMessenger? = null

        @Volatile
        private var stateListener: ((Map<String, Any?>) -> Unit)? = null

        fun setStateListener(listener: ((Map<String, Any?>) -> Unit)?) {
            stateListener = listener
        }

        fun clearStateListener() {
            stateListener = null
        }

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
                    if (continuation.isActive) {
                        continuation.resume(Result.failure(error))
                    }
                }
            }
    }
}

internal fun Map<*, *>.toStringKeys(): Map<String, Any?> =
    entries.associate { (key, value) -> key.toString() to value }
