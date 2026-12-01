package com.haoze.diting.platform

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.BufferedOutputStream
import java.io.File
import java.io.OutputStream

internal data class DownloadWrite(
    val saved: Boolean,
    val path: String?,
    val error: String?,
) {
    fun toMap(): Map<String, Any?> =
        mapOf("saved" to saved, "path" to path, "error" to error)

    companion object {
        fun failed(error: String? = null) = DownloadWrite(false, null, error)
    }
}

internal object DownloadFolderWriter {

    fun write(context: Context, name: String, mime: String, bytes: ByteArray): DownloadWrite =
        writeStream(context, name, mime) { it.write(bytes) }

    /** 流式写入下载目录，避免把大文件（如崩溃恢复 ZIP）整体读入内存。 */
    fun writeStream(
        context: Context,
        name: String,
        mime: String,
        writer: (OutputStream) -> Unit,
    ): DownloadWrite =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            writePrivate(context, name, writer)
        } else {
            runCatching { writeShared(context, name, mime, writer) }
                .getOrElse { writePrivate(context, name, writer) }
        }

    private fun writeShared(
        context: Context,
        name: String,
        mime: String,
        writer: (OutputStream) -> Unit,
    ): DownloadWrite {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: return DownloadWrite.failed()
        val stream = resolver.openOutputStream(uri)
        if (stream == null) {
            runCatching { resolver.delete(uri, null, null) }
            return DownloadWrite.failed()
        }
        return try {
            BufferedOutputStream(stream).use(writer)
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            val written = displayName(resolver, uri) ?: name
            DownloadWrite(true, "${Environment.DIRECTORY_DOWNLOADS}/$written", null)
        } catch (error: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            // 交给 writeStream 统一退回私有目录，保持原有降级行为。
            throw error
        }
    }

    private fun displayName(resolver: ContentResolver, uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()

    private fun writePrivate(
        context: Context,
        name: String,
        writer: (OutputStream) -> Unit,
    ): DownloadWrite {
        val root = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "downloads")
        if (!root.exists() && !root.mkdirs()) return DownloadWrite.failed()
        return runCatching {
            val file = File(root, name)
            BufferedOutputStream(file.outputStream()).use(writer)
            DownloadWrite(true, file.absolutePath, null)
        }.getOrElse { DownloadWrite.failed(it.message) }
    }
}
