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

internal object DatabaseRecoveryStore {
    private const val TAG = "DatabaseRecoveryStore"
    private const val BACKUP_DIR = "database-backups"
    private const val SOURCE_STAMP = "source.stamp"
    private const val MAX_SNAPSHOT_BYTES = 2L * 1024 * 1024 * 1024
    private const val MAX_BACKUP_BYTES = 2L * 1024 * 1024 * 1024
    private const val SNAPSHOT_INTERVAL_MS = 24L * 60 * 60 * 1000
    private const val SCHEMA_VERSION = 7
    private const val BUSY_TIMEOUT_MS = 5_000
    private const val SNAPSHOT_ATTEMPTS = 3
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
                // Never close the cached connection while another app process
                // exists: closing a WAL connection may checkpoint and unlink the
                // WAL that this process is still writing to. The in-process file
                // descriptor scan below runs after the close so only residual
                // connections of this process can block the recovery.
                if (otherProcessRunning(context)) {
                    return@withLock mapOf("status" to "unavailable", "detail" to "another app process is running; restart required")
                }
                closeConnections()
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
            requireNotNull(applicationId(database))
            if (!file.isFile) return@withLock failed(database, "database validation failed")
            // Nothing touched the source since the last validated snapshot, so
            // skip both the full quick_check and the copy.
            if (snapshotIsCurrent(file)) return@withLock mapOf("status" to "ok")
            backupLocked(database, file)
        }
    } catch (error: Exception) {
        failed(database, "snapshot failed: ${error.message}")
    }

    // Startup hook: only refresh the snapshot when the previous one is older
    // than the retention interval. A snapshot taken on every process start
    // copies the whole database + WAL whenever the last run wrote anything.
    fun backupIfDue(
        context: Context,
        database: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Map<String, Any> = try {
        withLock(context, database) {
            val file = context.getDatabasePath(database)
            requireNotNull(applicationId(database))
            if (!file.isFile) return@withLock failed(database, "database validation failed")
            if (snapshotIsCurrent(file)) return@withLock mapOf("status" to "ok")
            val directory = directory(file)
            val current = File(directory, "current.sqlite")
            val stamp = File(directory, SOURCE_STAMP)
            if (current.isFile && stamp.isFile) {
                val last = current.lastModified()
                if (last > 0L && nowMs >= last && nowMs - last < SNAPSHOT_INTERVAL_MS) {
                    return@withLock mapOf("status" to "ok")
                }
            }
            backupLocked(database, file)
        }
    } catch (error: Exception) {
        failed(database, "snapshot failed: ${error.message}")
    }

    private fun backupLocked(database: String, file: File): Map<String, Any> {
        val id = requireNotNull(applicationId(database))
        if (inspect(file, id) !is Inspection.Valid) {
            return failed(database, "database validation failed")
        }
        return if (snapshotLocked(file, id)) mapOf("status" to "ok")
        else failed(database, "snapshot copy or validation failed")
    }

    private fun snapshotLocked(file: File, expectedId: Int): Boolean {
        val directory = directory(file)
        val staging = File(directory, "candidate.sqlite")
        try {
            if (!directory.isDirectory && !directory.mkdirs()) return false
            // The snapshot is taken without opening the live database: a closing
            // read/write connection may checkpoint and unlink the WAL that another
            // process still writes to, which is exactly what must not happen here.
            // Android has no deferred transaction API before API 35 and its BEGIN
            // is always EXCLUSIVE, so the copy is repeated until the main database
            // file is unchanged across the whole copy. A concurrent checkpoint
            // always rewrites the main file, so this detects the only window in
            // which a WAL reset could lose committed pages.
            val wal = File(file.path + "-wal")
            val journal = File(file.path + "-journal")
            if (journal.isFile && journal.length() > 0L) return false
            if (file.length() + (if (wal.isFile) wal.length() else 0L) > MAX_SNAPSHOT_BYTES) return false
            var copied = false
            var sourceDb = FileStamp(0, 0)
            var sourceWal: FileStamp? = null
            for (attempt in 0 until SNAPSHOT_ATTEMPTS) {
                deleteGroup(staging)
                val before = fileStamp(file)
                val beforeWal = wal.takeIf { it.isFile }?.let(::fileStamp)
                copy(file, staging)
                if (wal.isFile) copy(wal, File(staging.path + "-wal"))
                if (before == fileStamp(file)) {
                    copied = true
                    sourceDb = before
                    sourceWal = beforeWal
                    break
                }
            }
            if (!copied) return false
            openReadWrite(staging).use { candidate ->
                candidate.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { cursor ->
                    if (!cursor.moveToFirst() || cursor.getInt(0) != 0 || cursor.getLong(1) != cursor.getLong(2)) return false
                }
                candidate.disableWriteAheadLogging()
            }
            deleteSidecars(staging)
            if (inspect(staging, expectedId) !is Inspection.Valid) return false
            val current = File(directory, "current.sqlite")
            val previous = File(directory, "previous.sqlite")
            val rotated = current.isFile && inspect(current, expectedId) is Inspection.Valid
            if (rotated) {
                if (previous.exists() && !previous.delete()) throw IOException("cannot remove ${previous.path}")
                replace(current, previous)
            }
            try {
                replace(staging, current)
            } catch (error: Exception) {
                if (rotated) runCatching { replace(previous, current) }
                throw error
            }
            writeSourceStamp(directory, sourceDb, sourceWal)
            val total = current.length() + (if (previous.isFile) previous.length() else 0L)
            if (total > MAX_BACKUP_BYTES && previous.isFile) runCatching { previous.delete() }
            return true
        } catch (error: Exception) {
            Log.w(TAG, "snapshot failed for ${file.name}", error)
            return false
        } finally {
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
                db.rawQuery("PRAGMA busy_timeout = $BUSY_TIMEOUT_MS", null).use { it.moveToFirst() }
                db.rawQuery("PRAGMA quick_check(1)", null).use { cursor ->
                    if (!cursor.moveToFirst() || !cursor.getString(0).equals("ok", true)) return Inspection.Corrupt("quick_check failed")
                }
                db.rawQuery("PRAGMA application_id", null).use { cursor ->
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

    // Only an unreadable WAL is reported here. A short or not-yet-initialized
    // WAL header is normal while another process is committing its first
    // transaction; SQLite itself treats an invalid header as an empty WAL.
    // Treating either as corruption would quarantine a live database during a
    // concurrent import, so the header contents are left to SQLite.
    private fun walProblem(file: File): Inspection? {
        val wal = File(file.path + "-wal")
        if (!wal.isFile || wal.length() == 0L) return null
        return try {
            RandomAccessFile(wal, "r").use { it.read() }
            null
        } catch (error: Exception) {
            Inspection.Unavailable("cannot read WAL: ${error.message}")
        }
    }

    private fun otherProcessRunning(context: Context): Boolean {
        val processes = (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.runningAppProcesses.orEmpty()
        return processes.any { it.uid == android.os.Process.myUid() && it.pid != android.os.Process.myPid() }
    }

    private fun inUse(context: Context, file: File): Boolean {
        if (otherProcessRunning(context)) return true
        val paths = suffixes.map { file.absolutePath + it }.toSet()
        return File("/proc/self/fd").listFiles().orEmpty().any { descriptor ->
            runCatching { Os.readlink(descriptor.path) in paths }.getOrDefault(false)
        }
    }

    private fun openReadWrite(file: File): SQLiteDatabase = SQLiteDatabase.openDatabase(
        file.path, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING,
        DatabaseErrorHandler { db -> runCatching { db.close() } },
    )

    private data class FileStamp(val length: Long, val lastModified: Long)

    private fun fileStamp(file: File) = FileStamp(file.length(), file.lastModified())

    private fun stampValue(db: FileStamp, wal: FileStamp?): String =
        "${db.length}:${db.lastModified}:${wal?.length ?: -1}:${wal?.lastModified ?: -1}"

    private fun writeSourceStamp(directory: File, db: FileStamp, wal: FileStamp?) {
        runCatching { File(directory, SOURCE_STAMP).writeText(stampValue(db, wal)) }
    }

    // The source stamp is recorded at the start of a successful copy. When both
    // the main file and the WAL still match it, no write or checkpoint has
    // touched the files since, so the existing snapshot is already current.
    private fun snapshotIsCurrent(file: File): Boolean {
        val journal = File(file.path + "-journal")
        if (journal.isFile && journal.length() > 0L) return false
        val current = File(directory(file), "current.sqlite")
        val parent = current.parentFile
        if (!current.isFile || parent?.isDirectory != true) return false
        val recorded = runCatching { File(parent, SOURCE_STAMP).readText().trim() }
            .getOrNull() ?: return false
        val wal = File(file.path + "-wal")
        val dbStamp = fileStamp(file)
        val walStamp = wal.takeIf { it.isFile }?.let(::fileStamp)
        return recorded == stampValue(dbStamp, walStamp)
    }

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
