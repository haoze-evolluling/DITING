package com.haoze.diting.troubleshooting

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Process
import android.util.Log
import androidx.core.content.FileProvider
import com.haoze.diting.core.rule.RuleDataset
import com.haoze.diting.log.AppDatabase
import com.haoze.diting.log.DbWriteHealth
import com.haoze.diting.log.RuntimeEventLog
import com.haoze.diting.log.RuntimeLogService
import com.haoze.diting.log.RuntimeLogStore
import com.haoze.diting.log.TroubleshootingLogStore
import com.haoze.diting.platform.AppStorageCleaner
import com.haoze.diting.platform.DownloadFolderWriter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class RuntimeEvent(
    val raw: String,
    val timeText: String,
    val levelTag: Int,
    val levelName: String,
    val module: String,
    val code: String,
    val detail: String,
) {
    val isWarnOrAbove: Boolean get() = levelTag >= 2
    val isError: Boolean get() = levelTag >= 3
    val elapsedMs: Int? get() = Regex("(?:^|\\s)ms=(\\d+)").find(detail)?.groupValues?.get(1)?.toIntOrNull()

    companion object {
        private val linePattern = Regex("^(\\S+)\\s+(\\S+)\\s+(\\S+)\\s+(\\S+)\\s+(\\S+)(?:\\s+([\\s\\S]*))?$")

        fun parse(line: String): RuntimeEvent? {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return null
            val match = linePattern.matchEntire(trimmed) ?: return null
            val levelName = match.groupValues[3].uppercase()
            val levelTag = when (levelName) {
                "DEBUG" -> 0
                "WARN" -> 2
                "ERROR" -> 3
                "FATAL" -> 4
                else -> 1
            }
            return RuntimeEvent(
                raw = trimmed,
                timeText = "${match.groupValues[1]} ${match.groupValues[2]}",
                levelTag = levelTag,
                levelName = levelName,
                module = match.groupValues[4],
                code = match.groupValues[5],
                detail = match.groupValues[6],
            )
        }

        fun parseAll(text: String): List<RuntimeEvent> =
            text.split('\n').mapNotNull { parse(it) }
    }
}

internal class RuntimeEventSummary(private val events: List<RuntimeEvent>) {
    val count: Int get() = events.size
    val warnOrAbove: Int get() = events.count { it.isWarnOrAbove }
    val errors: Int get() = events.count { it.isError }
    val crashes: Int get() = events.count { it.module == "crash" }
    val hasCrashLoop: Boolean get() = crashes >= 3
    val hasSlowStartup: Boolean get() = events.any { it.module == "startup" && (it.elapsedMs ?: 0) > 1500 }
    val anomalyCount: Int get() = errors + (if (hasSlowStartup) 1 else 0) + (if (hasCrashLoop) 1 else 0)
    val hasAnomaly: Boolean get() = anomalyCount > 0
}

internal enum class IssueLevelFilter { ALL, WARN_PLUS, ERROR_ONLY }

private val errorCodeInEvent = Regex("(?:^|\\s)errorCode=([A-Z]{2}\\d{2})(?:\\s|$)")

internal fun filterIssueEvents(
    events: List<RuntimeEvent>,
    level: IssueLevelFilter,
    module: String?,
): List<RuntimeEvent> = events.filter { event ->
    when (level) {
        IssueLevelFilter.WARN_PLUS -> if (!event.isWarnOrAbove) return@filter false
        IssueLevelFilter.ERROR_ONLY -> if (!event.isError) return@filter false
        IssueLevelFilter.ALL -> Unit
    }
    if (module != null && event.module != module) return@filter false
    true
}

internal fun issueErrorDefinition(event: RuntimeEvent): ErrorCodeEntry? {
    ErrorCatalog.find(event.code)?.let { return it }
    val code = errorCodeInEvent.find(event.detail)?.groupValues?.get(1) ?: return null
    return ErrorCatalog.find(code)
}

internal fun errorRecordsFromEvents(events: List<RuntimeEvent>): List<Pair<String, String>> {
    val records = ArrayList<Pair<String, String>>()
    for (event in events) {
        val code = if (event.code == "error" && event.module == "error_code") {
            errorCodeInEvent.find(event.detail)?.groupValues?.get(1)
        } else {
            event.code
        }
        if (code == null || ErrorCatalog.find(code) == null) continue
        records.add(code to event.module)
    }
    return records.reversed()
}

