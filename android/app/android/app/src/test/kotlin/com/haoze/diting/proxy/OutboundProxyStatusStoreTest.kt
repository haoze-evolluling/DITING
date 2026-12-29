package com.haoze.diting.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class OutboundProxyStatusStoreTest {
    @Test
    fun `write and read round trip in the dataplane directory`() {
        val context = RuntimeEnvironment.getApplication()
        OutboundProxyStatusStore.clear(context)

        OutboundProxyStatusStore.write(context, "connecting", "")
        assertEquals(
            OutboundProxyStatusStore.Status("connecting", ""),
            OutboundProxyStatusStore.read(context),
        )

        OutboundProxyStatusStore.write(context, "error", "connect outbound proxy: refused")
        assertEquals(
            OutboundProxyStatusStore.Status("error", "connect outbound proxy: refused"),
            OutboundProxyStatusStore.read(context),
        )
        assertTrue(
            File(context.filesDir, "dataplane/outbound-proxy-status.json").isFile,
        )
    }

    @Test
    fun `blank state falls back to disabled and clear removes the file`() {
        val context = RuntimeEnvironment.getApplication()
        OutboundProxyStatusStore.write(context, "", "")
        assertEquals(
            OutboundProxyStatusStore.Status("disabled", ""),
            OutboundProxyStatusStore.read(context),
        )

        OutboundProxyStatusStore.clear(context)
        assertNull(OutboundProxyStatusStore.read(context))
    }

    @Test
    fun `resolve hides stale status while the tunnel is stopped`() {
        val ready = OutboundProxyStatusStore.Status("ready", "")
        val error = OutboundProxyStatusStore.Status("error", "denied")
        val connecting = OutboundProxyStatusStore.Status("connecting", "")

        assertEquals(
            OutboundProxyStatusStore.Status("disabled", ""),
            OutboundProxyStatusStore.resolve(false, ready, true),
        )
        assertEquals(
            OutboundProxyStatusStore.Status("disabled", ""),
            OutboundProxyStatusStore.resolve(true, ready, false),
        )
        assertEquals(
            OutboundProxyStatusStore.Status("disabled", ""),
            OutboundProxyStatusStore.resolve(true, null, false),
        )
        assertEquals(
            error,
            OutboundProxyStatusStore.resolve(true, error, false),
        )
        assertEquals(
            connecting,
            OutboundProxyStatusStore.resolve(true, null, true),
        )
        assertEquals(
            ready,
            OutboundProxyStatusStore.resolve(true, ready, true),
        )
    }
}
