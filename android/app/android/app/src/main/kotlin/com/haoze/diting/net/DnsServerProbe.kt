package com.haoze.diting.net

import java.net.InetAddress

internal object DnsServerProbe {

    data class Record(val type: String, val value: String, val ttl: Long)

    fun lookup(domain: String, server: String, ipv4: Boolean): Result {
        val port = 53
        val address = InetAddress.getByName(server)
        val query = buildDnsQuery(domain, ipv4)
        val startedAt = System.nanoTime()
        val response = sendDnsUdp(address, port, query)
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000.0

        val reply = ProbeNative.parseDnsServerReply(response, ipv4)
        val records = when (reply) {
            is ProbeDnsReply.Ok -> reply.answers.map {
                Record(if (it.ipv4) "A" else "AAAA", it.value, it.ttl)
            }
            ProbeDnsReply.Invalid -> throw ProbeError("invalidResponse")
            ProbeDnsReply.Truncated -> throw ProbeError("truncatedResponse")
            is ProbeDnsReply.Rcode -> throw rcodeError(reply.code)
            ProbeDnsReply.Incomplete -> throw ProbeError(
                "serverQueryFailed",
                mapOf("server" to server),
            )
        }

        return Result(records = records, elapsedMs = elapsedMs, server = server)
    }

    data class Result(
        val records: List<Record>,
        val elapsedMs: Double,
        val server: String,
    )

    private fun rcodeError(rcode: Int): ProbeError = when (rcode) {
        1 -> ProbeError("rcodeFormerr")
        2 -> ProbeError("rcodeServfail")
        3 -> ProbeError("rcodeNxdomain")
        4 -> ProbeError("rcodeNotimp")
        5 -> ProbeError("rcodeRefused")
        else -> ProbeError("rcodeOther", mapOf("code" to rcode))
    }
}