internal data class RuntimeLogStatus(
    val capturing: Boolean = false,
    val fileCount: Int = 0,
    val sizeBytes: Long = 0,
    val detailed: Boolean = false,
    val eventFiles: Int = 0,
    val eventBytes: Long = 0,
) {
    val hasLogs: Boolean get() = fileCount > 0 || eventFiles > 0
    val sizeLabel: String get() = formatLogSize(sizeBytes)
}

internal data class TroubleshootLogEntry(
    val kind: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
) {
    val isRuntime: Boolean get() = kind == "runtime"
    val sizeLabel: String get() = formatLogSize(sizeBytes)
    val timeLabel: String get() = formatLogTimestamp(Date(modifiedMs))
}

internal data class TroubleshootDownloadResult(
    val saved: Int = 0,
    val failed: Int = 0,
    val path: String? = null,
) {
    val ok: Boolean get() = saved > 0
}

internal data class TroubleshootClearResult(val runtime: Int = 0, val crash: Int = 0) {
    val total: Int get() = runtime + crash
}

internal data class DbHealthSnapshot(
    val droppedRows: Int = 0,
    val droppedByReason: Map<String, Int> = emptyMap(),
    val lastDrop: String = "",
    val openFailures: Int = 0,
    val lastCause: String = "",
    val probeOk: Boolean = false,
    val probeAbsent: Boolean = false,
    val probeJournalMode: String = "",
    val probeBusyTimeoutMs: Int = -1,
    val probeCause: String = "",
) {
    val healthy: Boolean
        get() = droppedRows == 0 && openFailures == 0 && (probeOk || probeAbsent || probeCause.isEmpty())
}

internal fun formatLogTimestamp(time: Date): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(time)

internal fun formatLogSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    return String.format(Locale.US, "%.2f MB", kb / 1024.0)
}

internal object TroubleshootingNative {
    private const val PREFS = "diting_runtime_log"
    private const val KEY_DETAILED = "detailed"
    private const val SHARE_DIR = "troubleshooting-share"
    private const val MIME_TEXT = "text/plain"

    private fun detailedMode(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DETAILED, false)

