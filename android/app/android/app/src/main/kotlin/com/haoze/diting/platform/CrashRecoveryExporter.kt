package com.haoze.diting.platform

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 连续启动失败后，把崩溃日志与现有自动备份打成一个 ZIP 写入系统下载目录，
 * 方便用户在不进应用的情况下取走排查和恢复数据。
 */
internal object CrashRecoveryExporter {
    private const val TAG = "CrashRecoveryExporter"
    private const val MIME_ZIP = "application/zip"
    private const val BACKUP_DIR = "backups"

    fun export(context: Context): DownloadWrite? {
        val crashLogs = runCatching { AppStorageCleaner(context).readCrashLogs() }
            .getOrDefault("")
        val backups = runCatching { AutoBackupStore(context).backupFiles() }
            .getOrDefault(emptyList())
        if (crashLogs.isBlank() && backups.isEmpty()) return null

        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val name = "DITING-recovery-$stamp.zip"
        val entryCount = backups.size + if (crashLogs.isBlank()) 0 else 1
        val result = DownloadFolderWriter.writeStream(context, name, MIME_ZIP) { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("README.txt"))
                zip.write(readme(crashLogs, backups).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                if (crashLogs.isNotBlank()) {
                    zip.putNextEntry(ZipEntry("crash-logs.txt"))
                    zip.write(crashLogs.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
                for (file in backups) {
                    zip.putNextEntry(ZipEntry("$BACKUP_DIR/${file.name}"))
                    file.inputStream().use { input -> input.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        if (!result.saved) {
            Log.w(TAG, "recovery export failed: ${result.error}")
            return result
        }
        CrashGuard.recordExportNotice(context, result.path, entryCount)
        return result
    }

    private fun readme(crashLogs: String, backups: List<File>): String {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        return buildString {
            appendLine("DITING 崩溃恢复包")
            appendLine("导出时间: $time")
            appendLine("崩溃日志: ${if (crashLogs.isBlank()) "无" else "crash-logs.txt"}")
            appendLine("自动备份: ${backups.size} 份（backups/ 目录）")
            appendLine()
            appendLine("说明: 应用连续三次未能正常启动后自动生成。")
            appendLine("可在「备份与迁移 → 导入应用配置」中选择 backups/ 内的 JSON 恢复数据。")
        }
    }
}
