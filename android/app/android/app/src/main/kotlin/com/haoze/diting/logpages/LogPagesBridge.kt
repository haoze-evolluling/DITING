package com.haoze.diting.logpages

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/** Flutter 与日志子页面（缓存表 / 竞速 / Bootstrap / 订阅拦截 / 命中排行）的启动桥。 */
class LogPagesBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        val payload = call.arguments as? Map<*, *>
        val screen = when (call.method) {
            METHOD_OPEN_CACHE -> "cache"
            METHOD_OPEN_RACE -> "race"
            METHOD_OPEN_BOOTSTRAP -> "bootstrap"
            METHOD_OPEN_SUBSCRIPTION_STATS -> "subscriptionStats"
            METHOD_OPEN_HIT_RANKING -> "hitRanking"
            else -> {
                result.notImplemented()
                return
            }
        }
        val merged = HashMap<String, Any?>()
        if (payload != null) {
            for ((key, value) in payload) {
                val name = key as? String ?: continue
                merged[name] = value
            }
        }
        merged["screen"] = screen
        runCatching { activity.startActivity(LogSubpageActivity.intent(activity, merged)) }
            .onSuccess { result.success(null) }
            .onFailure { result.error("open_failed", it.message, null) }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/log_pages"
        const val METHOD_OPEN_CACHE = "openCache"
        const val METHOD_OPEN_RACE = "openRace"
        const val METHOD_OPEN_BOOTSTRAP = "openBootstrap"
        const val METHOD_OPEN_SUBSCRIPTION_STATS = "openSubscriptionStats"
        const val METHOD_OPEN_HIT_RANKING = "openHitRanking"
    }
}
