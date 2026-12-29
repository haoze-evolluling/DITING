package com.haoze.diting.net

import java.net.Inet6Address
import java.net.InetAddress

internal object TraceProbe {

    const val DEFAULT_MAX_HOPS = 30
    private const val MIN_HOPS = 1
    private const val MAX_HOPS = 30
    private const val PROBE_TIMEOUT_SECONDS = 2

    fun trace(target: String, maxHops: Int): Map<String, Any?> {
        val host = NetHost.sanitize(target)
        if (host.isEmpty()) return failed("", "emptyTarget")
        val limit = maxHops.coerceIn(MIN_HOPS, MAX_HOPS)

        val address = runCatching { InetAddress.getByName(host) }.getOrNull()
            ?: return failed(host, "resolveFailed")
        val resolved = address.hostAddress
        val hops = mutableListOf<Map<String, Any?>>()

        for (ttl in 1..limit) {
            val probe = execProbe(address, ttl)
                ?: return result(host, resolved, hops, false, "pingUnavailable")

            when (val step = ProbeNative.traceHop(resolved ?: "", probe.text)) {
                ProbeHop.Unsupported -> return result(
                    host,
                    resolved,
                    hops,
                    false,
                    "ttlUnsupported",
                )
                is ProbeHop.Reached -> {
                    hops.add(
                        hop(
                            index = ttl,
                            address = step.address,
                            elapsedMs = step.elapsedMs,
                            reachedTarget = true,
                        ),
                    )
                    return result(
                        host,
                        resolved,
                        hops,
                        true,
                        "reached",
                        mapOf("hops" to hops.size),
                    )
                }
                is ProbeHop.Answered -> {
                    hops.add(
                        hop(
                            index = ttl,
                            address = step.address,
                            elapsedMs = probe.firstResponseMs,
                            reachedTarget = false,
                        ),
                    )
                    if (step.unreachable) {
                        return result(
                            host,
                            resolved,
                            hops,
                            false,
                            "unreachableAtHop",
                            mapOf("hop" to ttl),
                        )
                    }
                }
                ProbeHop.NetUnreachable -> {
                    return result(host, resolved, hops, false, "networkUnreachable")
                }
                ProbeHop.NoMatch -> hops.add(hop(ttl, null, null, false))
            }
        }
        return result(
            host,
            resolved,
            hops,
            false,
            "maxHopsExceeded",
            mapOf("limit" to limit),
        )
    }

    private class ProbeOutput(val text: String, val firstResponseMs: Double?)

    private fun execProbe(address: InetAddress, ttl: Int): ProbeOutput? {
        val host = address.hostAddress ?: return null
        val candidates = if (address is Inet6Address) {
            listOf(
                listOf("ping6", "-c", "1", "-W", "$PROBE_TIMEOUT_SECONDS", "-t", "$ttl", host),
                listOf("ping", "-6", "-c", "1", "-W", "$PROBE_TIMEOUT_SECONDS", "-t", "$ttl", host),
            )
        } else {
            listOf(
                listOf("ping", "-c", "1", "-W", "$PROBE_TIMEOUT_SECONDS", "-t", "$ttl", host),
            )
        }
        return candidates.firstNotNullOfOrNull(::streamingProbe)
    }

    private fun streamingProbe(command: List<String>): ProbeOutput? {
        val process = try {
            ProcessBuilder(command).redirectErrorStream(true).start()
        } catch (_: Exception) {
            return null
        }
        val text = StringBuilder()
        val startNs = System.nanoTime()
        var responseNs: Long? = null
        try {
            process.inputStream.bufferedReader().use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (responseNs == null && ProbeNative.isResponseLine(line)) {
                        responseNs = System.nanoTime()
                    }
                    synchronized(text) { text.appendLine(line) }
                }
            }
            ProcessSupport.waitOrKill(process, SELF_CAP_MS)
        } catch (_: Exception) {
        } finally {
            runCatching { process.destroy() }
        }
        return ProbeOutput(
            text = synchronized(text) { text.toString() },
            firstResponseMs = responseNs?.let { (it - startNs) / 1_000_000.0 },
        )
    }

    private fun hop(
        index: Int,
        address: String?,
        elapsedMs: Double?,
        reachedTarget: Boolean,
    ): Map<String, Any?> = mapOf(
        "hop" to index,
        "address" to address,
        "elapsedMs" to elapsedMs,
        "reachedTarget" to reachedTarget,
    )

    private fun failed(target: String, code: String): Map<String, Any?> =
        result(target, null, emptyList(), false, code)

    private fun result(
        target: String,
        resolved: String?,
        hops: List<Map<String, Any?>>,
        success: Boolean,
        messageCode: String,
        messageArgs: Map<String, Any?> = emptyMap(),
    ): Map<String, Any?> = mapOf(
        "target" to target,
        "resolvedAddress" to resolved,
        "hops" to hops,
        "success" to success,
        "message" to null,
        "messageCode" to messageCode,
        "messageArgs" to messageArgs,
        "cancelled" to false,
    )

    private const val SELF_CAP_MS = (PROBE_TIMEOUT_SECONDS + 3) * 1000L
}
