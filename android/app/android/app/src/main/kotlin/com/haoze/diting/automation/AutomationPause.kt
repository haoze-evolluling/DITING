package com.haoze.diting.automation

import android.content.Context
import com.haoze.diting.control.BlockPauseLink

internal object AutomationPause {
    fun pause(context: Context, minutes: Int): Long {
        val untilMs: Long =
            System.currentTimeMillis() + minutes.coerceAtLeast(0).toLong() * 60_000L
        set(context, untilMs)
        return untilMs
    }

    fun resume(context: Context) = set(context, 0L)

    private fun set(context: Context, untilMs: Long) {
        AutomationContract.prefs(context).edit()
            .putLong(AutomationContract.KEY_PAUSED_UNTIL_MS, untilMs)
            .apply()
        BlockPauseLink.apply(context)
    }
}
