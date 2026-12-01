package com.haoze.diting.platform

import android.content.Context
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.util.Log
import com.haoze.diting.log.RuntimeEventLog
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 启动前的规则库自检。
 *
 * 规则库一旦损坏，Android 默认的 `DatabaseErrorHandler` 会在读取时报错后
 * **直接删除数据库文件**，用户看到的就是「规则/订阅突然全没了」。这里在
 * 任何连接打开之前先检查（文件头 + WAL 头 + `PRAGMA quick_check`），
 * 发现损坏时把整组文件移到 `databases/recovery/` 备份，再由 Flutter 重建空库。
 *
 * 只在主进程、且在该库尚未被任何连接打开时调用。
 */
internal object RuleDatabasePreflight {
    private const val TAG = "RuleDatabasePreflight"
    private const val WAL_MAGIC_LE = 0x377f0682L
    private const val WAL_MAGIC_BE = 0x377f0683L
    private const val WAL_VERSION = 3007000L

    fun check(context: Context, database: String): Map<String, Any> {
        val file = context.getDatabasePath(database)
        if (!file.isFile) return mapOf("status" to "absent")
        val problem = headerProblem(file)
            ?: walProblem(file)
            ?: quickCheckProblem(file)
        if (problem == null) return mapOf("status" to "ok")
        return recover(database, file, problem)
    }

    /** SQLite 文件头：magic、页大小。O(1)，不依赖 SQLite 打开文件。 */
    private fun headerProblem(file: File): String? {
        val header = readHeader(file, 100) ?: return "short header (${file.length()} bytes)"
        val magic = String(header, 0, 15, Charsets.US_ASCII)
        if (magic != "SQLite format 3" || header[15].toInt() != 0) {
            return "bad database magic"
        }
        val raw = ((header[16].toInt() and 0xFF) shl 8) or (header[17].toInt() and 0xFF)
        val pageSize = if (raw == 1) 65536 else raw
        if (pageSize < 512 || pageSize > 65536 || (pageSize and (pageSize - 1)) != 0) {
            return "bad database page size $pageSize"
        }
        return null
    }

    /**
     * WAL 头损坏时系统 SQLite 会报 "file is not a database"，这是本次事故
     * 的实际表现之一，所以要在打开之前单独检查。
     */
    private fun walProblem(file: File): String? {
        val wal = File(file.path + "-wal")
        if (!wal.isFile || wal.length() == 0L) return null
        val header = readHeader(wal, 32) ?: return "short wal header (${wal.length()} bytes)"
        val magic = readBigEndian(header, 0)
        if (magic != WAL_MAGIC_LE && magic != WAL_MAGIC_BE) {
            return "bad wal magic"
        }
        val version = readBigEndian(header, 4)
        if (version != WAL_VERSION) return "unsupported wal version $version"
        val pageSize = readBigEndian(header, 8)
        if (pageSize < 512L || pageSize > 65536L || (pageSize and (pageSize - 1)) != 0L) {
            return "bad wal page size $pageSize"
        }
        return null
    }

    /**
     * 完整但较快的结构检查。用自定义错误处理器打开，确保 Android 不会在
     * 这里静默删库；只有确认损坏才交给 [recover]。
     */
    private fun quickCheckProblem(file: File): String? {
        var reported = false
        val handler = DatabaseErrorHandler { db ->
            reported = true
            Log.e(TAG, "sqlite reported corruption for ${file.name}")
            runCatching { db.close() }
        }
        return try {
            SQLiteDatabase.openDatabase(
                file.path,
                null,
                // 与 sqflite / 引擎保持一致，避免这次探活把 WAL 切回 rollback
                // journal（Android 每次打开都会按 flag 重设 journal mode）。
                SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING,
                handler,
            ).use { db ->
                db.rawQuery("PRAGMA quick_check(1)", null).use { cursor ->
                    when {
                        !cursor.moveToFirst() -> "quick_check returned no result"
                        cursor.getString(0).equals("ok", ignoreCase = true) -> null
                        else -> "quick_check: ${cursor.getString(0)}"
                    }
                }
            }
        } catch (error: Throwable) {
            val detail = "${error.javaClass.simpleName}: ${error.message}"
            if (reported || isCorruption(error)) {
                "quick_check failed: $detail"
            } else {
                // 被占用/只读等不是损坏；这里不做恢复，留给正常的打开错误路径。
                RuntimeEventLog.warn(
                    "db",
                    "preflight_skipped",
                    "database" to file.name,
                    "detail" to detail,
                )
                null
            }
        }
    }

    private fun recover(database: String, file: File, problem: String): Map<String, Any> {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val backupDir = File(file.parentFile, "recovery/$database-$stamp")
        if (!backupDir.isDirectory && !backupDir.mkdirs()) {
            return failed(database, problem, "cannot create backup directory")
        }
        // 先移 WAL/SHM，最后移主库；中途失败时主库还在，便于人工处理。
        for (suffix in listOf("-wal", "-shm", "-journal")) {
            val sidecar = File(file.path + suffix)
            if (!sidecar.isFile) continue
            if (!sidecar.renameTo(File(backupDir, sidecar.name))) {
                return failed(database, problem, "cannot move ${sidecar.name}")
            }
        }
        if (!file.renameTo(File(backupDir, file.name))) {
            return failed(database, problem, "cannot move ${file.name}")
        }
        RuntimeEventLog.error(
            "db",
            "rule_database_recovered",
            "database" to database,
            "problem" to problem,
            "backup" to backupDir.absolutePath,
        )
        return mapOf(
            "status" to "recovered",
            "backup" to backupDir.absolutePath,
            "detail" to problem,
        )
    }

    private fun failed(database: String, problem: String, detail: String): Map<String, Any> {
        RuntimeEventLog.error(
            "db",
            "rule_database_recovery_failed",
            "database" to database,
            "problem" to problem,
            "detail" to detail,
        )
        return mapOf("status" to "failed", "detail" to detail)
    }

    private fun readHeader(file: File, length: Int): ByteArray? {
        if (!file.isFile || file.length() < length) return null
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                ByteArray(length).also { raf.readFully(it) }
            }
        }.getOrNull()
    }

    private fun readBigEndian(bytes: ByteArray, offset: Int): Long {
        return ((bytes[offset].toLong() and 0xFF) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
            (bytes[offset + 3].toLong() and 0xFF)
    }

    private fun isCorruption(error: Throwable): Boolean {
        if (error is SQLiteDatabaseCorruptException) return true
        val text = buildString {
            var current: Throwable? = error
            var depth = 0
            while (current != null && depth < 4) {
                append(current.message.orEmpty()).append(' ')
                current = current.cause
                depth++
            }
        }.lowercase(Locale.US)
        return text.contains("not a database") ||
            text.contains("malformed") ||
            text.contains("corrupt")
    }
}
