package com.haoze.diting.platform

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class DownloadFolderWriterTest {
    class DownloadsProvider : ContentProvider() {
        var refuseInsert = false
        var refuseOpen = false
        var refusePublish = false
        var deleted = 0
        lateinit var output: File

        override fun onCreate(): Boolean {
            output = File(requireNotNull(context).cacheDir, "shared-export.json")
            return true
        }

        override fun insert(uri: Uri, values: ContentValues?): Uri? =
            if (refuseInsert) null else Uri.withAppendedPath(uri, "1")

        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int =
            if (refusePublish) 0 else 1

        override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int {
            deleted++
            output.delete()
            return 1
        }

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor =
            MatrixCursor(arrayOf(MediaStore.MediaColumns.DISPLAY_NAME)).apply {
                addRow(arrayOf("export.json"))
            }

        override fun getType(uri: Uri): String = "application/json"
    }

    private fun provider(): DownloadsProvider =
        Robolectric.buildContentProvider(DownloadsProvider::class.java).create().get().also {
            ShadowContentResolver.registerProviderInternal(MediaStore.AUTHORITY, it)
            val provider = it
            shadowOf(RuntimeEnvironment.getApplication().contentResolver).registerOutputStreamSupplier(
                Uri.parse("content://media/external/downloads/1"),
            ) {
                if (provider.refuseOpen) throw FileNotFoundException("Download storage unavailable")
                provider.output.outputStream()
            }
        }

    @Test fun privateExportPreservesContentOnAndroid9() {
        val outcome = DownloadFolderWriter.write(
            RuntimeEnvironment.getApplication(), "export.json", "application/json", "{}".toByteArray(),
        )
        assertTrue(outcome.saved)
        assertEquals("{}", File(requireNotNull(outcome.path)).readText())
    }

    @Test fun failedPrivateExportRemovesPartialFile() {
        val context = RuntimeEnvironment.getApplication()
        val file = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "failed.json")
        val outcome = DownloadFolderWriter.writeStream(context, file.name, "application/json") {
            it.write("partial".toByteArray())
            throw IOException("Storage full")
        }
        assertFalse(outcome.saved)
        assertFalse("A failed export must not leave a partial file", file.exists())
    }

    @Test fun failedPrivateExportPreservesExistingFile() {
        val context = RuntimeEnvironment.getApplication()
        val root = requireNotNull(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS))
        root.mkdirs()
        val file = File(root, "existing.json").apply { writeText("original") }
        val outcome = DownloadFolderWriter.writeStream(context, file.name, "application/json") {
            it.write("partial".toByteArray())
            throw IOException("Storage full")
        }
        assertFalse(outcome.saved)
        assertEquals("original", file.readText())
    }

    @Test @Config(sdk = [29]) fun sharedExportPublishesCompleteContent() {
        val provider = provider()
        val outcome = DownloadFolderWriter.write(
            RuntimeEnvironment.getApplication(), "export.json", "application/json", "{}".toByteArray(),
        )
        assertTrue(outcome.saved)
        assertEquals("${Environment.DIRECTORY_DOWNLOADS}/export.json", outcome.path)
        assertEquals("{}", provider.output.readText())
        assertEquals(0, provider.deleted)
    }

    @Test @Config(sdk = [29]) fun failedSharedOpenRemovesPendingEntryAndFallsBack() {
        val provider = provider().apply { refuseOpen = true }
        val outcome = DownloadFolderWriter.write(
            RuntimeEnvironment.getApplication(), "export.json", "application/json", "{}".toByteArray(),
        )
        assertTrue(outcome.saved)
        assertEquals("{}", File(requireNotNull(outcome.path)).readText())
        assertEquals(1, provider.deleted)
    }

    @Test @Config(sdk = [29]) fun refusedSharedInsertFallsBackToPrivateDirectory() {
        provider().refuseInsert = true
        val outcome = DownloadFolderWriter.write(
            RuntimeEnvironment.getApplication(), "export.json", "application/json", "{}".toByteArray(),
        )
        assertTrue(outcome.saved)
        assertEquals("{}", File(requireNotNull(outcome.path)).readText())
    }

    @Test @Config(sdk = [29]) fun failedPublishRemovesPendingEntryAndFallsBack() {
        val provider = provider().apply { refusePublish = true }
        val outcome = DownloadFolderWriter.write(
            RuntimeEnvironment.getApplication(), "export.json", "application/json", "{}".toByteArray(),
        )
        assertTrue(outcome.saved)
        assertEquals("{}", File(requireNotNull(outcome.path)).readText())
        assertEquals(1, provider.deleted)
    }
}
