package com.haoze.diting.platform

import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import com.haoze.diting.log.AppDatabase
import com.haoze.diting.log.DatabaseSchemaRepair
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class DatabaseRecoveryStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private lateinit var context: Context
    private val database = "diting_normal_logs_v2"
    private val applicationId = 0x44495432
    private lateinit var file: File

    @Before fun setUp() {
        AppDatabase.closeAll()
        context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getDatabasePath(name: String) = File(temporary.root, name)
            override fun getApplicationContext(): Context = this
        }
        file = context.getDatabasePath(database)
    }

    @After fun tearDown() = AppDatabase.closeAll()

    private fun create(): SQLiteDatabase {
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        db.enableWriteAheadLogging()
        db.execSQL("CREATE TABLE marker (id INTEGER PRIMARY KEY, value TEXT)")
        db.execSQL("INSERT INTO marker VALUES (1, 'initial')")
        db.execSQL("PRAGMA application_id = $applicationId")
        db.version = 7
        return db
    }

    private fun value(path: File = file): String = SQLiteDatabase.openDatabase(
        path.path, null, SQLiteDatabase.OPEN_READONLY,
    ).use { db -> db.rawQuery("SELECT value FROM marker", null).use { cursor ->
        assertTrue(cursor.moveToFirst())
        cursor.getString(0)
    } }

    @Test fun missingSnapshotQuarantinesWholeGroupAndRemovesMain() {
        file.writeBytes(ByteArray(512) { 0x42 })
        File(file.path + "-wal").writeText("damaged-wal")
        File(file.path + "-shm").writeText("damaged-shm")
        File(file.path + "-journal").writeText("damaged-journal")
        val result = DatabaseRecoveryStore.check(context, database)
        assertEquals("rebuilt", result["status"])
        assertFalse(file.exists())
        val archive = File(result["backup"] as String)
        assertArrayEquals(ByteArray(512) { 0x42 }, File(archive, database).readBytes())
        assertEquals("damaged-wal", File(archive, "$database-wal").readText())
        assertEquals("damaged-shm", File(archive, "$database-shm").readText())
        assertEquals("damaged-journal", File(archive, "$database-journal").readText())
        assertEquals("rebuilt", DatabaseRecoveryStore.check(context, database)["status"])
    }

    @Test fun snapshotIncludesCommittedWalWhileWriterRemainsOpen() {
        create().use { writer ->
            writer.rawQuery("PRAGMA wal_autocheckpoint = 0", null).use { it.moveToFirst() }
            writer.execSQL("UPDATE marker SET value = 'committed-in-wal'")
            assertTrue(File(file.path + "-wal").length() > 32)
            assertEquals("ok", DatabaseRecoveryStore.backup(context, database)["status"])
            val current = File(temporary.root, "database-backups/$database/current.sqlite")
            assertEquals("committed-in-wal", value(current))
            assertFalse(File(current.path + "-wal").exists())
        }
    }

    @Test fun sameSizeUpdatesAreNotSkippedAndRestoreNewestSnapshot() {
        create().use { db ->
            assertEquals("ok", DatabaseRecoveryStore.backup(context, database)["status"])
            db.execSQL("UPDATE marker SET value = 'updated'")
            assertEquals("ok", DatabaseRecoveryStore.backup(context, database)["status"])
        }
        file.writeBytes(ByteArray(512) { 0x42 })
        val result = DatabaseRecoveryStore.check(context, database)
        assertEquals("restored", result["status"])
        assertEquals("updated", value())
    }

    @Test fun currentIsPreferredEvenWhenPreviousHasNewerFileTimestamp() {
        create().use { db ->
            assertEquals("ok", DatabaseRecoveryStore.backup(context, database)["status"])
            db.execSQL("UPDATE marker SET value = 'latest'")
            assertEquals("ok", DatabaseRecoveryStore.backup(context, database)["status"])
        }
        val previous = File(temporary.root, "database-backups/$database/previous.sqlite")
        assertTrue(previous.setLastModified(System.currentTimeMillis() + 60_000))
        file.writeBytes(ByteArray(512))
        assertEquals("restored", DatabaseRecoveryStore.check(context, database)["status"])
        assertEquals("latest", value())
    }

    @Test fun corruptCurrentFallsBackToPrevious() {
        create().use { db ->
            assertEquals("ok", DatabaseRecoveryStore.backup(context, database)["status"])
            db.execSQL("UPDATE marker SET value = 'second'")
            assertEquals("ok", DatabaseRecoveryStore.backup(context, database)["status"])
        }
        File(temporary.root, "database-backups/$database/current.sqlite").writeBytes(ByteArray(512))
        file.writeBytes(ByteArray(512))
        assertEquals("restored", DatabaseRecoveryStore.check(context, database)["status"])
        assertEquals("initial", value())
    }

    @Test fun applicationMismatchAndFutureSchemaAreNotRebuilt() {
        create().use { it.execSQL("PRAGMA application_id = 123") }
        assertEquals("unavailable", DatabaseRecoveryStore.check(context, database)["status"])
        assertEquals("initial", value())
        SQLiteDatabase.openOrCreateDatabase(file, null).use {
            it.execSQL("PRAGMA application_id = $applicationId")
            it.version = 8
        }
        assertEquals("unavailable", DatabaseRecoveryStore.check(context, database)["status"])
        assertEquals("initial", value())
    }

    @Test fun repairRestoresMissingLogTablesAndIndexesWithoutLosingRows() {
        create().use { db ->
            DatabaseSchemaRepair.repair(db, database)
            db.execSQL("DROP TABLE http_request_log")
            db.execSQL("DROP INDEX index_dns_log_timestamp")
            DatabaseSchemaRepair.repair(db, database)
            assertTrue(AppDatabase.hasTable(db, "http_request_log"))
            db.rawQuery("SELECT name FROM sqlite_master WHERE name = 'index_dns_log_timestamp'", null).use {
                assertTrue(it.moveToFirst())
            }
        }
        assertEquals("initial", value())
    }

    @Test fun corruptionWithAnotherAppProcessDoesNotReplaceActiveFiles() {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val process = ActivityManager.RunningAppProcessInfo().apply {
            uid = android.os.Process.myUid()
            pid = android.os.Process.myPid() + 1
        }
        shadowOf(manager).setProcesses(listOf(process))
        val damaged = ByteArray(512) { 0x42 }
        file.writeBytes(damaged)
        assertEquals("unavailable", DatabaseRecoveryStore.check(context, database)["status"])
        assertArrayEquals(damaged, file.readBytes())
        assertFalse(File(temporary.root, "recovery").exists())
    }

    @Test fun repairRestoresGlobalTablesAndIndexesWithoutLosingRows() {
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.version = 7
            DatabaseSchemaRepair.repair(db, "diting_global_v2")
            db.execSQL("INSERT INTO automation_profile VALUES ('keep', 'Keep', '{}', 1, 1)")
            db.execSQL("DROP TABLE automation_event")
            db.execSQL("DROP INDEX index_automation_rule_enabled_priority")
            DatabaseSchemaRepair.repair(db, "diting_global_v2")
            assertTrue(AppDatabase.hasTable(db, "automation_event"))
            db.rawQuery("SELECT id FROM automation_profile", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("keep", it.getString(0))
            }
            db.rawQuery("SELECT name FROM sqlite_master WHERE name = 'index_automation_rule_enabled_priority'", null).use {
                assertTrue(it.moveToFirst())
            }
        }
    }

    @Test fun snapshotKeepsLiveWalAndLaterWriterChanges() {
        create().use { writer ->
            writer.rawQuery("PRAGMA wal_autocheckpoint = 0", null).use { it.moveToFirst() }
            writer.execSQL("UPDATE marker SET value = 'before-snapshot'")
            assertTrue(File(file.path + "-wal").length() > 32)
            assertEquals("ok", DatabaseRecoveryStore.backup(context, database)["status"])
            assertTrue("live WAL was deleted by the snapshot", File(file.path + "-wal").isFile)
            writer.execSQL("UPDATE marker SET value = 'after-snapshot'")
            assertEquals("ok", DatabaseRecoveryStore.backup(context, database)["status"])
            val current = File(temporary.root, "database-backups/$database/current.sqlite")
            assertEquals("after-snapshot", value(current))
        }
    }

    @Test fun dueBackupSkipsRecentSnapshotAndRefreshesAfterInterval() {
        create().use { db ->
            assertEquals("ok", DatabaseRecoveryStore.backupIfDue(context, database)["status"])
            val current = File(temporary.root, "database-backups/$database/current.sqlite")
            assertEquals("initial", value(current))
            db.execSQL("UPDATE marker SET value = 'newer'")
            val base = current.lastModified()
            assertEquals(
                "ok",
                DatabaseRecoveryStore.backupIfDue(context, database, base + 1_000L)["status"],
            )
            assertEquals("initial", value(current))
            assertEquals(
                "ok",
                DatabaseRecoveryStore.backupIfDue(
                    context,
                    database,
                    base + 24L * 60 * 60 * 1000 + 1_000L,
                )["status"],
            )
            assertEquals("newer", value(current))
        }
    }

    @Test fun unchangedSourceDoesNotCopyTheSnapshotAgain() {
        create().use {
            assertEquals("ok", DatabaseRecoveryStore.backup(context, database)["status"])
            val current = File(temporary.root, "database-backups/$database/current.sqlite")
            assertTrue(current.setLastModified(1_000L))
            assertEquals("ok", DatabaseRecoveryStore.backup(context, database)["status"])
            assertEquals(1_000L, current.lastModified())
        }
    }

    @Test fun shortOrInvalidWalHeaderAloneIsNotCorruption() {
        create().use { }
        File(file.path + "-wal").writeBytes(ByteArray(16) { 0x42 })
        assertEquals("ok", DatabaseRecoveryStore.check(context, database)["status"])
        assertTrue(file.isFile)
        assertFalse(File(temporary.root, "recovery").exists())

        File(file.path + "-wal").writeBytes(ByteArray(64) { 0x24 })
        assertEquals("ok", DatabaseRecoveryStore.check(context, database)["status"])
        assertEquals("initial", value())
    }

    @Test fun invalidDatabaseNameReturnsFailureRatherThanThrowing() {
        assertEquals("failed", DatabaseRecoveryStore.check(context, "../not-a-database")["status"])
        assertEquals("failed", DatabaseRecoveryStore.backup(context, "../not-a-database")["status"])
    }
}
