package com.haoze.diting.platform

import android.app.ActivityManager
import android.content.Context
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.system.Os
import android.util.Log
import com.haoze.diting.log.RuntimeEventLog
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.UUID

internal sealed interface Inspection {
    data object Valid : Inspection
    data class Corrupt(val detail: String) : Inspection
    data class Unavailable(val detail: String) : Inspection
}

/**
 * 快照在 WAL 写锁内复制主库与 WAL，再在副本上完成检查点；不依赖 VACUUM INTO。
 * 只有确认损坏才隔离文件组。锁/IO/未来 schema/错误应用标识均不能触发重建。
 */
internal object DatabaseRecoveryStore {
    private const val TAG = "DatabaseRecoveryStore"
    private const val BACKUP_DIR = "database-backups"
    private const val MAX_SNAPSHOT_BYTES = 2L * 1024 * 1024 * 1024
    private const val SCHEMA_VERSION = 7
    private val suffixes = listOf("", "-wal", "-shm", "-journal")
    private val locks = HashMap<String, Any>()
    private val recovered = HashMap<String, Map<String, Any>>()

    private fun <T> withLock(context: Context, database: String, block: () -> T): T {
        require(applicationId(database) != null) { "unknown database" }
        val monitor = synchronized(locks) { locks.getOrPut(database) { Any() } }
        return synchronized(monitor) {
            val directory = File(context.getDatabasePath(database).parentFile, BACKUP_DIR)
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException("cannot create snapshot directory")
            RandomAccessFile(File(directory, "$database.lock"), "rw").use { lockFile ->
                lockFile.channel.lock().use { block() }
            }
        }
    }

    fun check(context: Context, database: String, closeConnections: () -> Unit = {}): Map<String, Any> =
        try {
            withLock(context, database) {
                val file = context.getDatabasePath(database)
                val previous = synchronized(recovered) { recovered[file.absolutePath] }
                if (!file.isFile) return@withLock previous ?: mapOf("status" to "absent")
                val expected = requireNotNull(applicationId(database))
                val inspection = inspect(file, expected)
                val problem = when (inspection) {
                    Inspection.Valid -> return@withLock previous ?: mapOf("status" to "ok")
                    is Inspection.Unavailable -> return@withLock mapOf("status" to "unavailable", "detail" to inspection.detail)
                    is Inspection.Corrupt -> inspection.detail
                }
                closeConnections()
                // 文件替换不能与正在使用旧 inode 的连接同时发生。其他 app 进程无法
                // 在这里安全关闭，保守等待其退出；同进程非缓存连接也必须先关闭。
                if (inUse(context, file)) {
                    return@withLock mapOf("status" to "unavailable", "detail" to "database still in use; restart required")
                }
                recover(file, database, expected, problem).also { result ->
                    if (result["status"] == "restored" || result["status"] == "rebuilt") {
                        synchronized(recovered) { recovered[file.absolutePath] = result }
                    }
                }
            }
        } catch (error: Exception) {
            failed(database, "preflight failed: ${error.message}")
        }

    private fun recover(file: File, database: String, expected: Int, problem: String): Map<String, Any> {
        val quarantine = File(file.parentFile, "recovery/${file.name}-${UUID.randomUUID()}")
        val original = File(quarantine, file.name)
        val replacement = File(file.parentFile, "restore.${file.name}")
        var preserved = false
        try {
            if (!quarantine.mkdirs()) throw IOException("cannot create recovery directory")
            copyGroup(file, original)
            preserved = true
            for (candidate in candidates(file)) {
                if (!candidate.isFile || inspect(candidate, expected) !is Inspection.Valid) continue
                deleteGroup(replacement)
                copy(candidate, replacement)
                if (inspect(replacement, expected) !is Inspection.Valid) continue
                deleteSidecars(file)
                replace(replacement, file)
                if (inspect(file, expected) !is Inspection.Valid) throw IOException("restored database validation failed")
                RuntimeEventLog.error("db", "database_restored", "database" to database, "damaged" to quarantine.absolutePath)
                return mapOf("status" to "restored", "backup" to quarantine.absolutePath, "snapshot" to candidate.absolutePath, "detail" to problem)
            }
            // 所有副本均不通过校验，完整保留原件后才清理活动路径。
            deleteGroup(file)
            RuntimeEventLog.error("db", "database_rebuild_required", "database" to database, "damaged" to quarantine.absolutePath)
            return mapOf("status" to "rebuilt", "backup" to quarantine.absolutePath, "detail" to "$problem; no valid snapshot")
        } catch (error: Exception) {
            if (preserved) {
                runCatching {
                    deleteGroup(file)
                    copyGroup(original, file)
                }.onFailure { Log.e(TAG, "rollback failed; originals kept at $quarantine", it) }
            }
            return failed(database, "recovery failed; originals kept at $quarantine: ${error.message}")
        } finally {
            runCatching { deleteGroup(replacement) }.onFailure { Log.w(TAG, "staging cleanup failed", it) }
        }
    }

