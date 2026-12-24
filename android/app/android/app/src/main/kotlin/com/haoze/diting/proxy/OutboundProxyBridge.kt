package com.haoze.diting.proxy

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.haoze.diting.outboundproxy.OutboundProxyActivity
import com.haoze.diting.platform.ChannelResults
import com.haoze.diting.platform.singleThreadExecutor
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

class OutboundProxyBridge(private val context: Context) :
    MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/outbound_proxy"
        const val METHOD_OPEN = "open"

        private val worker = singleThreadExecutor("diting-outbound-proxy")

        fun publishStatus(context: Context, state: String, message: String) {
            PrefsProxyConfigStore.publishStatus(context, state, message)
        }
    }

    private val store = PrefsProxyConfigStore(context)

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "read" -> worker.execute { runCatching { read() }.ship(result) }
            "write" -> worker.execute { runCatching { write(call) }.ship(result) }
            "reset" -> worker.execute { runCatching { reset() }.ship(result) }
            "setStatus" -> {
                val state = call.argument<String>("state") ?: ProxyConfig.DEFAULT_STATUS
                val message = call.argument<String>("message").orEmpty()
                worker.execute {
                    runCatching { PrefsProxyConfigStore.publishStatus(context, state, message) }.ship(result)
                }
            }
            METHOD_OPEN -> {
                val payload = call.arguments as? Map<*, *>
                runCatching {
                    val intent = OutboundProxyActivity.intent(context, payload)
                    if (context !is Activity) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
                    .onSuccess { result.success(null) }
                    .onFailure { result.error("open_failed", it.message, null) }
            }
            else -> result.notImplemented()
        }
    }

    private fun read(): Map<String, Any?> {
        val config = store.read()
        return mapOf(
            "enabled" to config.enabled,
            "protocol" to config.protocol.storageValue,
            "host" to config.host,
            "port" to config.port,
            "username" to config.username,
            "password" to config.password,
            "proxyAppPackage" to config.proxyAppPackage,
            "scope" to config.scope.storageValue,
            "targetPackages" to config.targetPackages.toList(),
            "status" to config.status,
            "statusMessage" to config.statusMessage,
        )
    }

    private fun write(call: MethodCall) {
        val protocol = ProxyProtocol.fromStorageValue(call.argument<String>("protocol"))
        val scope = ProxyScope.fromStorageValue(call.argument<String>("scope"))
        val targets = PrefsProxyConfigStore.normalizeTargets(
            call.argument<List<*>>("targetPackages").orEmpty().filterIsInstance<String>(),
        ).toSet()
        store.write(
            ProxyConfig(
                enabled = call.argument<Boolean>("enabled") ?: false,
                protocol = protocol,
                host = call.argument<String>("host") ?: ProxyConfig.DEFAULT_HOST,
                port = call.argument<Int>("port") ?: ProxyConfig.DEFAULT_PORT,
                username = call.argument<String>("username") ?: "",
                password = call.argument<String>("password") ?: "",
                proxyAppPackage = call.argument<String>("proxyAppPackage") ?: "",
                scope = scope,
                targetPackages = targets,
            ),
        )
    }

    private fun reset() {
        store.reset()
    }

    private fun <T> Result<T>.ship(result: MethodChannel.Result) =
        ChannelResults.ship(result, this, "outbound_proxy_unavailable")
}
