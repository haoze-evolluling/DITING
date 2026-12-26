package com.haoze.diting.automation

import android.app.Activity
import com.haoze.diting.composeshared.composeIntent
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/** 与 Flutter 侧「自动化与配置」页面的桥：Dart → 原生启动对应 Activity，原生 → Dart 复用按需连接执行。 */
class AutomationPagesBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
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
                val page = payload?.get("page") as? String ?: "automation"
                val target = activityFor(page)
                if (target == null) {
                    result.error("unknown_page", "Unknown automation page: $page", null)
                    return
                }
                runCatching {
                    activity.startActivity(composeIntent(activity, target, payload))
                }.onSuccess { result.success(null) }
                    .onFailure { result.error("open_failed", it.message, null) }
            }
            else -> result.notImplemented()
        }
    }

    internal fun requestOnDemandApply(callback: (String) -> Unit) {
        val methodChannel = channel
        if (methodChannel == null) {
            callback("")
            return
        }
        runCatching {
            methodChannel.invokeMethod(
                METHOD_ON_DEMAND_APPLY,
                null,
                object : MethodChannel.Result {
                    override fun success(result: Any?) {
                        val outcome = (result as? Map<*, *>)?.get("outcome") as? String ?: ""
                        callback(outcome)
                    }

                    override fun error(errorCode: String, errorMessage: String?, errorDetails: Any?) {
                        callback("")
                    }

                    override fun notImplemented() {
                        callback("")
                    }
                },
            )
        }.onFailure { callback("") }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/automation_pages"
        const val METHOD_OPEN = "open"
        const val METHOD_ON_DEMAND_APPLY = "onDemandApply"

        @Volatile
        var relay: AutomationPagesBridge? = null

        fun activityFor(page: String): Class<out Activity>? = when (page) {
            "automation" -> AutomationActivity::class.java
            "automationEdit" -> AutomationEditActivity::class.java
            "profiles" -> ProfilesActivity::class.java
            "timetable" -> TimetableActivity::class.java
            "onDemand" -> OnDemandActivity::class.java
            "userAgents" -> UserAgentsActivity::class.java
            else -> null
        }
    }
}
