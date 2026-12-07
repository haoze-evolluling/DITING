package com.haoze.diting.platform

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

internal class AutoBackupStore(
    private val context: Context,
    private val openStream: (File) -> OutputStream = { FileOutputStream(it) },
) {

    companion object {
        private const val TAG = "AutoBackupStore"
        private const val DIR = "auto-backups"
        private const val TEMP_SUFFIX = ".part"
        private const val UI_PREFS = "dns_vpn_prefs"
        private const val RETENTION_DAYS_KEY = "auto_backup_retention_days"
        private const val DEFAULT_RETENTION_DAYS = 10
        private const val MIN_RETENTION_DAYS = 1
        private const val MAX_RETENTION_DAYS = 365
        private const val MAX_STALE_TEMP_MS = 60L * 60 * 1000
        private const val MAX_READ_BYTES = 16L * 1024 * 1024
        private val activeTemps = ConcurrentHashMap.newKeySet<File>()
        private val handles = AtomicInteger(1000)
    }

    private class Session(
        val handle: Int,
        val name: String,
        val temp: File,
        val stream: OutputStream,
    )

    @Volatile
    private var session: Session? = null

    fun begin(rawName: String): Map<String, Any?> = synchronized(this) {
        if (session != null) {
            return mapOf<String, Any?>("handle" to null, "error" to "另一个自动备份正在写入")
        }
        val directory = directory()
        if (!directory.exists() && !directory.mkdirs()) {
            return mapOf<String, Any?>("handle" to null, "error" to "无法创建自动备份目录")
        }
        purgeLocked()
        val name = safeName(rawName)
        var temp: File? = null
        return runCatching {
            val file = File.createTempFile(".backup-", TEMP_SUFFIX, directory)
            temp = file
            val stream = openStream(file)
            activeTemps.add(file)
            val handle = handles.incrementAndGet()
            session = Session(handle, name, file, stream)
            mapOf("handle" to handle, "name" to name, "error" to null)
        }.getOrElse { error ->
            runCatching { temp?.delete() }
            Log.w(TAG, "begin failed", error)
            mapOf<String, Any?>("handle" to null, "error" to (error.message ?: "无法写入自动备份"))
        }
    }

    fun append(handle: Int, chunk: String): Boolean = synchronized(this) {
        val current = session ?: return false
        if (current.handle != handle) return false
        return runCatching {
            current.stream.write(chunk.toByteArray(Charsets.UTF_8))
            current.stream.flush()
            true
        }.getOrElse { error ->
            Log.w(TAG, "append failed", error)
            closeLocked(delete = true)
            false
        }
    }

    fun end(handle: Int): Map<String, Any?> = synchronized(this) {
        val current = session
        if (current == null || current.handle != handle) {
            return mapOf<String, Any?>("saved" to false, "error" to "自动备份会话已关闭")
        }
        session = null
        val result = runCatching {
            current.stream.use { it.flush() }
            val target = uniqueFile(current.name)
            Files.move(current.temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            target.setLastModified(System.currentTimeMillis())
            purgeLocked()
            mapOf<String, Any?>(
                "saved" to true,
                "name" to target.name,
                "path" to target.absolutePath,
                "error" to null,
            )
        }.getOrElse { error ->
            Log.w(TAG, "end failed", error)
            runCatching { current.temp.delete() }
            mapOf<String, Any?>("saved" to false, "error" to (error.message ?: "保存自动备份失败"))
        }
        activeTemps.remove(current.temp)
        return result
    }

    fun abort() = synchronized(this) { closeLocked(delete = true) }

    fun purge(): Int = synchronized(this) {
        val directory = directory()
        if (!directory.exists()) return 0
        purgeLocked()
    }

    fun info(): Map<String, Any?> = runCatching {
        val files = backupFiles()
        val latest = files.maxByOrNull { it.lastModified() }
        mapOf<String, Any?>(
            "count" to files.size,
            "totalBytes" to files.sumOf { it.length() },
            "latestMs" to (latest?.lastModified() ?: 0L),
            "latestName" to latest?.name,
        )
    }.getOrElse {
        mapOf<String, Any?>("count" to 0, "totalBytes" to 0L, "latestMs" to 0L)
    }

    fun list(): Map<String, Any?> = runCatching {
        mapOf<String, Any?>(
            "items" to backupFiles().map { file ->
                mapOf<String, Any?>(
                    "name" to file.name,
                    "sizeBytes" to file.length(),
                    "modifiedMs" to file.lastModified(),
                )
            },
        )
    }.getOrElse { error ->
        Log.w(TAG, "list failed", error)
        mapOf<String, Any?>(
            "items" to emptyList<Map<String, Any?>>(),
            "error" to (error.message ?: "无法读取自动备份列表"),
        )
    }

    fun read(rawName: String): Map<String, Any?> = runCatching {
        val file = backupFiles().firstOrNull { it.name == rawName }
            ?: return@runCatching mapOf<String, Any?>(
                "content" to null,
                "error" to "备份文件不存在",
            )
        if (file.length() > MAX_READ_BYTES) {
            return@runCatching mapOf<String, Any?>(
                "content" to null,
                "error" to "备份文件过大，无法恢复",
            )
        }
        mapOf<String, Any?>(
            "content" to file.readText(Charsets.UTF_8),
            "error" to null,
        )
    }.getOrElse { error ->
        Log.w(TAG, "read failed", error)
        mapOf<String, Any?>(
            "content" to null,
            "error" to (error.message ?: "无法读取自动备份"),
        )
    }

    fun backupFiles(): List<File> {
        val directory = directory()
        if (!directory.exists()) return emptyList()
        return directory.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    private fun purgeLocked(): Int {
        val directory = directory()
        val files = directory.listFiles() ?: return 0
        val now = System.currentTimeMillis()
        val cutoff = now - retentionDays() * 24L * 60 * 60 * 1000
        var removed = 0
        for (file in files) {
            if (!file.isFile) continue
            if (file in activeTemps) continue
            val staleTemp = file.name.endsWith(TEMP_SUFFIX) &&
                now - file.lastModified() > MAX_STALE_TEMP_MS
            val expired = file.name.endsWith(".json") && file.lastModified() < cutoff
            if (staleTemp || expired) {
                if (runCatching { file.delete() }.getOrDefault(false)) removed++
            }
        }
        return removed
    }

    private fun retentionDays(): Int = context
        .getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
        .getInt(RETENTION_DAYS_KEY, DEFAULT_RETENTION_DAYS)
        .coerceIn(MIN_RETENTION_DAYS, MAX_RETENTION_DAYS)

    private fun uniqueFile(name: String): File {
        val directory = directory()
        val candidate = File(directory, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val extension = if (dot > 0) name.substring(dot) else ""
        var index = 2
        while (true) {
            val next = File(directory, "$base-$index$extension")
            if (!next.exists()) return next
            index++
        }
    }

    private fun closeLocked(delete: Boolean) {
        val current = session ?: return
        session = null
        runCatching { current.stream.close() }
        if (delete) runCatching { current.temp.delete() }
        activeTemps.remove(current.temp)
    }

    private fun directory(): File = File(context.filesDir, DIR)

    private fun safeName(raw: String): String {
        val cleaned = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('_')
        val base = cleaned.ifEmpty { "DITING-auto-backup.json" }
        return if (base.endsWith(".json")) base else "$base.json"
    }
}
