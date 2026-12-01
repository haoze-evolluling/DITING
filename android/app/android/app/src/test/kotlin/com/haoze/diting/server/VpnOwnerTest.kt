package com.haoze.diting.server

import org.junit.Assert.assertEquals
import org.junit.Test

class VpnOwnerTest {
    @Test
    fun `owner uid is read from the vpn network agent line`() {
        val line = "  NetworkAgentInfo{network{117} ni{VPN CONNECTED extra: VPN:com.follow.clash} " +
            "nc{[ Transports: VPN TransportInfo: <VpnTransportInfo{type=1, sessionId=FlClash}> " +
            "Uids: <{0-99999}> OwnerUid: 10342 AdminUids: [10342] ]}"

        assertEquals(10342, VpnOwner.parseOwnerUid(line))
    }

    @Test
    fun `a dump without a vpn network has no owner`() {
        assertEquals(-1, VpnOwner.parseOwnerUid("ni{WIFI CONNECTED} OwnerUid: 1000"))
        assertEquals(-1, VpnOwner.parseOwnerUid(""))
    }
}
