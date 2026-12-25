package com.haoze.diting.dnspages

import android.app.Activity
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/** Flutter 与「解析服务商 / 解析策略 / DNS 缓存 / 服务显示」四个独立 Activity 的启动桥。 */
class DnsPagesBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    private var channel: MethodChannel? = null

    fun register(messenger: BinaryMessenger) {
        val methodChannel = MethodChannel(messenger, CHANNEL)
        methodChannel.setMethodCallHandler(this)
        channel = methodChannel
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        val payload = call.arguments as? Map<*, *>
        val intent = when (call.method) {
            METHOD_OPEN_PROVIDERS -> DnsProviderActivity.intent(activity, payload)
            METHOD_OPEN_RESOLUTION -> DnsResolutionActivity.intent(activity, payload)
            METHOD_OPEN_CACHE -> DnsCacheActivity.intent(activity, payload)
            METHOD_OPEN_VISIBILITY -> ProviderVisibilityActivity.intent(activity, payload)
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
        const val CHANNEL = "com.haoze.diting/dns_pages"
        const val METHOD_OPEN_PROVIDERS = "openProviders"
        const val METHOD_OPEN_RESOLUTION = "openResolution"
        const val METHOD_OPEN_CACHE = "openCache"
        const val METHOD_OPEN_VISIBILITY = "openVisibility"
    }
}
