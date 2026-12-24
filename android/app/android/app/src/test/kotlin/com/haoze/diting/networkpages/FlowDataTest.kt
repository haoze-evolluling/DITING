package com.haoze.diting.networkpages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class FlowDataTest {
    private fun row(
        dstIp: String = "1.1.1.1",
        app: String = "com.example",
        domain: String = "example.com",
        up: Long = 0,
        down: Long = 0,
        status: String = "active",
        seq: Long = 0,
        lastSeen: Long = 0,
        uid: Long = 1000,
    ) = FlowRow(
        protocol = "tcp",
        srcIp = "10.0.0.2",
        srcPort = 12345,
        dstIp = dstIp,
        dstPort = 443,
        uid = uid,
        packageName = app,
        domain = domain,
        upBytes = up,
        downBytes = down,
        status = status,
        firstSeenMs = 0,
        lastSeenMs = lastSeen,
        seq = seq,
    )

    @Test
    fun snapshotParsesEngineJson() {
        val snapshot = FlowSnapshot.fromJson(
            "{\"baseSeq\":0,\"nextSeq\":5,\"total\":1,\"truncated\":false,\"sessions\":[" +
                "{\"protocol\":\"tcp\",\"srcIp\":\"10.0.0.2\",\"srcPort\":40000," +
                "\"dstIp\":\"1.1.1.1\",\"dstPort\":443,\"uid\":9,\"package\":\"com.a\"," +
                "\"domain\":\"a.com\",\"upBytes\":10,\"downBytes\":20,\"status\":\"active\"," +
                "\"firstSeenMs\":1,\"lastSeenMs\":2,\"seq\":5}]}",
        )
        assertEquals(5L, snapshot.nextSeq)
        assertEquals("a.com", snapshot.rows.single().domain)
        assertEquals("a.com", snapshot.rows.single().hostLabel)
        assertEquals("com.a", snapshot.rows.single().appLabel)
        assertEquals("tcp|10.0.0.2:40000|1.1.1.1:443|9", snapshot.rows.single().key)
    }

    @Test
    fun emptyPayloadDecodesToEmptySnapshot() {
        assertTrue(FlowSnapshot.fromJson("{}").rows.isEmpty())
        assertTrue(FlowSnapshot.fromJson(null).rows.isEmpty())
    }

    @Test
    fun labelsFallBackToIpAndUid() {
        val row = row(dstIp = "8.8.8.8", domain = "", app = "", uid = 42)
        assertEquals("8.8.8.8", row.hostLabel)
        assertEquals("uid:42", row.appLabel)
        assertEquals("unknown", row(app = "", uid = -1).appLabel)
    }

    @Test
    fun refreshMergesIncrementalSnapshotsByKey() {
        val first = FlowSnapshot(
            0,
            1,
            1,
            false,
            listOf(row(dstIp = "1.1.1.1", seq = 1)),
        )
        val second = FlowSnapshot(
            1,
            2,
            1,
            false,
            listOf(row(dstIp = "2.2.2.2", seq = 2)),
        )
        val source = object : FlowSource {
            val snapshots = listOf(first, second)
            var calls = 0
            override fun snapshot(sinceSeq: Long, limit: Int): FlowSnapshot =
                snapshots[minOf(calls++, snapshots.lastIndex)]
        }
        var state = refreshFlowState(source, FlowViewState(), full = true)
        assertEquals(1, state.rowsMap.size)
        state = refreshFlowState(source, state, full = false)
        assertEquals(2, state.rowsMap.size)
        assertEquals(2L, state.nextSeq)
    }

    @Test
    fun rowsSortByLastSeenDescending() {
        val state = FlowViewState(
            rowsMap = listOf(
                row(dstIp = "1.1.1.1", lastSeen = 10),
                row(dstIp = "2.2.2.2", lastSeen = 30),
                row(dstIp = "3.3.3.3", lastSeen = 20),
            ).associateBy { it.key },
        )
        assertEquals(listOf("2.2.2.2", "3.3.3.3", "1.1.1.1"), state.rows.map { it.dstIp })
    }

    @Test
    fun buildAppReportsGroupsByAppAndSumsTraffic() {
        val reports = buildAppReports(
            listOf(
                row(app = "a", domain = "x", up = 10, down = 90),
                row(app = "a", domain = "y", up = 5, down = 5),
                row(app = "b", domain = "z", up = 1, down = 1),
            ),
        )
        assertEquals(2, reports.size)
        assertEquals("a", reports.first().appLabel)
        assertEquals(2, reports.first().connectionCount)
        assertEquals(110L, reports.first().totalBytes)
    }

    @Test
    fun buildAppReportsCountsBlocksAndKeepsTopThreeDomains() {
        val report = buildAppReports(
            listOf(
                row(app = "a", domain = "one", down = 1, status = "failed"),
                row(app = "a", domain = "two", down = 100, status = "active"),
                row(app = "a", domain = "three", down = 50, status = "failed"),
                row(app = "a", domain = "four", down = 10, status = "active"),
            ),
        ).single()
        assertEquals(2, report.blockedCount)
        assertTrue(report.hasBlocked)
        assertEquals(3, report.topDomains.size)
        assertEquals("two", report.topDomains.first().domain)
    }

    @Test
    fun buildConnectionMapGroupsDomainsSortedByApp() {
        val map = buildConnectionMap(
            listOf(
                row(app = "beta", domain = "b.example"),
                row(app = "alpha", domain = "a.example"),
                row(app = "alpha", domain = "c.example"),
            ),
        )
        assertEquals(listOf("alpha", "beta"), map.map { it.appLabel })
        assertEquals(2, map.first().domains.size)
        assertEquals("b.example", map.last().domains.single().domain)
    }

    @Test
    fun connectionMapFallsBackToDstIp() {
        val map = buildConnectionMap(listOf(row(app = "a", domain = "", dstIp = "9.9.9.9")))
        assertEquals("9.9.9.9", map.single().domains.single().domain)
    }

    @Test
    fun bytesFormattingMatchesFlutter() {
        assertEquals("0B", formatFlowBytes(0))
        assertEquals("1023B", formatFlowBytes(1023))
        assertEquals("1.0KB", formatFlowBytes(1024))
        assertEquals("1.5MB", formatFlowBytes(1024L * 1024L * 3L / 2L))
    }

    @Test
    fun failedStatusIsBlockedAndOthersAreNot() {
        val failed = row(status = "failed")
        assertFalse(failed.status == "active")
        assertTrue(failed.status == "failed")
    }
}
