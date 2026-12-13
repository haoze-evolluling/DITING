package com.haoze.diting.log

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteStatement
import android.util.Log
import com.haoze.diting.log.DbWriteHealth.DropReason
import com.haoze.diting.platform.singleThreadScheduledExecutor
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class TrafficIngest(
    private val context: Context,
    private val databaseName: String,
) {
    private val executor: ScheduledExecutorService =
        singleThreadScheduledExecutor("diting-traffic-ingest")
    private val traffic: Long = LogNative.trafficNew()

    @Volatile
    private var closed = false

    private var hourlyMissingLogged = false

    private val flushTask = executor.scheduleWithFixedDelay(
        { writeBuffered() },
        FLUSH_INTERVAL_MS,
        FLUSH_INTERVAL_MS,
        TimeUnit.MILLISECONDS,
    )

    fun onTick(rows: ByteArray) {
        if (closed || rows.size < Int.SIZE_BYTES) return
        val count = ByteBuffer.wrap(rows, 0, Int.SIZE_BYTES).int
        if (count == 0) {
            TrafficRateMonitor.onTick(0, 0)
            return
        }

        val slot = slotString().toByteArray(Charsets.UTF_8)
        val packed = ByteArray(Int.SIZE_BYTES + slot.size + rows.size)
        ByteBuffer.wrap(packed).putInt(0, slot.size)
        slot.copyInto(packed, Int.SIZE_BYTES)
        rows.copyInto(packed, Int.SIZE_BYTES + slot.size)

        val outcome = LogNative.trafficOnTick(traffic, packed)
        if (outcome.droppedDate != null) {
            Log.w(TAG, "Traffic buffer overflowed; dropped ${outcome.droppedDate}")
        }
        DbWriteHealth.onDropped(outcome.droppedPackages, DropReason.OVERFLOW, TABLE)
        TrafficRateMonitor.onTick(outcome.tickTx, outcome.tickRx)
        if (outcome.flush) submitFlush()
    }

    fun close() {
        if (closed) return
        closed = true
        flushTask.cancel(false)
        runCatching {
            executor.submit(Runnable { writeBuffered(force = true) })
                .get(CLOSE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        }.onFailure { Log.w(TAG, "Final traffic flush did not complete", it) }
        executor.shutdown()
        runCatching { executor.awaitTermination(CLOSE_TIMEOUT_MS, TimeUnit.MILLISECONDS) }
        val left = LogNative.trafficClear(traffic)
        DbWriteHealth.onDropped(left, DropReason.CLOSED, TABLE)
        LogNative.trafficFree(traffic)
    }

    private fun submitFlush() {
        if (closed) return
        try {
            executor.execute { writeBuffered() }
        } catch (_: RejectedExecutionException) {
        }
    }

    private fun writeBuffered(force: Boolean = false) {
        val snapshot = LogNative.trafficTake(traffic)
        if (snapshot.isEmpty()) return

        if (!force && LogNative.trafficInBackoff(traffic)) {
            LogNative.trafficRequeue(traffic, snapshot)
            return
        }

        val db = when (val opened = AppDatabase.open(context, databaseName)) {
            is AppDatabase.Open.Ready -> opened.db
            AppDatabase.Open.Absent -> {
                DbWriteHealth.onDropped(rowCount(snapshot), DropReason.NO_DATABASE, TABLE)
                return
            }
            is AppDatabase.Open.Unavailable -> {
                requeue(snapshot)
                LogNative.trafficBackoff(traffic)
                return
            }
        }

        when (AppDatabase.tableState(db, TABLE)) {
            AppDatabase.TableState.PRESENT -> Unit
            AppDatabase.TableState.MISSING -> {
                DbWriteHealth.warn(TAG, "$databaseName has no $TABLE; dropping traffic buffer")
                DbWriteHealth.onDropped(rowCount(snapshot), DropReason.TABLE_MISSING, TABLE)
                return
            }
            AppDatabase.TableState.ERROR -> {
                requeue(snapshot)
                LogNative.trafficBackoff(traffic)
                return
            }
        }

        val hourly = AppDatabase.tableState(db, HOURLY_TABLE) ==
            AppDatabase.TableState.PRESENT
        if (!hourly && !hourlyMissingLogged) {
            hourlyMissingLogged = true
            Log.w(TAG, "$databaseName has no $HOURLY_TABLE; hourly traffic is dropped")
        }

        val failed = ArrayList<LogTrafficBatch>(snapshot.size)
        val now = System.currentTimeMillis()
        for (batch in snapshot) {
            try {
                db.beginTransaction()
                try {
                    db.compileStatement(UPDATE_SQL).use { update ->
                        db.compileStatement(INSERT_SQL).use { insert ->
                            withHourlyStatements(db, hourly) { hourlyUpdate, hourlyInsert ->
                                for (row in batch.rows) {
                                    if (row.tx <= 0 && row.rx <= 0) continue
                                    applyDelta(
                                        update = update,
                                        insert = insert,
                                        hourlyUpdate = hourlyUpdate,
                                        hourlyInsert = hourlyInsert,
                                        slot = batch.slot,
                                        row = row,
                                        now = now,
                                    )
                                }
                            }
                        }
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            } catch (t: Throwable) {
                DbWriteHealth.warn(TAG, "Unable to persist traffic batch for ${batch.slot}", t)
                failed += batch
            }
        }
        if (failed.isEmpty()) {
            LogNative.trafficResetBackoff(traffic)
        } else {
            LogNative.trafficBackoff(traffic)
            requeue(failed)
        }
    }

    private fun requeue(batches: List<LogTrafficBatch>) {
        if (closed) {
            DbWriteHealth.onDropped(rowCount(batches), DropReason.CLOSED, TABLE)
            return
        }
        LogNative.trafficRequeue(traffic, batches)
    }

    private fun rowCount(batches: List<LogTrafficBatch>): Int =
        batches.sumOf { it.rows.size }

    /// Compiling a statement fails when its table is absent, so skip the hourly
    /// pair entirely on databases that never repaired in the hourly table.
    private inline fun <T> withHourlyStatements(
        db: SQLiteDatabase,
        hourly: Boolean,
        block: (SQLiteStatement?, SQLiteStatement?) -> T,
    ): T {
        if (!hourly) return block(null, null)
        return db.compileStatement(HOURLY_UPDATE_SQL).use { update ->
            db.compileStatement(HOURLY_INSERT_SQL).use { insert ->
                block(update, insert)
            }
        }
    }

    private fun applyDelta(
        update: SQLiteStatement,
        insert: SQLiteStatement,
        hourlyUpdate: SQLiteStatement?,
        hourlyInsert: SQLiteStatement?,
        slot: String,
        row: LogTrafficRow,
        now: Long,
    ) {
        val (date, hour) = splitSlot(slot)
        val appName = appLabelFor(row.packageName)
        update.clearBindings()
        update.bindString(1, appName)
        update.bindString(2, appName)
        update.bindLong(3, row.tx)
        update.bindLong(4, row.rx)
        update.bindLong(5, now)
        update.bindString(6, date)
        update.bindString(7, row.packageName)
        if (update.executeUpdateDelete() == 0) {
            insert.clearBindings()
            insert.bindString(1, date)
            insert.bindString(2, row.packageName)
            insert.bindString(3, appName)
            insert.bindLong(4, row.tx)
            insert.bindLong(5, row.rx)
            insert.bindLong(6, now)
            insert.executeInsert()
        }
        if (hour == null) return
        hourlyUpdate ?: return
        hourlyInsert ?: return
        hourlyUpdate.clearBindings()
        hourlyUpdate.bindString(1, appName)
        hourlyUpdate.bindString(2, appName)
        hourlyUpdate.bindLong(3, row.tx)
        hourlyUpdate.bindLong(4, row.rx)
        hourlyUpdate.bindLong(5, now)
        hourlyUpdate.bindString(6, date)
        hourlyUpdate.bindLong(7, hour.toLong())
        hourlyUpdate.bindString(8, row.packageName)
        if (hourlyUpdate.executeUpdateDelete() == 0) {
            hourlyInsert.clearBindings()
            hourlyInsert.bindString(1, date)
            hourlyInsert.bindLong(2, hour.toLong())
            hourlyInsert.bindString(3, row.packageName)
            hourlyInsert.bindString(4, appName)
            hourlyInsert.bindLong(5, row.tx)
            hourlyInsert.bindLong(6, row.rx)
            hourlyInsert.bindLong(7, now)
            hourlyInsert.executeInsert()
        }
    }

    private fun splitSlot(slot: String): Pair<String, Int?> {
        val separator = slot.indexOf(SLOT_SEPARATOR)
        if (separator < 0) return slot to null
        return slot.substring(0, separator) to
            slot.substring(separator + 1).toIntOrNull()
    }

    private val labels = HashMap<String, String>()

    private fun appLabelFor(packageName: String): String {
        labels[packageName]?.let { return it }
        val label = runCatching {
            val pm = context.packageManager
            pm.getApplicationInfo(packageName, 0).loadLabel(pm).toString()
        }.getOrDefault("")
        if (label.isNotEmpty()) labels[packageName] = label
        return label
    }

    private fun slotString(): String {
        val now = Date()
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
        val hour = SimpleDateFormat("HH", Locale.US).format(now)
        return "$day$SLOT_SEPARATOR$hour"
    }

    private companion object {
        const val TAG = "TrafficIngest"
        const val TABLE = "app_traffic_daily"
        const val HOURLY_TABLE = "app_traffic_hourly"
        const val SLOT_SEPARATOR = '|'
        const val FLUSH_INTERVAL_MS = 15_000L
        const val CLOSE_TIMEOUT_MS = 500L

        const val UPDATE_SQL = """
            UPDATE app_traffic_daily SET
                app_name = CASE WHEN ? != '' THEN ? ELSE app_name END,
                tx_bytes = tx_bytes + ?,
                rx_bytes = rx_bytes + ?,
                updated_at = ?
            WHERE date = ? AND package_name = ?
        """

        const val INSERT_SQL = """
            INSERT INTO app_traffic_daily (date, package_name, app_name, tx_bytes, rx_bytes, updated_at)
            VALUES (?, ?, ?, ?, ?, ?)
        """

        const val HOURLY_UPDATE_SQL = """
            UPDATE app_traffic_hourly SET
                app_name = CASE WHEN ? != '' THEN ? ELSE app_name END,
                tx_bytes = tx_bytes + ?,
                rx_bytes = rx_bytes + ?,
                updated_at = ?
            WHERE date = ? AND hour = ? AND package_name = ?
        """

        const val HOURLY_INSERT_SQL = """
            INSERT INTO app_traffic_hourly
                (date, hour, package_name, app_name, tx_bytes, rx_bytes, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, ?)
        """
    }
}
