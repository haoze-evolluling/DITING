package com.haoze.diting.server

import org.junit.Assert.assertEquals
import org.junit.Test

class ServerPortsTest {
    @Test
    fun `root mode accepts privileged and custom ports`() {
        assertEquals(53, ServerPorts.normalize(53, preferRoot = true))
        assertEquals(5353, ServerPorts.normalize(5353, preferRoot = true))
    }

    @Test
    fun `non root mode keeps unprivileged ports and falls back for privileged ones`() {
        assertEquals(1053, ServerPorts.normalize(53, preferRoot = false))
        assertEquals(5353, ServerPorts.normalize(5353, preferRoot = false))
        assertEquals(1024, ServerPorts.normalize(1024, preferRoot = false))
    }

    @Test
    fun `invalid ports fall back to the mode default`() {
        assertEquals(53, ServerPorts.normalize(0, preferRoot = true))
        assertEquals(53, ServerPorts.normalize(70000, preferRoot = true))
        assertEquals(1053, ServerPorts.normalize(0, preferRoot = false))
        assertEquals(1053, ServerPorts.normalize(70000, preferRoot = false))
    }

    @Test
    fun `local listener avoids colliding with the lan port`() {
        assertEquals(1054, ServerPorts.localPortFor(1053))
        assertEquals(1054, ServerPorts.localPortFor(5353))
        assertEquals(1055, ServerPorts.localPortFor(1054))
    }

    @Test
    fun `engine listens on the configured port unless it is privileged`() {
        assertEquals(2053, ServerPorts.enginePortFor(2053))
        assertEquals(5353, ServerPorts.enginePortFor(5353))
        assertEquals(1024, ServerPorts.enginePortFor(1024))
        assertEquals(1053, ServerPorts.enginePortFor(53))
        assertEquals(1053, ServerPorts.enginePortFor(0))
    }
}
