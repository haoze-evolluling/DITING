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
        if (host.isEmpty()) return error("", "请输入要查询的域名")
        return if (viaTunnel) tunnelLookup(context, host, ipv4) else systemLookup(host, ipv4)
    }

    fun customServerLookup(domain: String, server: String, ipv4: Boolean): Map<String, Any?> {
        val host = NetHost.sanitize(domain)
        if (host.isEmpty()) return error("", "请输入要查询的域名")
        if (!isIpLiteral(server)) {
            return error(host, "自定义 DNS 服务器须为有效 IP 地址")
        }
        val probe = runCatching { DnsServerProbe.lookup(host, server, ipv4) }
            .getOrElse { failure ->
                return error(host, failure.message ?: "向 $server 查询失败")
            }
        if (probe.records.isEmpty()) {
            val type = if (ipv4) "A" else "AAAA"
            return error(host, "$server 未返回 $type 记录", probe.elapsedMs)
        }
        return result(
            host,
            "upstream",
            probe.records.map { mapOf("type" to it.type, "value" to it.value, "ttl" to it.ttl) },
            probe.elapsedMs,
            null,
        )
    }

    private fun isIpLiteral(value: String): Boolean = ProbeNative.isIpLiteral(value)

    private fun tunnelLookup(context: Context, host: String, ipv4: Boolean): Map<String, Any?> {
        // 引擎在 :dataplane 进程里，这里通过绑定查询转交；本方法运行在诊断线程上。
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
                outcome.errorOrNull() ?: "隧道未运行，无法经内核解析（可用系统解析）",
                elapsed,
            )

        val json = runCatching { JSONObject(raw) }.getOrNull()
            ?: return error(host, "隧道解析结果无效", elapsed)

        json.optString("error").takeIf { it.isNotEmpty() }?.let { message ->
            return error(host, translateEngineError(message), elapsed)
        }

        val source = json.optString("source")
        val answers = answersOf(json.optJSONArray("ips"), json.optJSONArray("ttls"), ipv4)
        val reason = json.optString("reason").takeIf { it.isNotEmpty() }

        return when (source) {
            "rewrite", "upstream", "blocked" -> result(host, source, answers, elapsed, null)
            else -> error(host, noDataMessage(reason), elapsed)
        }
    }

    private fun systemLookup(host: String, ipv4: Boolean): Map<String, Any?> {
        val startedAt = System.nanoTime()
        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull()
            ?: return error(
                host,
                "系统解析失败，请检查网络或域名",
                (System.nanoTime() - startedAt) / 1_000_000.0,
            )
        val elapsed = (System.nanoTime() - startedAt) / 1_000_000.0
        val answers = addresses.mapNotNull { address ->
            when {
                ipv4 && address is Inet4Address -> answer("A", address.hostAddress ?: "")
                !ipv4 && address is Inet6Address -> answer("AAAA", address.hostAddress ?: "")
                else -> null
            }
        }
        if (answers.isEmpty()) return error(host, "系统解析未返回对应记录", elapsed)
        return result(host, "upstream", answers, elapsed, null)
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

    private fun translateEngineError(raw: String): String = when (raw) {
        "tunnel resolver not active" -> "隧道解析器未就绪（DNS 尚未生效）"
        "empty domain" -> "请输入要查询的域名"
        else -> raw
    }

    private fun noDataMessage(reason: String?): String = when {
        reason == null -> "解析未返回地址记录"
        reason.contains("NXDOMAIN", ignoreCase = true) -> "域名不存在（NXDOMAIN）"
        reason.contains("SERVFAIL", ignoreCase = true) -> "上游解析失败（SERVFAIL）"
        reason == "no answer records" -> "解析未返回地址记录"
        else -> "解析无结果：$reason"
    }

    private fun result(
        domain: String,
        source: String,
        answers: List<Map<String, Any?>>,
        elapsedMs: Double,
        error: String?,
    ): Map<String, Any?> = mapOf(
        "domain" to domain,
        "source" to source,
        "answers" to answers,
        "elapsedMs" to elapsedMs,
        "error" to error,
    )

    private fun error(domain: String, message: String, elapsedMs: Double = 0.0) =
        result(domain, "error", emptyList(), elapsedMs, message)
}
