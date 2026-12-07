package com.haoze.diting.log

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

internal object AutoCleanupScheduler {
    private const val TAG = "AutoCleanupScheduler"

    const val ACTION_TICK = "com.haoze.diting.action.AUTO_CLEANUP_TICK"

    private const val ALARM_REQUEST = 4211
    private const val WORK_DUE = "diting-auto-cleanup-due"

    @Synchronized
    fun install(context: Context) {
        sync(context, raw = null)
    }

    @Synchronized
    fun sync(
        context: Context,
        raw: String?,
    ): Long? {
        val appContext = context.applicationContext
        if (raw != null) {
            appContext
                .getSharedPreferences(AutoCleanupSettings.PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(AutoCleanupSettings.POLICY_KEY, raw)
                .commit()
        }
        val settings = AutoCleanupSettings.load(appContext)
        val state = AutoCleanupState.load(appContext)
        val now = System.currentTimeMillis()
        var earliest: Long? = null
        for (category in AutoCleanupCategory.values()) {
            val policy = settings.policy(category)
            if (!policy.enabled) {
                state.remove(category)
                continue
            }
            val existing = state.get(category)
            val fingerprint = policy.fingerprint()
            val entry = if (existing == null ||
                existing.fingerprint != fingerprint ||
                existing.nextRunAtMs <= 0L
            ) {
                AutoCleanupEntry(
                    lastRunAtMs = existing?.lastRunAtMs ?: 0L,
                    nextRunAtMs = AutoCleanupSchedule.nextRun(now, policy.timeMinutes),
                    fingerprint = fingerprint,
                )
            } else {
                existing
            }
            state.put(category, entry)
            if (earliest == null || entry.nextRunAtMs < earliest) {
                earliest = entry.nextRunAtMs
            }
        }
        state.save(appContext)
        val next = earliest
        if (next == null) {
            cancel(appContext)
        } else {
            schedule(appContext, maxOf(now, next))
        }
        return next
    }

    fun runDue(context: Context, source: String): Int {
        val removed = AutoCleanupRunner.runDue(context, source = source)
        sync(context, raw = null)
        return removed
    }

    fun enqueueNow(context: Context) {
        runCatching {
            val request = OneTimeWorkRequest.Builder(AutoCleanupWorker::class.java).build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_DUE, ExistingWorkPolicy.REPLACE, request)
        }.onFailure { Log.w(TAG, "enqueue immediate cleanup failed", it) }
    }

    private fun schedule(context: Context, triggerAtMs: Long) {
        scheduleAlarm(context, triggerAtMs)
        scheduleWork(context, triggerAtMs)
    }

    private fun scheduleAlarm(context: Context, triggerAtMs: Long) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = alarmPendingIntent(context)
        runCatching {
            val useExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                manager.canScheduleExactAlarms()
            if (useExact) {
                manager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMs,
                    pendingIntent,
                )
            } else {
                manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMs,
                    pendingIntent,
                )
            }
        }.onFailure {
            Log.w(TAG, "exact alarm unavailable; falling back", it)
            runCatching {
                manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMs,
                    pendingIntent,
                )
            }.onFailure { error -> Log.w(TAG, "schedule alarm failed", error) }
        }
    }

    private fun scheduleWork(context: Context, triggerAtMs: Long) {
        runCatching {
            val delayMs = maxOf(0L, triggerAtMs - System.currentTimeMillis())
            val request = OneTimeWorkRequest.Builder(AutoCleanupWorker::class.java)
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_DUE, ExistingWorkPolicy.REPLACE, request)
        }.onFailure { Log.w(TAG, "schedule worker failed", it) }
    }

    private fun cancel(context: Context) {
        runCatching {
            context.getSystemService(AlarmManager::class.java)
                ?.cancel(alarmPendingIntent(context))
        }.onFailure { Log.w(TAG, "cancel alarm failed", it) }
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_DUE)
        }.onFailure { Log.w(TAG, "cancel worker failed", it) }
    }

    private fun alarmPendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST,
            Intent(context, AutoCleanupAlarmReceiver::class.java)
                .setAction(ACTION_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
