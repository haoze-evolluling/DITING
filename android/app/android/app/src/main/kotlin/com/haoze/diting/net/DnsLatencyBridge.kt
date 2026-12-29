package com.haoze.diting.net

import android.content.Context
import com.haoze.diting.platform.ChannelResults
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.util.concurrent.Executors

class DnsLatencyBridge(context: Context) :
    MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/dns_latency"

        private val workers = Executors.newCachedThreadPool { runnable ->
            Thread(runnable, "diting-dns-latency").apply { isDaemon = true }
        }
    }

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "probe" -> probe(call, result)
            else -> result.notImplemented()
        }
    }

    private fun probe(call: MethodCall, result: MethodChannel.Result) {
        val rawProviders = call.argument<List<Map<String, Any?>>>("providers")
        if (rawProviders.isNullOrEmpty()) {
            ChannelResults.error(result, "invalid_args", "providers must not be empty")
            return
        }
        val domain = call.argument<String>("domain").orEmpty().ifBlank { "www.google.com" }
        val attempts = call.argument<Int>("attempts") ?: 3
        val specs = rawProviders.mapNotNull(::toSpec)
        if (specs.isEmpty()) {
            ChannelResults.error(result, "invalid_args", "no valid provider entries")
            return
        }
        workers.execute {
            val samples = specs.map { spec ->
                runCatching { DnsLatencyTester.probeAverage(spec, domain, attempts) }
                    .getOrElse { error ->
                        val (code, args) = DnsLatencyTester.failureOf(error)
                        DnsLatencyTester.Sample(
                            providerId = spec.id,
                            providerName = spec.name,
                            protocol = spec.protocol,
                            elapsedMs = 0L,
                            success = false,
                            message = null,
                            messageCode = code,
                            messageArgs = args,
                            attempts = attempts.coerceAtLeast(1),
                            successCount = 0,
                            elapsedSamplesMs = emptyList(),
                        )
                    }
            }
            ChannelResults.success(result, samples.map { it.toMap() })
        }
    }

    private fun toSpec(map: Map<String, Any?>): DnsLatencyTester.Spec? {
        val id = (map["id"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val url = (map["url"] as? String).orEmpty()
        val host = (map["host"] as? String).orEmpty()
        if (host.isBlank() && url.isBlank()) return null
        return DnsLatencyTester.Spec(
            id = id,
            name = (map["name"] as? String)?.takeIf { it.isNotBlank() } ?: id,
            host = host,
            port = (map["port"] as? Number)?.toInt() ?: 0,
            protocol = DnsLatencyTester.Protocol.fromWire(map["protocol"] as? String),
            url = url,
        )
    }
}
