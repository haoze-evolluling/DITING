package com.haoze.diting.platform

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

class UpdateApkDownloaderTest {
    @get:Rule val folder = TemporaryFolder()

    private class Response(
        private val body: InputStream,
        private val length: Long,
        private val status: Int = 200,
    ) : HttpURLConnection(URL("https://example.test/update.apk")) {
        var disconnected = false
        override fun connect() = Unit
        override fun disconnect() { disconnected = true }
        override fun usingProxy() = false
        override fun getResponseCode() = status
        override fun getContentLengthLong() = length
        override fun getInputStream() = body
    }

    private fun download(response: Response): File = UpdateApkDownloader.download(
        "https://example.test/update.apk", folder.root, "update.apk", { _, _ -> },
    ) { response }

    private fun assertFailed(response: Response) {
        assertThrows(IOException::class.java) { download(response) }
        assertTrue(response.disconnected)
        assertTrue(folder.root.listFiles()!!.none { it.name.endsWith(".part") })
    }

    @Test fun completeDownloadReplacesPreviousApk() {
        val existing = File(folder.root, "update.apk").apply { writeText("old APK") }
        val response = Response(ByteArrayInputStream("new APK".toByteArray()), 7)
        assertEquals(existing, download(response))
        assertEquals("new APK", existing.readText())
        assertTrue(response.disconnected)
        assertEquals(listOf("update.apk"), folder.root.list()!!.toList())
    }

    @Test fun truncatedResponsePreservesPreviousApk() {
        val existing = File(folder.root, "update.apk").apply { writeText("old APK") }
        assertFailed(Response(ByteArrayInputStream("partial".toByteArray()), 100))
        assertEquals("old APK", existing.readText())
    }

    @Test fun emptyResponseDoesNotPublishApk() {
        assertFailed(Response(ByteArrayInputStream(byteArrayOf()), -1))
        assertFalse(File(folder.root, "update.apk").exists())
    }

    @Test fun partialHttpResponseDoesNotPublishApk() {
        assertFailed(Response(ByteArrayInputStream("part".toByteArray()), 4, 206))
        assertFalse(File(folder.root, "update.apk").exists())
    }

    @Test fun unknownLengthDownloadRemainsSupported() {
        assertEquals("APK", download(Response(ByteArrayInputStream("APK".toByteArray()), -1)).readText())
    }

    @Test fun readFailureClosesStreamAndRemovesPartialFile() {
        var closed = false
        val body = object : InputStream() {
            override fun read(): Int = throw IOException("Connection reset")
            override fun close() { closed = true }
        }
        assertFailed(Response(body, 100))
        assertTrue(closed)
        assertFalse(File(folder.root, "update.apk").exists())
    }

    @Test fun refusedPublicationPreservesTargetAndRemovesTempFile() {
        File(folder.root, "update.apk").mkdir()
        assertFailed(Response(ByteArrayInputStream("APK".toByteArray()), 3))
        assertTrue(File(folder.root, "update.apk").isDirectory)
    }

    @Test fun unsupportedUrlDoesNotCreateFilesOrOpenConnection() {
        assertThrows(IOException::class.java) {
            UpdateApkDownloader.download("file:///update.apk", folder.root, "update.apk", { _, _ -> }) {
                fail("Unsupported URL must not open a connection")
                throw AssertionError()
            }
        }
        assertTrue(folder.root.list()!!.isEmpty())
    }
}
