package com.haoze.diting.modepages

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/** Flutter 与「运行模式 / 使用向导」独立 Activity 的启动桥。 */
class ModePagesBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    private var channel: MethodChannel? = null

    fun register(messenger: BinaryMessenger) {
        val methodChannel = MethodChannel(messenger, CHANNEL)
        methodChannel.setMethodCallHandler(this)
        channel = methodChannel
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        val payload = call.arguments as? Map<*, *>
        val intent = when (call.method) {
            METHOD_OPEN_MODE_SELECT -> ModeSelectActivity.intent(activity, payload)
            METHOD_OPEN_MODE_ONBOARDING -> ModeOnboardingActivity.intent(activity, payload)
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
        const val CHANNEL = "com.haoze.diting/mode_pages"
        const val METHOD_OPEN_MODE_SELECT = "openModeSelect"
        const val METHOD_OPEN_MODE_ONBOARDING = "openModeOnboarding"
    }
}
