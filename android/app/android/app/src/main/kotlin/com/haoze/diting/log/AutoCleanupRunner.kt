package com.haoze.diting.log

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.haoze.diting.core.rule.RuleDataset
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object AutoCleanupRunner {
    private const val TAG = "AutoCleanupRunner"
    private const val BATCH_ROWS = 5_000
    private const val DAY_MS = 24L * 60 * 60 * 1000

    private const val CRASH_DIR = "crash"
    private const val LEGACY_CRASH_DIR = "crash_logs"

    private val lock = Any()

    fun runDue(
        context: Context,
        now: Long = System.currentTimeMillis(),
        source: String,
    ): Int = synchronized(lock) {
        val settings = AutoCleanupSettings.load(context)
        val state = AutoCleanupState.load(context)
        var removed = 0
        for (category in AutoCleanupCategory.values()) {
            val policy = settings.policy(category)
            if (!policy.enabled) {
                state.remove(category)
                continue
            }
            val entry = state.get(category)
            if (entry == null || entry.fingerprint != policy.fingerprint()) {
                state.put(
                    category,
                    AutoCleanupEntry(
                        lastRunAtMs = entry?.lastRunAtMs ?: 0L,
                        nextRunAtMs = AutoCleanupSchedule.nextRun(now, policy.timeMinutes),
                        fingerprint = policy.fingerprint(),
                    ),
                )
                continue
            }
            if (entry.nextRunAtMs > now) continue
            val count = runCategory(context, category, policy, now)
            removed += count
            state.put(
                category,
                AutoCleanupEntry(
                    lastRunAtMs = now,
                    nextRunAtMs = AutoCleanupSchedule.advance(
                        entry.nextRunAtMs,
                        policy.intervalDays,
                        now,
                    ),
                    fingerprint = policy.fingerprint(),
                ),
            )
            if (count > 0) {
                Log.i(TAG, "cleaned ${category.name}: $count rows/files ($source)")
            }
        }
        state.save(context)
        removed
    }

    private fun runCategory(
        context: Context,
        category: AutoCleanupCategory,
        policy: AutoCleanupPolicy,
        now: Long,
    ): Int = when (category.files) {
        AutoCleanupCategory.FilesKind.NONE -> runDatabase(context, category, policy, now)
        AutoCleanupCategory.FilesKind.RUNTIME -> runRuntimeFiles(context, policy, now)
        AutoCleanupCategory.FilesKind.CRASH -> runCrashFiles(context, policy, now)
    }

    private fun runDatabase(
        context: Context,
        category: AutoCleanupCategory,
        policy: AutoCleanupPolicy,
        now: Long,
    ): Int {
        if (category.tables.isEmpty()) return 0
        val timeColumn = category.timeColumn ?: return 0
        val cutoff = now - policy.keepDays * DAY_MS
        val cutoffText = dayStringAt(cutoff)
        var removed = 0
        for (dataset in RuleDataset.values()) {
            val db = AppDatabase.writable(context, dataset.logsDatabase()) ?: continue
            for (table in category.tables) {
                if (!AppDatabase.hasTable(db, table)) continue
                removed += runCatching {
                    var count = 0
                    if (policy.useDays) {
                        count += deleteOlderThan(
                            db = db,
                            table = table,
                            timeColumn = timeColumn,
                            dateColumn = category.dateColumn,
                            cutoffMs = cutoff,
                            cutoffText = cutoffText,
                        )
                    }
                    if (policy.useMaxRows) {
                        count += trimToLimit(
                            db = db,
                            table = table,
                            orderColumn = category.orderColumn ?: timeColumn,
                            maxRows = policy.maxRows,
                        )
                    }
                    count
                }.onFailure {
                    Log.w(TAG, "clean ${category.name} failed for ${dataset.name}", it)
                }.getOrDefault(0)
            }
        }
        return removed
    }

    internal fun deleteOlderThan(
        db: SQLiteDatabase,
        table: String,
        timeColumn: String,
        dateColumn: Boolean,
        cutoffMs: Long,
        cutoffText: String,
    ): Int {
        val where = "rowid IN (" +
            "SELECT rowid FROM $table WHERE $timeColumn < ? LIMIT $BATCH_ROWS)"
        val args = arrayOf(if (dateColumn) cutoffText else cutoffMs.toString())
        var total = 0
        while (true) {
            val deleted = runCatching { db.delete(table, where, args) }.getOrDefault(0)
            total += deleted
            if (deleted < BATCH_ROWS) return total
        }
    }

    internal fun trimToLimit(
        db: SQLiteDatabase,
        table: String,
        orderColumn: String,
        maxRows: Int,
    ): Int {
        var remaining = countRows(db, table) - maxRows
        if (remaining <= 0) return 0
        var total = 0
        while (remaining > 0) {
            val limit = minOf(BATCH_ROWS.toLong(), remaining).toInt()
            val where = "rowid IN (" +
                "SELECT rowid FROM $table ORDER BY $orderColumn ASC, rowid ASC LIMIT $limit)"
            val deleted = runCatching { db.delete(table, where, null) }.getOrDefault(0)
            if (deleted <= 0) return total
            total += deleted
            remaining -= deleted
        }
        return total
    }

    private fun countRows(db: SQLiteDatabase, table: String): Long = runCatching {
        db.rawQuery("SELECT COUNT(*) FROM $table", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }
    }.getOrDefault(0L)

    private fun runRuntimeFiles(
        context: Context,
        policy: AutoCleanupPolicy,
        now: Long,
    ): Int {
        val root = RuntimeLogStore.dir(context)
        val runtime = root.listFiles()
            ?.filter { it.isFile && it.name.startsWith("runtime-") && it.name.endsWith(".log") }
            .orEmpty()
        val events = File(root, "events").listFiles()
            ?.filter {
                it.isFile &&
                    it.name.startsWith("runtime-events") &&
                    it.name.endsWith(".log")
            }
            .orEmpty()
        val protected = buildSet {
            runtime.maxByOrNull { it.lastModified() }?.let(::add)
            for (file in events) {
                if (!isEventArchive(file.name)) add(file)
            }
        }
        return pruneFiles(runtime + events, policy, now, protected)
    }

    private fun runCrashFiles(
        context: Context,
        policy: AutoCleanupPolicy,
        now: Long,
    ): Int {
        val files = listOf(
            File(context.filesDir, CRASH_DIR),
            File(context.filesDir, LEGACY_CRASH_DIR),
        ).flatMap { directory ->
            directory.listFiles()?.filter { it.isFile }.orEmpty()
        }
        return pruneFiles(files, policy, now, emptySet())
    }

    private fun pruneFiles(
        files: List<File>,
        policy: AutoCleanupPolicy,
        now: Long,
        protected: Set<File>,
    ): Int {
        if (files.isEmpty()) return 0
        val cutoff = now - policy.keepDays * DAY_MS
        val remaining = files.sortedByDescending { it.lastModified() }.toMutableList()
        var removed = 0
        if (policy.useDays) {
            for (file in remaining.toList()) {
                if (file in protected) continue
                if (file.lastModified() >= cutoff) continue
                if (delete(file)) {
                    remaining.remove(file)
                    removed++
                }
            }
        }
        if (policy.useMaxRows) {
            while (remaining.size > policy.maxRows) {
                val victim = remaining.asReversed().firstOrNull { it !in protected } ?: break
                if (!delete(victim)) break
                remaining.remove(victim)
                removed++
            }
        }
        return removed
    }

    private fun isEventArchive(name: String): Boolean =
        name.removeSuffix(".log").endsWith(".1")

    private fun delete(file: File): Boolean =
        runCatching { file.delete() }.getOrDefault(false)

    fun dayStringAt(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
}
