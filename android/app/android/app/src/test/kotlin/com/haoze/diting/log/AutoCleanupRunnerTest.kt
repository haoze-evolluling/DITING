package com.haoze.diting.log

import android.database.sqlite.SQLiteDatabase
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class AutoCleanupRunnerTest {
    private lateinit var file: File
    private lateinit var db: SQLiteDatabase

    @Before
    fun setUp() {
        file = File(
            RuntimeEnvironment.getApplication().cacheDir,
            "auto-cleanup-test-${System.nanoTime()}.db",
        )
        db = SQLiteDatabase.openOrCreateDatabase(file, null)
        db.execSQL(
            "CREATE TABLE dns_log (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "timestamp INTEGER NOT NULL)",
        )
        for (timestamp in 0 until 10) {
            db.execSQL("INSERT INTO dns_log (timestamp) VALUES ($timestamp)")
        }
    }

    @After
    fun tearDown() {
        db.close()
        file.delete()
    }

    @Test
    fun `rows older than the cutoff are deleted`() {
        val removed = AutoCleanupRunner.deleteOlderThan(
            db = db,
            table = "dns_log",
            timeColumn = "timestamp",
            dateColumn = false,
            cutoffMs = 5,
            cutoffText = "1970-01-01",
        )
        assertEquals(5, removed)
        assertEquals(5L, count("dns_log"))
    }

    @Test
    fun `row limit keeps the newest rows`() {
        val removed = AutoCleanupRunner.trimToLimit(
            db = db,
            table = "dns_log",
            orderColumn = "timestamp",
            maxRows = 3,
        )
        assertEquals(7, removed)
        assertEquals(3L, count("dns_log"))
        assertEquals(7L, minTimestamp("dns_log"))
    }

    @Test
    fun `row limit deletes large tables across batches`() {
        db.beginTransaction()
        try {
            for (timestamp in 10 until 12_010) {
                db.execSQL("INSERT INTO dns_log (timestamp) VALUES ($timestamp)")
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        val removed = AutoCleanupRunner.trimToLimit(
            db = db,
            table = "dns_log",
            orderColumn = "timestamp",
            maxRows = 1_000,
        )

        assertEquals(11_010, removed)
        assertEquals(1_000L, count("dns_log"))
        assertEquals(11_010L, minTimestamp("dns_log"))
    }

    private fun count(table: String): Long = db.rawQuery(
        "SELECT COUNT(*) FROM $table",
        null,
    ).use { if (it.moveToFirst()) it.getLong(0) else 0L }

    private fun minTimestamp(table: String): Long = db.rawQuery(
        "SELECT MIN(timestamp) FROM $table",
        null,
    ).use { if (it.moveToFirst()) it.getLong(0) else -1L }
}