    private fun setDetailedMode(context: Context, detailed: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_DETAILED, detailed).apply()
    }

    fun runtimeStatus(context: Context): RuntimeLogStatus = runCatching {
        val capturing = RuntimeLogStore.isCapturing(context)
        val detailed = detailedMode(context)
        if (capturing) RuntimeLogService.start(context, Process.myPid(), detailed)
        val events = RuntimeEventLog.files(context)
        RuntimeLogStatus(
            capturing = capturing,
            fileCount = RuntimeLogStore.files(context).size,
            sizeBytes = RuntimeLogStore.sizeBytes(context),
            detailed = detailed,
            eventFiles = events.size,
            eventBytes = events.sumOf { it.length() },
        )
    }.getOrElse { RuntimeLogStatus() }

    fun startRuntimeLog(context: Context, detailed: Boolean): Boolean {
        setDetailedMode(context, detailed)
        RuntimeLogService.start(context, Process.myPid(), detailed)
        return RuntimeLogStore.isCapturing(context)
    }

    fun stopRuntimeLog(context: Context) {
        RuntimeLogService.stop(context)
    }

    fun setRuntimeLogMode(context: Context, detailed: Boolean): RuntimeLogStatus {
        setDetailedMode(context, detailed)
        if (RuntimeLogStore.isCapturing(context)) {
            RuntimeLogService.start(context, Process.myPid(), detailed)
        }
        return runtimeStatus(context)
    }

    fun readEvents(limit: Int = 500): List<RuntimeEvent> =
        RuntimeEvent.parseAll(RuntimeEventLog.readRecent(limit))

    fun listLogs(context: Context): List<TroubleshootLogEntry> =
        TroubleshootingLogStore.list(context).map { entry ->
            TroubleshootLogEntry(
                kind = entry.kind,
                name = entry.name,
                sizeBytes = entry.file.length(),
                modifiedMs = entry.file.lastModified(),
            )
        }

    fun readLog(context: Context, kind: String, name: String): Pair<String?, Boolean> =
        TroubleshootingLogStore.read(context, kind, name)

    fun deleteLog(context: Context, kind: String, name: String): Boolean =
        TroubleshootingLogStore.delete(context, kind, name)

    fun shareLog(context: Context, kind: String, name: String): Boolean {
        val file = TroubleshootingLogStore.resolve(context, kind, name) ?: return false
        return shareFiles(context, listOf(file), "DITING")
    }

    fun shareAllLogs(context: Context): Boolean = runCatching {
        val runtime = RuntimeLogStore.read(context)
        val crash = AppStorageCleaner(context).readCrashLogs()
        val dir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val files = mutableListOf<File>()
        if (runtime.isNotBlank()) {
            files += File(dir, "DITING-runtime-logs-$stamp.txt").apply { writeText(runtime) }
        }
        if (crash.isNotBlank()) {
            files += File(dir, "DITING-crash-logs-$stamp.txt").apply { writeText(crash) }
        }
        if (files.isEmpty()) return false
        shareFiles(context, files, "DITING")
    }.getOrDefault(false)

    fun downloadLog(context: Context, kind: String, name: String): TroubleshootDownloadResult {
        val file = TroubleshootingLogStore.resolve(context, kind, name)
            ?: return TroubleshootDownloadResult()
        val bytes = runCatching { file.readBytes() }.getOrNull()
            ?: return TroubleshootDownloadResult()
        val write = DownloadFolderWriter.write(context, file.name, MIME_TEXT, bytes)
        return TroubleshootDownloadResult(
            saved = if (write.saved) 1 else 0,
            failed = if (write.saved) 0 else 1,
            path = write.path,
        )
    }

    fun downloadAllLogs(context: Context): TroubleshootDownloadResult {
        var saved = 0
        var failed = 0
        TroubleshootingLogStore.list(context).forEach { entry ->
            val bytes = runCatching { entry.file.readBytes() }.getOrNull()
            val write = if (bytes == null) {
                com.haoze.diting.platform.DownloadWrite.failed()
            } else {
                DownloadFolderWriter.write(context, entry.name, MIME_TEXT, bytes)
            }
            if (write.saved) saved++ else failed++
        }
        return TroubleshootDownloadResult(saved = saved, failed = failed)
    }

    fun clearAllLogs(context: Context): TroubleshootClearResult {
        val runtime = RuntimeLogStore.clear(context)
        val crash = AppStorageCleaner(context).clearCrashLogs()
        return TroubleshootClearResult(runtime = runtime, crash = crash)
    }

    fun shareText(context: Context, text: String, name: String): Boolean = runCatching {
        val dir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
        val file = File(dir, name).apply { writeText(text) }
        shareFiles(context, listOf(file), "DITING")
    }.onFailure {
        Log.w("TroubleshootingNative", "share text failed", it)
    }.getOrDefault(false)

    fun shareFiles(context: Context, files: List<File>, title: String): Boolean = runCatching {
        val uris = files.map {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it)
        }
        val clip = ClipData.newRawUri(title, uris.first())
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = MIME_TEXT
                putExtra(Intent.EXTRA_STREAM, uris.single())
                clipData = clip
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = MIME_TEXT
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                clipData = clip
            }
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
        true
    }.onFailure {
        Log.w("TroubleshootingNative", "share files failed", it)
    }.getOrDefault(false)

    fun dbHealth(context: Context): DbHealthSnapshot = runCatching {
        val database = RuleDataset.active(context).logsDatabase()
        val health = DbWriteHealth.snapshot()
        val probe = runCatching { AppDatabase.probe(context, database) }.getOrElse { error ->
            mapOf(
                "probeDatabase" to database,
                "probeOk" to false,
                "probeCause" to "${error.javaClass.simpleName}: ${error.message}",
            )
        }
        val dropped = (health["droppedByReason"] as? Map<*, *>).orEmpty()
            .entries
            .mapNotNull { entry ->
                val key = entry.key as? String ?: return@mapNotNull null
                val value = (entry.value as? Number)?.toInt() ?: return@mapNotNull null
                key to value
            }
            .toMap()
        DbHealthSnapshot(
            droppedRows = (health["droppedRows"] as? Number)?.toInt() ?: 0,
            droppedByReason = dropped,
            lastDrop = health["lastDrop"] as? String ?: "",
            openFailures = (health["openFailures"] as? Number)?.toInt() ?: 0,
            lastCause = health["lastCause"] as? String ?: "",
            probeOk = probe["probeOk"] as? Boolean ?: false,
            probeAbsent = probe["probeAbsent"] as? Boolean ?: false,
            probeJournalMode = probe["probeJournalMode"] as? String ?: "",
            probeBusyTimeoutMs = (probe["probeBusyTimeoutMs"] as? Number)?.toInt() ?: -1,
            probeCause = probe["probeCause"] as? String ?: "",
        )
    }.getOrElse { DbHealthSnapshot() }
}
