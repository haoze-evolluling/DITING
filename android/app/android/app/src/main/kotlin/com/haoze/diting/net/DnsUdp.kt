package com.haoze.diting.net

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

private const val DNS_UDP_TIMEOUT_MS = 5000

internal fun buildDnsQuery(domain: String, ipv4: Boolean): ByteArray {
    val id = (System.nanoTime() and 0xFFFF).toInt()
    return ProbeNative.buildDnsQueryOrNull(id, ipv4, domain)
        ?: throw IllegalArgumentException("域名标签非法: $domain")
}

internal fun sendDnsUdp(address: InetAddress, port: Int, query: ByteArray): ByteArray {
    DatagramSocket().use { socket ->
        socket.soTimeout = DNS_UDP_TIMEOUT_MS
        socket.send(DatagramPacket(query, query.size, address, port))
        val buffer = ByteArray(4096)
        val packet = DatagramPacket(buffer, buffer.size)
        socket.receive(packet)
        return packet.data.copyOf(packet.length)
    }
}
