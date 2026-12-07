package com.haoze.diting.log

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoCleanupScheduleTest {
    private val zone: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long = Calendar.getInstance(zone).apply {
        clear()
        set(year, month - 1, day, hour, minute, 0)
    }.timeInMillis

    @Test
    fun `next run stays today before the configured time`() {
        val now = at(2026, 1, 10, 2, 30)
        assertEquals(
            at(2026, 1, 10, 3, 0),
            AutoCleanupSchedule.nextRun(now, 3 * 60, zone),
        )
    }

    @Test
    fun `next run moves to tomorrow at or after the configured time`() {
        val now = at(2026, 1, 10, 3, 0)
        assertEquals(
            at(2026, 1, 11, 3, 0),
            AutoCleanupSchedule.nextRun(now, 3 * 60, zone),
        )
    }

    @Test
    fun `advance keeps the time of day and skips missed intervals`() {
        val scheduled = at(2026, 1, 1, 3, 0)
        val now = at(2026, 1, 10, 4, 0)
        assertEquals(
            at(2026, 1, 11, 3, 0),
            AutoCleanupSchedule.advance(scheduled, 1, now, zone),
        )
        assertEquals(
            at(2026, 1, 13, 3, 0),
            AutoCleanupSchedule.advance(scheduled, 3, now, zone),
        )
    }
}
