package com.haoze.diting.platform

import android.content.Context
import android.content.SharedPreferences
import android.util.Log

internal object CrashGuard {
    private const val TAG = "CrashGuard"
    private const val PREFS = "diting_crash_state"
    private const val KEY_ATTEMPTS = "startup_attempts"
    private const val KEY_NOTICE_PATH = "pending_auto_export_notice"
    private const val KEY_NOTICE_COUNT = "pending_auto_export_count"
    private const val KEY_NOTICE_AT = "pending_auto_export_at"
    private const val THRESHOLD = 3
    private const val LAUNCH_WAIT_MS = 5_000L

    @Volatile
    private var recordedThisProcess = false

    @Volatile
    private var launchRecorder: Thread? = null

    fun recordLaunchAsync(context: Context) {
        val app = context.applicationContext
        synchronized(this) {
            if (launchRecorder != null) return
            val worker = Thread({
                val attempts = recordLaunch(app)
                if (attempts > THRESHOLD) {
                    Thread(
                        { exportOnLaunchIfNeeded(app, attempts) },
                        "diting-crash-export",
                    ).apply { isDaemon = true }.start()
                }
            }, "diting-crash-recovery").apply { isDaemon = true }
            launchRecorder = worker
            worker.start()
        }
    }

    @Synchronized
    fun recordLaunch(context: Context): Int {
        val prefs = prefs(context)
        if (recordedThisProcess) return prefs.getInt(KEY_ATTEMPTS, 0)
        recordedThisProcess = true
        val attempts = prefs.getInt(KEY_ATTEMPTS, 0) + 1
        prefs.edit().putInt(KEY_ATTEMPTS, attempts).commit()
        return attempts
    }

    fun markHealthy(context: Context) {
        awaitLaunchRecorded()
        prefs(context).edit().putInt(KEY_ATTEMPTS, 0).commit()
    }

    private fun awaitLaunchRecorded() {
        val worker = launchRecorder ?: return
        if (Thread.currentThread() === worker) return
        runCatching { worker.join(LAUNCH_WAIT_MS) }
    }

    fun attempts(context: Context): Int = prefs(context).getInt(KEY_ATTEMPTS, 0)

    fun exportOnLaunchIfNeeded(context: Context, attempts: Int) {
        if (attempts <= THRESHOLD) return
        val result = runCatching { CrashRecoveryExporter.export(context) }
            .onFailure { Log.w(TAG, "startup recovery export failed", it) }
            .getOrNull()
        if (result?.saved == true) reset(context)
    }

    fun exportFromCrashHandler(context: Context) {
        if (attempts(context) < THRESHOLD) return
        val result = runCatching { CrashRecoveryExporter.export(context) }
            .onFailure { Log.w(TAG, "crash recovery export failed", it) }
            .getOrNull()
        if (result?.saved == true) reset(context)
    }

    fun recordExportNotice(context: Context, path: String?, count: Int) {
        if (path.isNullOrBlank()) return
        prefs(context).edit()
            .putString(KEY_NOTICE_PATH, path)
            .putInt(KEY_NOTICE_COUNT, count)
            .putLong(KEY_NOTICE_AT, System.currentTimeMillis())
            .commit()
    }

    fun consumeNotice(context: Context): Map<String, Any?>? {
        val prefs = prefs(context)
        val path = prefs.getString(KEY_NOTICE_PATH, null)
        if (path.isNullOrBlank()) return null
        val notice = mapOf<String, Any?>(
            "path" to path,
            "fileCount" to prefs.getInt(KEY_NOTICE_COUNT, 0),
            "exportedAtMs" to prefs.getLong(KEY_NOTICE_AT, 0L),
        )
        prefs.edit()
            .remove(KEY_NOTICE_PATH)
            .remove(KEY_NOTICE_COUNT)
            .remove(KEY_NOTICE_AT)
            .commit()
        return notice
    }

    private fun reset(context: Context) {
        prefs(context).edit().putInt(KEY_ATTEMPTS, 0).commit()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
