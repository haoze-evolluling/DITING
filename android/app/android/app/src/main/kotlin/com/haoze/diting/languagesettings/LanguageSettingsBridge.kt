package com.haoze.diting.languagesettings

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/** Flutter 与「语言设置」独立 Activity 的启动桥。 */
class LanguageSettingsBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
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
        runCatching { activity.startActivity(LanguageActivity.intent(activity, payload)) }
            .onSuccess { result.success(null) }
            .onFailure { result.error("open_failed", it.message, null) }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/language_settings"
        const val METHOD_OPEN = "open"
    }
}
