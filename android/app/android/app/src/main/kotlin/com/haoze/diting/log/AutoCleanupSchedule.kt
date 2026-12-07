package com.haoze.diting.log

import java.util.Calendar
import java.util.TimeZone

internal object AutoCleanupSchedule {
    const val DAY_MS = 24L * 60 * 60 * 1000

    fun nextRun(
        nowMs: Long,
        timeMinutes: Int,
        zone: TimeZone = TimeZone.getDefault(),
    ): Long {
        val minutes = timeMinutes.coerceIn(0, AutoCleanupPolicy.MINUTES_PER_DAY - 1)
        val calendar = Calendar.getInstance(zone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, minutes / 60)
            set(Calendar.MINUTE, minutes % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMs) add(Calendar.DAY_OF_YEAR, 1)
        }
        return calendar.timeInMillis
    }

    fun advance(
        scheduledAtMs: Long,
        intervalDays: Int,
        nowMs: Long,
        zone: TimeZone = TimeZone.getDefault(),
    ): Long {
        val interval = intervalDays.coerceAtLeast(1)
        var next = scheduledAtMs
        if (next <= 0L) next = nextRun(nowMs, 0, zone)
        var guard = 0
        while (next <= nowMs && guard < MAX_ADVANCE_STEPS) {
            next = addDays(next, interval, zone)
            guard++
        }
        return next
    }

    fun addDays(
        timeMs: Long,
        days: Int,
        zone: TimeZone = TimeZone.getDefault(),
    ): Long = Calendar.getInstance(zone).apply {
        timeInMillis = timeMs
        add(Calendar.DAY_OF_YEAR, days)
    }.timeInMillis

    private const val MAX_ADVANCE_STEPS = 20_000
}
