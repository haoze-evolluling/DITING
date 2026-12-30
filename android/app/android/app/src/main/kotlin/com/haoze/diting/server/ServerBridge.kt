package com.haoze.diting.server

import android.content.Context
import com.haoze.diting.dataplane.DataPlaneClient
import com.haoze.diting.dataplane.DataPlaneQueryService
import com.haoze.diting.dataplane.DataPlaneState
import com.haoze.diting.platform.ChannelResults
import com.haoze.diting.platform.DisposableBridge
import com.haoze.diting.platform.mainThreadHandler
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class ServerBridge(
    private val context: Context,
    private val messenger: BinaryMessenger,
) : MethodChannel.MethodCallHandler, DisposableBridge {
    private val threadId = AtomicInteger(1)
    private val io = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "diting-server-bridge-${threadId.getAndIncrement()}").apply {
            isDaemon = true
        }
    }
    private val mainHandler = mainThreadHandler()
    private var statusHandler: StatusStreamHandler? = null

    fun register() {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
        val handler = StatusStreamHandler()
        statusHandler = handler
        EventChannel(messenger, STATUS_CHANNEL).setStreamHandler(handler)
    }

    override fun dispose() {
        statusHandler?.onCancel(null)
        statusHandler = null
        io.shutdown()
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "start" -> start(call, result)
            "stop" -> respondAsync(result) { ServerDnsService.stop(context) }
            "status" -> respondAsync(result) { ServerDnsService.status(context) }
            "probe_root" -> probeRoot(result)
            "launch_settings" -> respondAsync(result) { launchSettings() }
            "set_launch_settings" -> setLaunchSettings(call, result)
            "cache_launch_flags" -> cacheLaunchFlags(call, result)
            "apply_dns_config" -> applyDnsConfig(call, result)
            "cache_dns_config" -> cacheDnsConfig(call, result)
            "reload_rules" -> respondAsync(result) {
                ServerDnsService.reloadRules(context)
            }
            "clear_cache" -> io.execute {
                val outcome = DataPlaneClient.call(
                    context,
                    DataPlaneState.Mode.SERVER,
                    DataPlaneQueryService.OP_CLEAR_CACHE,
                )
                ChannelResults.success(result, outcome.ok)
            }
            else -> result.notImplemented()
        }
    }

    private fun <T> respondAsync(result: MethodChannel.Result, block: () -> T) {
        io.execute {
            ChannelResults.ship(result, runCatching(block), "server_failed")
        }
    }

    private fun start(call: MethodCall, result: MethodChannel.Result) {
        val preferRoot = call.argument<Boolean>("preferRoot") ?: false
        val localTakeover = call.argument<Boolean>("localTakeover") ?: false
        val blockDot = call.argument<Boolean>("blockDot") ?: true
        val port = (call.argument<Number>("port"))?.toInt()
        val dnsConfig = call.argument<String>("dnsConfig")
        respondAsync(result) {
            ServerDnsService.start(
                context = context,
                preferRoot = preferRoot,
                dnsConfig = dnsConfig,
                localTakeover = localTakeover,
                blockDot = blockDot,
                port = port,
            )
        }
    }

    private fun applyDnsConfig(call: MethodCall, result: MethodChannel.Result) {
        val dnsConfig = call.argument<String>("dnsConfig")
        if (dnsConfig.isNullOrBlank()) {
            ChannelResults.error(result, "invalid_config", "缺少 DNS 配置")
            return
        }
        respondAsync(result) { ServerDnsService.applyConfig(context, dnsConfig) }
    }

    private fun cacheDnsConfig(call: MethodCall, result: MethodChannel.Result) {
        val dnsConfig = call.argument<String>("dnsConfig")
        if (dnsConfig.isNullOrBlank()) {
            ChannelResults.error(result, "invalid_config", "缺少 DNS 配置")
            return
        }
        ServerPreference.setLastDnsConfig(context, dnsConfig)
        result.success(true)
    }

    private fun launchSettings(): Map<String, Any?> = mapOf(
        "autoStart" to ServerPreference.autoStart(context),
        "autoRestart" to ServerPreference.autoRestart(context),
    )

    private fun setLaunchSettings(call: MethodCall, result: MethodChannel.Result) {
        call.argument<Boolean>("autoStart")?.let {
            ServerPreference.setAutoStart(context, it)
        }
        call.argument<Boolean>("autoRestart")?.let {
            ServerPreference.setAutoRestart(context, it)
        }
        result.success(launchSettings())
    }

    private fun cacheLaunchFlags(call: MethodCall, result: MethodChannel.Result) {
        call.argument<Boolean>("preferRoot")?.let {
            ServerPreference.setPreferRoot(context, it)
        }
        call.argument<Boolean>("localTakeover")?.let {
            ServerPreference.setLocalTakeover(context, it)
        }
        call.argument<Boolean>("blockDot")?.let {
            ServerPreference.setBlockDot(context, it)
        }
        (call.argument<Number>("port"))?.toInt()?.let {
            ServerPreference.setPort(context, it)
        }
        result.success(true)
    }

    private fun probeRoot(result: MethodChannel.Result) {
        io.execute {
            val probe = ServerRoot.probe()
            ChannelResults.success(
                result,
                mapOf(
                    "available" to probe.available,
                    "uid" to probe.uid,
                    "message" to probe.message,
                ),
            )
        }
    }

    private inner class StatusStreamHandler : EventChannel.StreamHandler {
        private var listener: (() -> Unit)? = null

        override fun onListen(arguments: Any?, events: EventChannel.EventSink) {
            val emit: () -> Unit = {
                io.execute {
                    val snapshot = DataPlaneState.detail(
                        context,
                        DataPlaneState.Mode.SERVER,
                    )
                    mainHandler.post { runCatching { events.success(snapshot) } }
                }
            }
            listener = emit
            DataPlaneState.addListener(context, emit)
            emit()
        }

        override fun onCancel(arguments: Any?) {
            listener?.let { DataPlaneState.removeListener(it) }
            listener = null
        }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/server"
        const val STATUS_CHANNEL = "com.haoze.diting/server_status"
    }
}
