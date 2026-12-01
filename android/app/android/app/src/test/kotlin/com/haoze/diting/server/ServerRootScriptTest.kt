package com.haoze.diting.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerRootScriptTest {
    private val stateFile = "/data/user/0/com.haoze.diting/files/server_private_dns.state"

    @Test
    fun `local takeover installs redirect, dot block and private dns handling`() {
        val script = ServerRootScript.build(
            port = 1053,
            localPort = 1054,
            appUid = 10123,
            vpnUid = -1,
            localTakeover = true,
            blockDot = true,
            stateFile = stateFile,
        )

        assertTrue(script.contains("PREROUTING"))
        assertTrue(script.contains("--dport 53 -j REDIRECT --to-ports"))
        assertTrue(script.contains("LOCAL_PORT=1054"))
        // 局域网入站走 0.0.0.0 监听端口；本机 OUTPUT 必须指向仅回环端口，
        // 否则应答源地址不是 127.0.0.1，conntrack 无法还原给客户端。
        assertTrue(script.contains("--to-ports \"\$PORT\""))
        assertTrue(script.contains("-p udp --dport 53 -j REDIRECT --to-ports \"\$LOCAL_PORT\""))
        assertTrue(script.contains("-p tcp --dport 53 -j REDIRECT --to-ports \"\$LOCAL_PORT\""))
        assertTrue(script.contains("--uid-owner \"\$APP_UID\""))
        assertTrue(script.contains("--dport 853 -j REJECT"))
        assertTrue(script.contains("settings put global private_dns_mode off"))
        assertTrue(script.contains(stateFile))
        assertTrue(script.contains("trap cleanup EXIT INT TERM HUP"))
        // 第三列回报内核是否真的装上了 IPv6 NAT 重定向，供界面判断
        // “本机 IPv6 DNS 未被接管”。
        assertTrue(script.contains("IPV6_NAT=0"))
        assertTrue(script.contains("IPV6_NAT=1"))
        assertTrue(script.contains("echo \"READY \$LOCAL \$IPV6_NAT\""))
    }

    @Test
    fun `lan-only script keeps local takeover disabled`() {
        val script = ServerRootScript.build(
            port = 1053,
            localPort = 1054,
            appUid = 10123,
            vpnUid = -1,
            localTakeover = false,
            blockDot = true,
            stateFile = stateFile,
        )

        assertTrue(script.contains("PREROUTING"))
        assertTrue(script.contains("LOCAL=0"))
        assertFalse(script.contains("LOCAL=1"))
        // 清理函数始终存在，本机接管只由 LOCAL 开关触发。
        assertTrue(script.contains("if [ \"\$LOCAL\" = \"1\" ]; then"))
    }

    @Test
    fun `dot blocking can be disabled`() {
        val script = ServerRootScript.build(
            port = 1053,
            localPort = 1054,
            appUid = 10123,
            vpnUid = -1,
            localTakeover = true,
            blockDot = false,
            stateFile = stateFile,
        )

        assertTrue(script.contains("BLOCK_DOT=0"))
        assertFalse(script.contains("BLOCK_DOT=1"))
        assertTrue(script.contains("if [ \"\$BLOCK_DOT\" = \"1\" ]; then"))
    }

    @Test
    fun `local takeover exempts a running vpn app from the redirect`() {
        val script = ServerRootScript.build(
            port = 1053,
            localPort = 1054,
            appUid = 10123,
            vpnUid = 10342,
            localTakeover = true,
            blockDot = true,
            stateFile = stateFile,
        )

        assertTrue(script.contains("VPN_UID=10342"))
        assertTrue(script.contains("--uid-owner \"\$VPN_UID\" -j RETURN"))
        // 放行必须在 REDIRECT 之前追加，才能让 VPN 的上游查询直接出网。
        assertTrue(
            script.indexOf("--uid-owner \"\$VPN_UID\" -j RETURN") <
                script.indexOf("-p udp --dport 53 -j REDIRECT"),
        )
    }

    @Test
    fun `missing vpn app keeps the exemption rule disabled`() {
        val script = ServerRootScript.build(
            port = 1053,
            localPort = 1054,
            appUid = 10123,
            vpnUid = -1,
            localTakeover = true,
            blockDot = true,
            stateFile = stateFile,
        )

        assertTrue(script.contains("VPN_UID=-1"))
        assertTrue(script.contains("if [ \"\$VPN_UID\" -ge 0 ]; then"))
    }

    @Test
    fun `recover restores a known private dns value and ignores unknown input`() {
        val command = ServerRootScript.recover("hostname", stateFile)
        assertTrue(command.contains("settings put global private_dns_mode 'hostname'"))
        assertTrue(command.contains("rm -f '$stateFile'"))

        assertEquals("", ServerRootScript.recover("broken", stateFile))
    }
}
