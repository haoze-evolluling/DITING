package com.haoze.diting.automation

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
class AutomationEventsTest {
    private lateinit var file: File
    private lateinit var db: SQLiteDatabase

    @Before
    fun setUp() {
        file = File(
            RuntimeEnvironment.getApplication().cacheDir,
            "automation-events-test-${System.nanoTime()}.db",
        )
        db = SQLiteDatabase.openOrCreateDatabase(file, null)
        db.execSQL(
            "CREATE TABLE automation_event (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "ts INTEGER NOT NULL, rule_id TEXT, event TEXT NOT NULL, " +
                "outcome TEXT, detail_json TEXT)",
        )
    }

    @After
    fun tearDown() {
        db.close()
        file.delete()
    }

    @Test
    fun `rows beyond the limit are deleted oldest first`() {
        insertEvents(1..1005)

        val removed = AutomationEvents.trim(db)

        assertEquals(5, removed)
        assertEquals(1000L, count())
        assertEquals(6L, minTimestamp())
    }

    @Test
    fun `table below the limit is left untouched`() {
        insertEvents(1..1000)

        val removed = AutomationEvents.trim(db)

        assertEquals(0, removed)
        assertEquals(1000L, count())
    }

    private fun insertEvents(range: IntRange) {
        db.beginTransaction()
        try {
            for (ts in range) {
                db.execSQL(
                    "INSERT INTO automation_event (ts, rule_id, event) " +
                        "VALUES ($ts, 'rule-1', 'manual')",
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun count(): Long = db.rawQuery(
        "SELECT COUNT(*) FROM automation_event",
        null,
    ).use { if (it.moveToFirst()) it.getLong(0) else 0L }

    private fun minTimestamp(): Long = db.rawQuery(
        "SELECT MIN(ts) FROM automation_event",
        null,
    ).use { if (it.moveToFirst()) it.getLong(0) else -1L }
}
