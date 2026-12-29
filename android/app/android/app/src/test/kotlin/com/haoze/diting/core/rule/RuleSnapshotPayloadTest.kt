package com.haoze.diting.core.rule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class RuleSnapshotPayloadTest {
    @Test fun jsonEscapesQuotesBackslashesAndControlCharacters() {
        val out = StringBuilder()
        RuleSnapshotJson.appendString(out, "a\"b\\c\n\t\r\u0001/")
        assertEquals("\"a\\\"b\\\\c\\n\\t\\r\\u0001/\"", out.toString())

        val array = StringBuilder()
        RuleSnapshotJson.appendStringArray(array, listOf("x", "y"))
        assertEquals("[\"x\",\"y\"]", array.toString())

        val flag = StringBuilder()
        RuleSnapshotJson.appendBoolean(flag, true)
        RuleSnapshotJson.appendBoolean(flag, false)
        assertEquals("truefalse", flag.toString())
    }

    @Test fun writerPatchesRowCountsAndRoundTripsFields() {
        val payloadFile = File.createTempFile("rule-snapshot-payload-test-", ".bin")
        try {
            val writer = RuleSnapshotPayloadWriter(
                BufferedOutputStream(payloadFile.outputStream()),
            )
            writer.writeStart(
                filterEnabled = true,
                blockIndexUsable = true,
                importantBlockUsable = false,
                allowIndexUsable = false,
                importantAllowUsable = true,
                triePaths = listOf("block.trie", null, "allow.trie", null),
                appAllowlist = linkedMapOf("com.a" to linkedSetOf("x.test", "y.test")),
            )
            writer.beginRows()
            writer.writeRow(
                EnabledRule(
                    pattern = "p1",
                    source = "src",
                    important = true,
                    appScope = "com.a",
                    appInverted = true,
                    isWildcard = false,
                    denyallow = "d.test",
                    isRegex = false,
                    dnsType = "A",
                ),
            )
            writer.writeRow(
                EnabledRule(
                    pattern = "p2",
                    source = "src",
                    isWildcard = true,
                    isRegex = true,
                ),
            )
            writer.endRows()
            writer.beginRows()
            writer.endRows()
            writer.beginRows()
            writer.writeRow(EnabledRule(pattern = "p3", source = "sub"))
            writer.endRows()
            writer.beginRows()
            writer.endRows()
            writer.close()
            writer.patchCounts(payloadFile)

            val buffer = ByteBuffer.wrap(payloadFile.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(1, buffer.get().toInt())
            assertEquals(1 or 8 or 16, buffer.get().toInt())
            assertEquals("block.trie", readText(buffer))
            assertNull(readOptionalText(buffer))
            assertEquals("allow.trie", readText(buffer))
            assertNull(readOptionalText(buffer))
            assertEquals(1, buffer.getInt())
            assertEquals("com.a", readText(buffer))
            assertEquals(2, buffer.getInt())
            assertEquals("x.test", readText(buffer))
            assertEquals("y.test", readText(buffer))

            assertEquals(2, buffer.getInt())
            assertEquals("p1", readText(buffer))
            assertEquals("src", readText(buffer))
            assertEquals(1 or 2, buffer.get().toInt())
            assertEquals("com.a", readOptionalText(buffer))
            assertEquals("d.test", readOptionalText(buffer))
            assertEquals("A", readOptionalText(buffer))
            assertEquals("p2", readText(buffer))
            assertEquals("src", readText(buffer))
            assertEquals(4 or 8, buffer.get().toInt())
            assertNull(readOptionalText(buffer))
            assertNull(readOptionalText(buffer))
            assertNull(readOptionalText(buffer))

            assertEquals(0, buffer.getInt())
            assertEquals(1, buffer.getInt())
            assertEquals("p3", readText(buffer))
            assertEquals("sub", readText(buffer))
            assertEquals(0, buffer.get().toInt())
            assertNull(readOptionalText(buffer))
            assertNull(readOptionalText(buffer))
            assertNull(readOptionalText(buffer))
            assertEquals(0, buffer.getInt())
            assertFalse(buffer.hasRemaining())
        } finally {
            assertTrue(payloadFile.delete())
        }
    }

    private fun readText(buffer: ByteBuffer): String {
        val bytes = ByteArray(buffer.getInt())
        buffer.get(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    private fun readOptionalText(buffer: ByteBuffer): String? {
        val length = buffer.getInt()
        if (length == -1) return null
        val bytes = ByteArray(length)
        buffer.get(bytes)
        return String(bytes, Charsets.UTF_8)
    }
}
