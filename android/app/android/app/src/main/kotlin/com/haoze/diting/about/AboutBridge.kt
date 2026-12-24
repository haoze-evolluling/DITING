package com.haoze.diting.about

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Flutter 与「关于」及其子页面的桥：
 * - Dart → 原生：`open` 启动 Activity；
 * - 原生 → Dart：`updateState` 推送更新状态，`checkUpdate`/`downloadUpdate`/`installUpdate`
 *   复用 Flutter 侧既有的更新检查、下载与安装实现。
 */
class AboutBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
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
                runCatching { activity.startActivity(AboutActivity.intent(activity, payload)) }
                    .onSuccess { result.success(null) }
                    .onFailure { result.error("open_failed", it.message, null) }
            }
            METHOD_UPDATE_STATE -> {
                val payload = (call.arguments as? Map<*, *>)?.toStringKeys()
                updateListener?.invoke(payload ?: emptyMap())
                result.success(null)
            }
            else -> result.notImplemented()
        }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/about"
        const val METHOD_OPEN = "open"
        const val METHOD_UPDATE_STATE = "updateState"
        const val METHOD_CHECK_UPDATE = "checkUpdate"
        const val METHOD_DOWNLOAD_UPDATE = "downloadUpdate"
        const val METHOD_INSTALL_UPDATE = "installUpdate"

        @Volatile
        private var messenger: BinaryMessenger? = null

        @Volatile
        private var updateListener: ((Map<String, Any?>) -> Unit)? = null

        fun setUpdateListener(listener: ((Map<String, Any?>) -> Unit)?) {
            updateListener = listener
        }

        fun clearUpdateListener() {
            updateListener = null
        }

        suspend fun request(method: String): Result<Map<String, Any?>> =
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
                        method,
                        null,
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