    fun backup(context: Context, database: String): Map<String, Any> = try {
        withLock(context, database) {
            val file = context.getDatabasePath(database)
            val id = requireNotNull(applicationId(database))
            if (!file.isFile || inspect(file, id) !is Inspection.Valid) {
                return@withLock failed(database, "database validation failed")
            }
            if (snapshotLocked(file, id)) mapOf("status" to "ok")
            else failed(database, "snapshot copy or validation failed")
        }
    } catch (error: Exception) {
        failed(database, "snapshot failed: ${error.message}")
    }

    private fun snapshotLocked(file: File, expectedId: Int): Boolean {
        val directory = directory(file)
        val staging = File(directory, "candidate.sqlite")
        var source: SQLiteDatabase? = null
        try {
            if (!directory.isDirectory && !directory.mkdirs()) return false
            deleteGroup(staging)
            source = openReadWrite(file)
            source.beginTransactionNonExclusive()
            try {
                // WAL 写锁阻止新增提交/重置 WAL。即使另一个检查点正在更新主库，
                // 完整 WAL 的重放也会覆盖为同一提交版本，不会遗漏已提交记录。
                val wal = File(file.path + "-wal")
                if (file.length() + (if (wal.isFile) wal.length() else 0L) > MAX_SNAPSHOT_BYTES) return false
                copy(file, staging)
                if (wal.isFile) copy(wal, File(staging.path + "-wal"))
                source.setTransactionSuccessful()
            } finally {
                source.endTransaction()
            }
            openReadWrite(staging).use { candidate ->
                candidate.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { cursor ->
                    if (!cursor.moveToFirst() || cursor.getInt(0) != 0 || cursor.getLong(1) != cursor.getLong(2)) return false
                }
                // 副本转为 rollback 模式，后续只读校验不会再创建 WAL/SHM。
                candidate.disableWriteAheadLogging()
            }
            deleteSidecars(staging)
            if (inspect(staging, expectedId) !is Inspection.Valid) return false
            val current = File(directory, "current.sqlite")
            val previous = File(directory, "previous.sqlite")
            // 先复制 current，不能先移走唯一的有效备份。
            if (current.isFile && inspect(current, expectedId) is Inspection.Valid) copy(current, previous)
            replace(staging, current)
            return true
        } catch (error: Exception) {
            Log.w(TAG, "snapshot failed for ${file.name}", error)
            return false
        } finally {
            runCatching { source?.close() }
            runCatching { deleteGroup(staging) }
        }
    }

