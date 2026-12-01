package com.haoze.diting.platform

import com.haoze.diting.log.RuntimeEventLog
import io.flutter.plugin.common.MethodChannel

object ChannelResults {
    private val handler = mainThreadHandler()

    fun success(result: MethodChannel.Result, value: Any?) {
        val payload = if (value is Unit) null else value
        handler.post { result.success(payload) }
    }

    fun error(result: MethodChannel.Result, code: String, error: Throwable) {
        error(result, code, error.reason())
    }

    fun error(result: MethodChannel.Result, code: String, reason: String) {
        RuntimeEventLog.error("channel", "call.failed", "code" to code, "reason" to reason)
        handler.post { result.error(code, null, mapOf("reason" to code)) }
    }

    fun <T> ship(result: MethodChannel.Result, value: Result<T>, code: String) {
        value.fold(
            onSuccess = { success(result, it) },
            onFailure = { error(result, code, it) },
        )
    }
}

/** 异常转可展示文案：优先 message，缺失时退回类名。 */
internal fun Throwable.reason(): String = message ?: javaClass.simpleName
