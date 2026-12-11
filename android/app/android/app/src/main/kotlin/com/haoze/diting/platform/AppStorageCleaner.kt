package com.haoze.diting.platform

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal class AppStorageCleaner(private val context: Context) {

    companion object {
        private const val CRASH_DIR = "crash"
        private const val LEGACY_CRASH_DIR = "crash_logs"

        private const val CRASH_PREFS = "diting_crash_state"

        private val CRASH_STATE_KEYS = arrayOf(
            "consecutive_crash_count",
            "has_manually_exported",
            "pending_auto_export_notice",
            "pending_auto_export_count",
            "pending_auto_export_at",
            "startup_attempts",
            "last_recorded_native_exit_time",
        )

        private const val BACKGROUND_CACHE_FILE = "custom_background_cached.png"
        private const val BACKGROUND_CACHE_TMP = "custom_background_cached.tmp"
        private const val BACKGROUND_MARKER_FILE = "custom_background_uri.txt"
        private const val BACKGROUND_CACHE_DIR = "background"
        private const val WALLPAPER_DIR = "wallpaper"

        private const val UPDATE_DIR = "app-update"
    }

    private fun crashDir(): File = File(context.filesDir, CRASH_DIR).apply { mkdirs() }

    fun crashLogCount(): Int = crashFiles().size

    fun readCrashLogs(): String {
        val files = crashFiles()
        if (files.isEmpty()) return ""
        val header = buildString {
            append("=".repeat(80)).append('\n')
            append("                 DITING CRASH LOGS EXPORT (${files.size} REPORT(S))\n")
            append("                 Exported: ").append(timestamp()).append('\n')
            append("=".repeat(80)).append("\n\n")
        }
        val body = files.joinToString("\n\n") { file ->
            buildString {
                append("---- ").append(file.name).append(" ----\n")
                append(runCatching { file.readText() }.getOrDefault("(无法读取该文件)"))
            }
        }
        return header + body
    }

    private fun crashFiles(): List<File> = buildList {
        for (dir in arrayOf(crashDir(), File(context.filesDir, LEGACY_CRASH_DIR))) {
            if (!dir.exists()) continue
            dir.listFiles()?.forEach { if (it.isFile) add(it) }
        }
    }.sortedByDescending { it.lastModified() }

    private fun timestamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

    fun clearCrashLogs(): Int {
        var removed = 0
        removed += deleteContents(crashDir())
        removed += deleteContents(File(context.filesDir, LEGACY_CRASH_DIR))
        runCatching {
            val prefs = context.getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            CRASH_STATE_KEYS.forEach { editor.remove(it) }
            editor.apply()
        }
        return removed
    }

    fun clearUpdateCache(includeTemp: Boolean): Int {
        var removed = deleteContents(File(context.filesDir, UPDATE_DIR))
        if (includeTemp) {
            removed += deleteContents(context.cacheDir)
            removed += deleteContents(context.externalCacheDir)
        }
        return removed
    }

    fun clearCustomBackgroundCache(): Int {
        val root = context.filesDir
        var removed = 0
        val names = arrayOf(
            BACKGROUND_CACHE_FILE,
            BACKGROUND_CACHE_TMP,
            BACKGROUND_MARKER_FILE,
        )
        for (name in names) {
            val file = File(root, name)
            if (file.exists() && file.delete()) removed++
        }
        removed += deleteContents(File(root, BACKGROUND_CACHE_DIR))
        removed += deleteContents(File(root, WALLPAPER_DIR))
        return removed
    }

    private fun deleteContents(dir: File?): Int {
        if (dir == null || !dir.exists()) return 0
        var removed = 0
        dir.listFiles()?.forEach { file ->
            val ok = runCatching {
                if (file.isDirectory) file.deleteRecursively() else file.delete()
            }.getOrDefault(false)
            if (ok) removed++
        }
        return removed
    }
}