    private fun inspect(file: File, expectedId: Int): Inspection {
        val header = try {
            RandomAccessFile(file, "r").use { stream ->
                if (stream.length() < 100) return Inspection.Corrupt("short database header")
                ByteArray(100).also { stream.readFully(it) }
            }
        } catch (error: Exception) {
            return Inspection.Unavailable("cannot read database: ${error.message}")
        }
        if (String(header, 0, 16, Charsets.US_ASCII) != "SQLite format 3\u0000") return Inspection.Corrupt("invalid database header")
        val rawSize = ((header[16].toInt() and 0xff) shl 8) or (header[17].toInt() and 0xff)
        val pageSize = if (rawSize == 1) 65536 else rawSize
        if (pageSize !in 512..65536 || pageSize and (pageSize - 1) != 0) return Inspection.Corrupt("invalid database page size")
        walProblem(file)?.let { return it }
        var reported = false
        val handler = DatabaseErrorHandler { db -> reported = true; runCatching { db.close() } }
        return try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY, handler).use { db ->
                db.rawQuery("PRAGMA quick_check(1)", null).use { cursor ->
                    if (!cursor.moveToFirst() || !cursor.getString(0).equals("ok", true)) return Inspection.Corrupt("quick_check failed")
                }
                db.rawQuery("PRAGMA application_id", null).use { cursor ->
                    // 错误应用标识不是物理损坏，不得自动回退/删除外来库。
                    if (!cursor.moveToFirst() || cursor.getInt(0) != expectedId) return Inspection.Unavailable("application id mismatch")
                }
                if (db.version > SCHEMA_VERSION) return Inspection.Unavailable("unsupported schema version")
            }
            Inspection.Valid
        } catch (error: Exception) {
            if (reported || isCorruption(error)) Inspection.Corrupt("cannot validate database: ${error.message}")
            else Inspection.Unavailable("cannot validate database: ${error.message}")
        }
    }

    private fun walProblem(file: File): Inspection? {
        val wal = File(file.path + "-wal")
        if (!wal.isFile || wal.length() == 0L) return null
        val header = try {
            RandomAccessFile(wal, "r").use { stream ->
                if (stream.length() < 32) return Inspection.Corrupt("short WAL header")
                ByteArray(32).also { stream.readFully(it) }
            }
        } catch (error: Exception) {
            return Inspection.Unavailable("cannot read WAL: ${error.message}")
        }
        fun word(offset: Int): Long = (0..3).fold(0L) { value, index -> (value shl 8) or (header[offset + index].toLong() and 0xff) }
        if (word(0) != 0x377f0682L && word(0) != 0x377f0683L) return Inspection.Corrupt("invalid WAL magic")
        if (word(4) != 3007000L) return Inspection.Corrupt("invalid WAL version")
        val size = word(8)
        if (size !in 512L..65536L || size and (size - 1) != 0L) return Inspection.Corrupt("invalid WAL page size")
        return null
    }

    private fun inUse(context: Context, file: File): Boolean {
        val processes = (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.runningAppProcesses.orEmpty()
        if (processes.any { it.uid == android.os.Process.myUid() && it.pid != android.os.Process.myPid() }) return true
        val paths = suffixes.map { file.absolutePath + it }.toSet()
        return File("/proc/self/fd").listFiles().orEmpty().any { descriptor ->
            runCatching { Os.readlink(descriptor.path) in paths }.getOrDefault(false)
        }
    }

    private fun openReadWrite(file: File): SQLiteDatabase = SQLiteDatabase.openDatabase(
        file.path, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING,
        DatabaseErrorHandler { db -> runCatching { db.close() } },
    )

    private fun copy(source: File, target: File) {
        target.parentFile?.mkdirs()
        Files.copy(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private fun copyGroup(source: File, target: File) {
        for (suffix in suffixes) {
            val member = File(source.path + suffix)
            if (member.isFile) copy(member, File(target.path + suffix))
        }
    }

    private fun replace(source: File, target: File) {
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun deleteGroup(file: File) {
        deleteSidecars(file)
        if (file.exists() && !file.delete()) throw IOException("cannot remove ${file.path}")
    }

    private fun deleteSidecars(file: File) {
        for (suffix in suffixes.drop(1)) {
            val member = File(file.path + suffix)
            if (member.exists() && !member.delete()) throw IOException("cannot remove ${member.path}")
        }
    }

    // 轮换时复制 previous 会更新其 mtime，不能按文件时间判断数据新旧。
    private fun candidates(file: File) = listOf(File(directory(file), "current.sqlite"), File(directory(file), "previous.sqlite"))
    private fun directory(file: File) = File(file.parentFile, "$BACKUP_DIR/${file.name}")
    private fun applicationId(database: String): Int? = when (database) {
        "diting_normal_rules_v2" -> 0x44495431
        "diting_normal_logs_v2" -> 0x44495432
        "diting_express_rules_v2" -> 0x44495433
        "diting_express_logs_v2" -> 0x44495434
        "diting_server_rules_v2" -> 0x44495435
        "diting_server_logs_v2" -> 0x44495436
        "diting_global_v2" -> 0x44495437
        else -> null
    }
    private fun failed(database: String, detail: String): Map<String, Any> = mapOf("status" to "failed", "database" to database, "detail" to detail)
    private fun isCorruption(error: Throwable): Boolean {
        val causes = generateSequence(error) { it.cause }.take(5).toList()
        if (causes.any { it is SQLiteDatabaseCorruptException }) return true
        val message = causes.joinToString(" ") { it.message.orEmpty() }.lowercase(Locale.US)
        return "not a database" in message || "malformed" in message || "sqlite_corrupt" in message
    }
}
