package com.haoze.diting.log

import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object RuntimeEventLog {
    const val LEVEL_DEBUG = 0
    const val LEVEL_INFO = 1
    const val LEVEL_WARN = 2
    const val LEVEL_ERROR = 3
    const val LEVEL_FATAL = 4

    private const val TAG = "RuntimeEventLog"
    private const val DIR = "events"
    private const val MAIN_ACTIVE = "runtime-events.log"
    private const val MAIN_ARCHIVE = "runtime-events.1.log"
    private const val FILE_PREFIX = "runtime-events"
    private const val MAX_BYTES = 512L * 1024L
    private const val DEFAULT_DEDUP_MS = 5_000L
    private const val MAX_FIELDS = 24

    @Volatile
    private var fileNames: List<String>? = null

    private val lock = Any()
    private var appContext: Context? = null
    private var gate = 0L
    private var writer: FileWriter? = null
    private var writtenBytes = 0L
    private var sizeInitialized = false
    private var minLevelTag = LEVEL_INFO
    private var installed = false

    private val timeFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    }

    fun install(context: Context) {
        synchronized(lock) {
            if (installed) return
            appContext = context.applicationContext
            fileNames = null
            writtenBytes = 0
            sizeInitialized = false
            installed = true
        }
    }

    private fun names(): List<String> {
        fileNames?.let { return it }
        val tag = processTag()
        val resolved = if (tag == null) {
            listOf(MAIN_ARCHIVE, MAIN_ACTIVE)
        } else {
            listOf("$FILE_PREFIX-$tag.1.log", "$FILE_PREFIX-$tag.log")
        }
        fileNames = resolved
        return resolved
    }

    private fun activeName(): String = names().last()

    private fun archiveName(): String = names().first()

    private fun processTag(): String? {
        val context = appContext ?: return null
        val name = runCatching { android.app.Application.getProcessName() }.getOrNull()
            ?: return null
        if (name == context.packageName) return null
        return name.substringAfterLast(':')
            .filter { it.isLetterOrDigit() }
            .takeIf { it.isNotEmpty() }
    }

    fun minLevelTag(): Int = synchronized(lock) { minLevelTag }

    fun debug(module: String, event: String, vararg fields: Pair<String, String>) =
        log(LEVEL_DEBUG, module, event, fields)

    fun info(module: String, event: String, vararg fields: Pair<String, String>) =
        log(LEVEL_INFO, module, event, fields)

    fun warn(module: String, event: String, vararg fields: Pair<String, String>) =
        log(LEVEL_WARN, module, event, fields)

    fun error(module: String, event: String, vararg fields: Pair<String, String>) =
        log(LEVEL_ERROR, module, event, fields)

    fun fatal(module: String, event: String, vararg fields: Pair<String, String>) =
        log(LEVEL_FATAL, module, event, fields)

    fun log(
        levelTag: Int,
        module: String,
        event: String,
        fields: Array<out Pair<String, String>>,
    ) {
        if (!installed) return
        runCatching {
            synchronized(lock) {
                val now = System.currentTimeMillis()
                val handle = ensureGate()
                if (handle == 0L) {
                    appendLocked(formatFallback(levelTag, module, event, fields, now))
                    return
                }
                val answer = LogNative.runtimeEventLine(
                    handle = handle,
                    timeText = timeText(now),
                    levelTag = levelTag,
                    module = module,
                    code = event,
                    fields = fields.take(MAX_FIELDS).map { it.first to Redaction.redact(it.second) },
                    nowMs = now,
                )
                if (answer.wrote) appendLocked(answer.line)
            }
        }.onFailure { Log.w(TAG, "runtime event dropped", it) }
    }

    fun readRecent(limit: Int): String = synchronized(lock) {
        val lines = ArrayList<String>()
        runCatching {
            eventFiles(ensureDir()).forEach { lines.addAll(it.readLines()) }
        }
        lines.takeLast(limit.coerceAtLeast(1)).joinToString("\n")
    }

    fun files(context: Context): List<File> = synchronized(lock) {
        eventFiles(dir(context)).filter { it.length() > 0 }
    }

    private fun eventFiles(directory: File): List<File> =
        directory.listFiles { file -> file.isFile && file.name.startsWith(FILE_PREFIX) }
            ?.sortedBy { it.lastModified() }
            ?: emptyList()

    fun dir(context: Context): File = File(RuntimeLogStore.dir(context), DIR).apply { mkdirs() }

    fun clear(context: Context): Int = synchronized(lock) {
        runCatching { writer?.close() }
        writer = null
        writtenBytes = 0
        sizeInitialized = true
        var removed = 0
        for (file in eventFiles(dir(context))) {
            if (runCatching { file.delete() }.getOrDefault(false)) removed++
        }
        removed
    }

    fun environmentSnapshot(context: Context): String {
        val packageName = context.packageName
        val version = runCatching {
            val info = context.packageManager.getPackageInfo(packageName, 0)
            "${info.versionName} (${info.longVersionCode})"
        }.getOrDefault("?")
        return listOf(
            "采集时间: ${timeText(System.currentTimeMillis())}",
            "应用: $packageName",
            "版本: $version",
            "系统: Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            "机型: ${Build.MANUFACTURER} ${Build.MODEL}",
            "进程: pid=${Process.myPid()}",
            "事件级别: ${levelName(minLevelTag())}",
        ).joinToString("\n")
    }

    private fun ensureGate(): Long {
        if (gate == 0L) {
            runCatching { gate = LogNative.runtimeEventNew(minLevelTag, DEFAULT_DEDUP_MS) }
                .onFailure { Log.w(TAG, "runtime event kernel unavailable", it) }
        }
        return gate
    }

    private fun ensureDir(): File {
        val context = appContext ?: error("runtime event log is not installed")
        return dir(context)
    }

    private fun appendLocked(line: String) {
        val current = writer ?: openWriterLocked()
        current.append(line).append('\n')
        current.flush()
        writtenBytes += line.toByteArray(Charsets.UTF_8).size + 1
        if (writtenBytes >= MAX_BYTES) rotateLocked()
    }

    private fun openWriterLocked(): FileWriter {
        val active = File(ensureDir(), activeName())
        if (!sizeInitialized) {
            writtenBytes = runCatching { active.length() }.getOrDefault(0L)
            sizeInitialized = true
        }
        return FileWriter(active, true).also { writer = it }
    }

    private fun rotateLocked() {
        runCatching { writer?.close() }
        writer = null
        runCatching {
            val directory = ensureDir()
            val active = File(directory, activeName())
            val archive = File(directory, archiveName())
            if (archive.exists()) archive.delete()
            if (active.exists()) active.renameTo(archive)
            val reopened = FileWriter(File(directory, activeName()), true)
            writer = reopened
            writtenBytes = 0
            sizeInitialized = true
        }.onFailure { Log.w(TAG, "runtime event rotate failed", it) }
    }

    private fun formatFallback(
        levelTag: Int,
        module: String,
        event: String,
        fields: Array<out Pair<String, String>>,
        now: Long,
    ): String {
        val builder = StringBuilder()
        builder.append(timeText(now)).append(' ')
            .append(levelName(levelTag)).append(' ')
            .append(module.replace(' ', '_')).append(' ')
            .append(event.replace(' ', '_'))
        for ((key, value) in fields.take(MAX_FIELDS)) {
            val clean = Redaction.redact(value).replace('\n', ' ').replace('\r', ' ')
            builder.append(' ').append(key).append('=')
            if (clean.any { it.isWhitespace() || it == '=' || it == '"' }) {
                builder.append('"').append(clean.replace("\"", "\\\"")).append('"')
            } else {
                builder.append(clean)
            }
        }
        return builder.toString()
    }

    private fun timeText(now: Long): String = timeFormat.get()!!.format(Date(now))

    private fun levelName(tag: Int): String = when (tag) {
        LEVEL_DEBUG -> "DEBUG"
        LEVEL_INFO -> "INFO"
        LEVEL_WARN -> "WARN"
        LEVEL_ERROR -> "ERROR"
        LEVEL_FATAL -> "FATAL"
        else -> "INFO"
    }
}

internal object Redaction {
    private val bearer = Regex("(?i)\\b(Bearer)\\s+\\S+")
    private val userinfo = Regex("://[^/@\\s]+@")
    private val keyValue = Regex(
        "(?i)(?<![A-Za-z0-9_])" +
            "(token|access_token|refresh_token|password|passwd|pwd|secret|api_?key|" +
            "auth|authorization|subscribe|subscription|session|cookie|sig|signature)" +
            "=([^&;,\\s\"')\\]#]+)",
    )

    fun redact(input: String): String {
        if (input.isEmpty()) return input
        var out = bearer.replace(input) { match -> "${match.groupValues[1]} ***" }
        out = userinfo.replace(out, "://***@")
        out = keyValue.replace(out) { match -> "${match.groupValues[1]}=***" }
        return out
    }
}
