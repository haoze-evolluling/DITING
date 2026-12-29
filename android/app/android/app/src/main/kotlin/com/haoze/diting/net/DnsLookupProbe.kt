package com.haoze.diting.net

import android.content.Context
import com.haoze.diting.dataplane.DataPlaneClient
import com.haoze.diting.dataplane.DataPlaneQueryService
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

internal object DnsLookupProbe {

    fun lookup(
        context: Context,
        domain: String,
        viaTunnel: Boolean,
        ipv4: Boolean,
    ): Map<String, Any?> {
        val host = NetHost.sanitize(domain)
        if (host.isEmpty()) return error("", "emptyDomain")
        return if (viaTunnel) tunnelLookup(context, host, ipv4) else systemLookup(host, ipv4)
    }

    fun customServerLookup(domain: String, server: String, ipv4: Boolean): Map<String, Any?> {
        val host = NetHost.sanitize(domain)
        if (host.isEmpty()) return error("", "emptyDomain")
        if (!isIpLiteral(server)) return error(host, "invalidServer")
        val probe = runCatching { DnsServerProbe.lookup(host, server, ipv4) }
            .getOrElse { failure ->
                val probeError = failure as? ProbeError
                return if (probeError != null) {
                    error(host, probeError.code, probeError.args)
                } else {
                    error(host, "serverQueryFailed", mapOf("server" to server))
                }
            }
        if (probe.records.isEmpty()) {
            val type = if (ipv4) "A" else "AAAA"
            return error(
                host,
                "noRecords",
                mapOf("server" to server, "type" to type),
                probe.elapsedMs,
            )
        }
        return result(
            host,
            "upstream",
            probe.records.map { mapOf("type" to it.type, "value" to it.value, "ttl" to it.ttl) },
            probe.elapsedMs,
        )
    }

    private fun isIpLiteral(value: String): Boolean = ProbeNative.isIpLiteral(value)

    private fun tunnelLookup(context: Context, host: String, ipv4: Boolean): Map<String, Any?> {
        val startedAt = System.nanoTime()
        val outcome = DataPlaneClient.call(
            context,
            DataPlaneClient.activeMode(context),
            DataPlaneQueryService.OP_DNS_LOOKUP,
            JSONObject().put("domain", host).put("ipv4", ipv4),
        )
        val elapsed = (System.nanoTime() - startedAt) / 1_000_000.0
        val raw = outcome.textOrNull()
            ?: return error(
                host,
                if (outcome.inactive) "tunnelInactive" else outcome.errorCodeOrNull() ?: "dataPlaneUnavailable",
                elapsedMs = elapsed,
            )

        val json = runCatching { JSONObject(raw) }.getOrNull()
            ?: return error(host, "invalidTunnelResult", elapsedMs = elapsed)

        json.optString("errorCode").takeIf { it.isNotEmpty() }?.let { code ->
            return error(host, code, elapsedMs = elapsed)
        }
        json.optString("error").takeIf { it.isNotEmpty() }?.let { message ->
            val (code, args) = translateEngineError(message)
            return error(host, code, args, elapsed)
        }

        val source = json.optString("source")
        val answers = answersOf(json.optJSONArray("ips"), json.optJSONArray("ttls"), ipv4)
        val reason = json.optString("reason").takeIf { it.isNotEmpty() }

        return when (source) {
            "rewrite", "upstream", "blocked" -> result(host, source, answers, elapsed)
            else -> {
                val (code, args) = noDataError(reason)
                error(host, code, args, elapsed)
            }
        }
    }

    private fun systemLookup(host: String, ipv4: Boolean): Map<String, Any?> {
        val startedAt = System.nanoTime()
        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull()
            ?: return error(
                host,
                "systemResolveFailed",
                elapsedMs = (System.nanoTime() - startedAt) / 1_000_000.0,
            )
        val elapsed = (System.nanoTime() - startedAt) / 1_000_000.0
        val answers = addresses.mapNotNull { address ->
            when {
                ipv4 && address is Inet4Address -> answer("A", address.hostAddress ?: "")
                !ipv4 && address is Inet6Address -> answer("AAAA", address.hostAddress ?: "")
                else -> null
            }
        }
        if (answers.isEmpty()) return error(host, "systemNoRecords", elapsedMs = elapsed)
        return result(host, "upstream", answers, elapsed)
    }

    private fun answersOf(ips: JSONArray?, ttls: JSONArray?, ipv4: Boolean): List<Map<String, Any?>> {
        if (ips == null) return emptyList()
        val type = if (ipv4) "A" else "AAAA"
        val answers = mutableListOf<Map<String, Any?>>()
        for (index in 0 until ips.length()) {
            val value = ips.optString(index).takeIf { it.isNotEmpty() } ?: continue
            answers.add(
                mapOf(
                    "type" to type,
                    "value" to value,
                    "ttl" to (ttls?.optInt(index, 0) ?: 0),
                ),
            )
        }
        return answers
    }

    private fun answer(type: String, value: String): Map<String, Any?> =
        mapOf("type" to type, "value" to value, "ttl" to 0)

    private fun translateEngineError(raw: String): Pair<String, Map<String, Any?>> = when (raw) {
        "tunnel resolver not active" -> "resolverNotReady" to emptyMap()
        "empty domain" -> "emptyDomain" to emptyMap()
        else -> "engineError" to mapOf("reason" to raw)
    }

    private fun noDataError(reason: String?): Pair<String, Map<String, Any?>> = when {
        reason == null -> "noAddressRecords" to emptyMap()
        reason.contains("NXDOMAIN", ignoreCase = true) -> "nxdomain" to emptyMap()
        reason.contains("SERVFAIL", ignoreCase = true) -> "servfail" to emptyMap()
        reason == "no answer records" -> "noAddressRecords" to emptyMap()
        else -> "noResultWithReason" to mapOf("reason" to reason)
    }

    private fun result(
        domain: String,
        source: String,
        answers: List<Map<String, Any?>>,
        elapsedMs: Double,
        errorCode: String? = null,
        errorArgs: Map<String, Any?> = emptyMap(),
    ): Map<String, Any?> = mapOf(
        "domain" to domain,
        "source" to source,
        "answers" to answers,
        "elapsedMs" to elapsedMs,
        "error" to null,
        "errorCode" to errorCode,
        "errorArgs" to errorArgs,
    )

    private fun error(
        domain: String,
        code: String,
        args: Map<String, Any?> = emptyMap(),
        elapsedMs: Double = 0.0,
    ) = result(domain, "error", emptyList(), elapsedMs, code, args)
}
