package com.haoze.diting.platform

import android.content.Context
import android.content.SharedPreferences
import android.util.Log

/**
 * 启动失败计数与崩溃恢复包触发。
 *
 * 语义：每次进入主界面记一次启动尝试，首帧渲染完成后由 Dart 侧调用
 * [markHealthy] 清零。因此计数代表“最近连续多少次启动没有走到首帧”。
 * 第三次失败由崩溃处理器立即导出；若进程直接被杀，则第四次启动时补导出。
 */
internal object CrashGuard {
    private const val TAG = "CrashGuard"
    private const val PREFS = "diting_crash_state"
    private const val KEY_ATTEMPTS = "startup_attempts"
    private const val KEY_NOTICE_PATH = "pending_auto_export_notice"
    private const val KEY_NOTICE_COUNT = "pending_auto_export_count"
    private const val KEY_NOTICE_AT = "pending_auto_export_at"
    private const val THRESHOLD = 3

    @Volatile
    private var recordedThisProcess = false

    @Synchronized
    fun recordLaunch(context: Context): Int {
        val prefs = prefs(context)
        if (recordedThisProcess) return prefs.getInt(KEY_ATTEMPTS, 0)
        recordedThisProcess = true
        val attempts = prefs.getInt(KEY_ATTEMPTS, 0) + 1
        // 启动计数必须落盘：若本次启动立刻崩溃，apply 的异步写可能来不及完成。
        prefs.edit().putInt(KEY_ATTEMPTS, attempts).commit()
        return attempts
    }

    fun markHealthy(context: Context) {
        prefs(context).edit().putInt(KEY_ATTEMPTS, 0).commit()
    }

    fun attempts(context: Context): Int = prefs(context).getInt(KEY_ATTEMPTS, 0)

    /** 进程第四次及以后启动时补导出：可能上一轮崩溃处理器没来得及写完。 */
    fun exportOnLaunchIfNeeded(context: Context, attempts: Int) {
        if (attempts <= THRESHOLD) return
        val result = runCatching { CrashRecoveryExporter.export(context) }
            .onFailure { Log.w(TAG, "startup recovery export failed", it) }
            .getOrNull()
        if (result?.saved == true) reset(context)
    }

    /** 崩溃处理器中调用，第三次连续失败时立即尝试导出。 */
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
