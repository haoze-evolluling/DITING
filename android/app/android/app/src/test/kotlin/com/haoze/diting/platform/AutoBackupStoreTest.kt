package com.haoze.diting.platform

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class AutoBackupStoreTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val directory get() = File(context.filesDir, "auto-backups")

    private fun begin(store: AutoBackupStore): Int =
        requireNotNull(store.begin("backup.json")["handle"] as Int?)

    @Test fun completeBackupIsPublishedAndRepeatedNamePreservesEarlierContent() {
        val store = AutoBackupStore(context)
        val first = begin(store)
        assertTrue(store.append(first, "{\"version\":1}"))
        val firstResult = store.end(first)
        val second = begin(store)
        assertTrue(store.append(second, "{\"version\":2}"))
        val secondResult = store.end(second)
        assertEquals(true, firstResult["saved"])
        assertEquals(true, secondResult["saved"])
        assertNotEquals(firstResult["path"], secondResult["path"])
        assertEquals("{\"version\":1}", File(firstResult["path"] as String).readText())
        assertEquals("{\"version\":2}", File(secondResult["path"] as String).readText())
        assertEquals(2, store.backupFiles().size)
        assertTrue(directory.listFiles()!!.none { it.name.endsWith(".part") })
    }

    @Test fun secondBeginDoesNotDiscardActiveBackup() {
        val store = AutoBackupStore(context)
        val handle = begin(store)
        assertTrue(store.append(handle, "first"))
        assertNull(store.begin("second.json")["handle"])
        assertTrue(store.append(handle, "second"))
        val saved = store.end(handle)
        assertEquals(true, saved["saved"])
        assertEquals("firstsecond", File(saved["path"] as String).readText())
    }

    @Test fun failedFlushAtEndClosesStreamAndDoesNotPublishPartialJson() {
        var closed = false
        val store = AutoBackupStore(context) { file ->
            object : FilterOutputStream(file.outputStream()) {
                override fun flush() { throw IOException("Storage full") }
                override fun close() {
                    closed = true
                    out.close()
                }
            }
        }
        val handle = begin(store)
        val result = store.end(handle)
        assertEquals(false, result["saved"])
        assertTrue(closed)
        assertTrue(store.backupFiles().isEmpty())
        assertTrue(directory.listFiles()!!.isEmpty())
    }

    @Test fun failedStreamOpenRemovesTempAndAllowsRetry() {
        var refuse = true
        val store = AutoBackupStore(context) { file ->
            if (refuse) throw IOException("Storage unavailable")
            file.outputStream()
        }
        assertNull(store.begin("backup.json")["handle"])
        assertTrue(directory.listFiles()!!.isEmpty())
        refuse = false
        val handle = begin(store)
        assertTrue(store.append(handle, "{}"))
        assertEquals(true, store.end(handle)["saved"])
    }

    @Test fun purgeSkipsActiveTempButDeletesAbandonedTemp() {
        val store = AutoBackupStore(context)
        val handle = begin(store)
        val active = directory.listFiles()!!.single()
        val staleTime = System.currentTimeMillis() - 2L * 60 * 60 * 1000
        assertTrue(active.setLastModified(staleTime))
        val abandoned = File(directory, "abandoned.part").apply {
            writeText("partial")
            setLastModified(staleTime)
        }
        assertEquals(1, AutoBackupStore(context).purge())
        assertFalse(abandoned.exists())
        assertTrue(active.exists())
        assertTrue(store.append(handle, "{}"))
        assertEquals(true, store.end(handle)["saved"])
    }

    @Test fun abortRemovesOnlyItsOwnTempFile() {
        val first = AutoBackupStore(context)
        val second = AutoBackupStore(context)
        val firstHandle = begin(first)
        val secondHandle = begin(second)
        assertNotEquals(firstHandle, secondHandle)
        assertFalse(second.append(firstHandle, "wrong session"))
        assertEquals(2, directory.listFiles()!!.size)
        first.abort()
        assertEquals(1, directory.listFiles()!!.size)
        assertTrue(second.append(secondHandle, "{}"))
        assertEquals(true, second.end(secondHandle)["saved"])
    }
}
