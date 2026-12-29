package com.haoze.diting.automation

import android.database.sqlite.SQLiteDatabase

internal object AutomationEvents {
    const val MAX_ROWS = 1000

    fun trim(db: SQLiteDatabase, maxRows: Int = MAX_ROWS): Int = db.delete(
        "automation_event",
        "id IN (" +
            "SELECT id FROM automation_event ORDER BY ts DESC, id DESC " +
            "LIMIT -1 OFFSET ?)",
        arrayOf(maxRows.toString()),
    )
}
