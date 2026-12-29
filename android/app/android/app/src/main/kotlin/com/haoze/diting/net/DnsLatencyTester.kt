package com.haoze.diting.net

import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

object DnsLatencyTester {

    data class Spec(
        val id: String,
        val name: String,
        val host: String,
        val port: Int,
        val protocol: Protocol,
        val url: String = "",
    )

    enum class Protocol(val wire: String) {
        DNS("dns"),
        DOH("doh"),
        DOT("dot");

        companion object {
            fun fromWire(value: String?): Protocol =
                entries.firstOrNull { it.wire == value } ?: DNS
        }
    }

    data class Sample(
        val providerId: String,
        val providerName: String,
        val protocol: Protocol,
        val elapsedMs: Long,
        val success: Boolean,
        val message: String?,
        val messageCode: String?,
        val messageArgs: Map<String, Any?>,
        val attempts: Int,
        val successCount: Int,
        val elapsedSamplesMs: List<Long>,
    ) {
        fun toMap(): Map<String, Any?> = mapOf(
            "providerId" to providerId,
            "providerName" to providerName,
            "protocol" to protocol.wire,
            "elapsedMs" to elapsedMs,
            "success" to success,
            "message" to message,
            "messageCode" to messageCode,
            "messageArgs" to messageArgs,
            "attempts" to attempts,
            "successCount" to successCount,
            "elapsedSamplesMs" to elapsedSamplesMs,
        )
    }

    private const val TIMEOUT_MS = 5000
    private const val DEFAULT_PORT = 53
    private const val DEFAULT_DOT_PORT = 853

    fun probeAverage(spec: Spec, domain: String, attempts: Int): Sample {
        val safeAttempts = attempts.coerceAtLeast(1)
        val single = (1..safeAttempts).map { probeOnce(spec, domain) }
        val successful = single.filter { it.success }
        if (successful.isEmpty()) {
            val last = single.lastOrNull()
            return Sample(
                providerId = spec.id,
                providerName = spec.name,
                protocol = spec.protocol,
                elapsedMs = 0L,
                success = false,
                message = null,
                messageCode = last?.messageCode ?: "noResponse",
                messageArgs = last?.messageArgs ?: emptyMap(),
                attempts = safeAttempts,
                successCount = 0,
                elapsedSamplesMs = emptyList(),
            )
        }
        val samples = successful.map { it.elapsedMs }
        val stats = ProbeNative.latencyStats(samples.map { it.toDouble() })
        val failed = single.firstOrNull { !it.success }
        return Sample(
            providerId = spec.id,
            providerName = spec.name,
            protocol = spec.protocol,
            elapsedMs = stats.roundedAverageMs,
            success = true,
            message = null,
            messageCode = failed?.messageCode,
            messageArgs = failed?.messageArgs ?: emptyMap(),
            attempts = safeAttempts,
            successCount = successful.size,
            elapsedSamplesMs = samples,
        )
    }

    private fun probeOnce(spec: Spec, domain: String): Sample {
        val query = buildDnsQuery(domain, ipv4 = true)
        val started = System.currentTimeMillis()
        return try {
            val response = when (spec.protocol) {
                Protocol.DNS -> queryPlain(spec, query)
                Protocol.DOH -> queryDoh(spec, query)
                Protocol.DOT -> queryDot(spec, query)
            }
            finish(spec, started, isSuccess(response))
        } catch (e: Exception) {
            val (code, args) = failureOf(e)
            Sample(
                providerId = spec.id,
                providerName = spec.name,
                protocol = spec.protocol,
                elapsedMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
                success = false,
                message = null,
                messageCode = code,
                messageArgs = args,
                attempts = 1,
                successCount = 0,
                elapsedSamplesMs = emptyList(),
            )
        }
    }

    private fun finish(spec: Spec, started: Long, success: Boolean): Sample {
        val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
        return Sample(
            providerId = spec.id,
            providerName = spec.name,
            protocol = spec.protocol,
            elapsedMs = elapsed,
            success = success,
            message = null,
            messageCode = if (success) null else "invalidResponse",
            messageArgs = emptyMap(),
            attempts = 1,
            successCount = if (success) 1 else 0,
            elapsedSamplesMs = if (success) listOf(elapsed) else emptyList(),
        )
    }

    internal fun failureOf(error: Throwable): Pair<String, Map<String, Any?>> = when (error) {
        is java.net.SocketTimeoutException -> "timeout" to emptyMap()
        is java.net.UnknownHostException -> "resolveFailed" to emptyMap()
        is javax.net.ssl.SSLException -> "tlsFailed" to emptyMap()
        is java.io.IOException -> "ioFailed" to emptyMap()
        else -> {
            val httpCode = HTTP_CODE.matchEntire(error.message.orEmpty())
                ?.groupValues
                ?.get(1)
                ?.toIntOrNull()
            if (httpCode != null) "httpError" to mapOf("code" to httpCode)
            else "failed" to emptyMap()
        }
    }

    private fun queryPlain(spec: Spec, query: ByteArray): ByteArray {
        val port = if (spec.port > 0) spec.port else DEFAULT_PORT
        return sendDnsUdp(InetAddress.getByName(spec.host), port, query)
    }

    private fun queryDot(spec: Spec, query: ByteArray): ByteArray {
        val port = if (spec.port > 0) spec.port else DEFAULT_DOT_PORT
        val socket = SSLSocketFactory.getDefault().createSocket() as SSLSocket
        socket.use {
            it.soTimeout = TIMEOUT_MS
            it.connect(InetSocketAddress(spec.host, port), TIMEOUT_MS)
            it.startHandshake()
            val out = DataOutputStream(it.outputStream)
            out.writeShort(query.size)
            out.write(query)
            out.flush()
            val input = DataInputStream(it.inputStream)
            val length = input.readUnsignedShort()
            val response = ByteArray(length)
            input.readFully(response)
            return response
        }
    }

    private fun queryDoh(spec: Spec, query: ByteArray): ByteArray {
        val endpoint = ProbeNative.dohEndpoint(spec.url, spec.host)
        val connection = URL(endpoint).openConnection() as java.net.HttpURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", DNS_MEDIA_TYPE)
        connection.setRequestProperty("Accept", DNS_MEDIA_TYPE)
        connection.outputStream.use { it.write(query) }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun isSuccess(response: ByteArray): Boolean =
        ProbeNative.dnsResponseSucceeded(response)

    private const val DNS_MEDIA_TYPE = "application/dns-message"
    private val HTTP_CODE = Regex("HTTP (\\d{3})")
}
