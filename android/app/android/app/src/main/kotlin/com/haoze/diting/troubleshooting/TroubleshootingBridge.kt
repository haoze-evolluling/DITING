package com.haoze.diting.troubleshooting

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/**
 * Flutter 与「故障排查」独立 Activity 的桥：
 * - Dart → 原生：启动 Activity；
 * - 原生 → Dart：`exportReport` 复用 Flutter 侧诊断报告导出实现。
 */
class TroubleshootingBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    fun register(messenger: BinaryMessenger) {
        Companion.messenger = messenger
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        val payload = call.arguments as? Map<*, *>
        val intent = when (call.method) {
            METHOD_OPEN_TROUBLESHOOTING -> TroubleshootingActivity.intent(activity, payload)
            METHOD_OPEN_ERROR_CODE_DETAIL -> TroubleshootingActivity.intent(
                activity,
                (payload ?: emptyMap<String, Any?>()) + mapOf(
                    "screen" to "codeDetail",
                    "code" to (payload?.get("code") as? String ?: ""),
                ),
            )
            METHOD_OPEN_LOG_CONTENT -> TroubleshootingActivity.intent(
                activity,
                (payload ?: emptyMap<String, Any?>()) + mapOf(
                    "screen" to "logContent",
                    "logKind" to (payload?.get("kind") as? String ?: "runtime"),
                    "logName" to (payload?.get("name") as? String ?: ""),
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
        const val CHANNEL = "com.haoze.diting/troubleshooting_page"
        const val METHOD_OPEN_TROUBLESHOOTING = "openTroubleshooting"
        const val METHOD_OPEN_ERROR_CODE_DETAIL = "openErrorCodeDetail"
        const val METHOD_OPEN_LOG_CONTENT = "openLogContent"
        const val METHOD_EXPORT_REPORT = "exportReport"

        @Volatile
        private var messenger: BinaryMessenger? = null

        fun exportReport(
            selectedCode: String?,
            description: String,
            includeEvents: Boolean,
            onResult: (Boolean) -> Unit,
        ) {
            val binaryMessenger = messenger
            if (binaryMessenger == null) {
                onResult(false)
                return
            }
            runCatching {
                MethodChannel(binaryMessenger, CHANNEL).invokeMethod(
                    METHOD_EXPORT_REPORT,
                    mapOf(
                        "selectedCode" to selectedCode,
                        "description" to description,
                        "includeEvents" to includeEvents,
                    ),
                    object : MethodChannel.Result {
                        override fun success(result: Any?) {
                            onResult(result as? Boolean ?: false)
                        }

                        override fun error(errorCode: String, errorMessage: String?, errorDetails: Any?) {
                            onResult(false)
                        }

                        override fun notImplemented() {
                            onResult(false)
                        }
                    },
                )
            }.onFailure { onResult(false) }
        }
    }
}
