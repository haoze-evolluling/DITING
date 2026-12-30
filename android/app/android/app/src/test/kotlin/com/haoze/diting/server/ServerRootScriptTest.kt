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
            publicPort = 53,
            localPort = 1054,
            appUid = 10123,
            vpnUid = -1,
            localTakeover = true,
            blockDot = true,
            stateFile = stateFile,
        )

        assertTrue(script.contains("PREROUTING"))
        assertTrue(script.contains("PUBLIC_PORT=53"))
        assertTrue(script.contains("--dport \"\$PUBLIC_PORT\" -j REDIRECT --to-ports \"\$PORT\""))
        assertTrue(script.contains("LOCAL_PORT=1054"))
        assertTrue(script.contains("--to-ports \"\$PORT\""))
        assertTrue(script.contains("-p udp --dport 53 -j REDIRECT --to-ports \"\$LOCAL_PORT\""))
        assertTrue(script.contains("-p tcp --dport 53 -j REDIRECT --to-ports \"\$LOCAL_PORT\""))
        assertTrue(script.contains("--uid-owner \"\$APP_UID\""))
        assertTrue(script.contains("--dport 853 -j REJECT"))
        assertTrue(script.contains("settings put global private_dns_mode off"))
        assertTrue(script.contains(stateFile))
        assertTrue(script.contains("trap cleanup EXIT INT TERM HUP"))
        assertTrue(script.contains("IPV6_NAT=0"))
        assertTrue(script.contains("IPV6_NAT=1"))
        assertTrue(script.contains("echo \"READY \$LOCAL \$IPV6_NAT\""))
    }

    @Test
    fun `custom public port redirects to the internal port`() {
        val script = ServerRootScript.build(
            port = 1053,
            publicPort = 5353,
            localPort = 1054,
            appUid = 10123,
            vpnUid = -1,
            localTakeover = false,
            blockDot = true,
            stateFile = stateFile,
        )

        assertTrue(script.contains("PORT=1053"))
        assertTrue(script.contains("PUBLIC_PORT=5353"))
        assertTrue(script.contains("--dport \"\$PUBLIC_PORT\" -j REDIRECT --to-ports \"\$PORT\""))
        assertTrue(script.contains("if [ \"\$PUBLIC_PORT\" != \"\$PORT\" ]; then"))
        assertTrue(script.contains("LOCAL=0"))
        assertFalse(script.contains("LOCAL=1"))
    }

    @Test
    fun `lan-only script keeps local takeover disabled`() {
        val script = ServerRootScript.build(
            port = 1053,
            publicPort = 53,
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
        assertTrue(script.contains("if [ \"\$LOCAL\" = \"1\" ]; then"))
    }

    @Test
    fun `dot blocking can be disabled`() {
        val script = ServerRootScript.build(
            port = 1053,
            publicPort = 53,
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
            publicPort = 53,
            localPort = 1054,
            appUid = 10123,
            vpnUid = 10342,
            localTakeover = true,
            blockDot = true,
            stateFile = stateFile,
        )

        assertTrue(script.contains("VPN_UID=10342"))
        assertTrue(script.contains("--uid-owner \"\$VPN_UID\" -j RETURN"))
        assertTrue(
            script.indexOf("--uid-owner \"\$VPN_UID\" -j RETURN") <
                script.indexOf("-p udp --dport 53 -j REDIRECT"),
        )
    }

    @Test
    fun `missing vpn app keeps the exemption rule disabled`() {
        val script = ServerRootScript.build(
            port = 1053,
            publicPort = 53,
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
