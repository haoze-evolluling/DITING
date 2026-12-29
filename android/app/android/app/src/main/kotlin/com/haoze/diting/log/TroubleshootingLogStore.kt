package com.haoze.diting.log

import android.content.Context
import java.io.File

internal data class TroubleshootLogFile(
    val kind: String,
    val name: String,
    val file: File,
)

internal object TroubleshootingLogStore {
    const val KIND_RUNTIME = "runtime"
    const val KIND_CRASH = "crash"

    private const val MAX_READ_CHARS = 200_000

    private const val CRASH_DIR = "crash"
    private const val LEGACY_CRASH_DIR = "crash_logs"

    fun list(context: Context): List<TroubleshootLogFile> {
        val runtime = (RuntimeLogStore.files(context) + RuntimeEventLog.files(context)).map {
            TroubleshootLogFile(KIND_RUNTIME, it.name, it)
        }
        val crash = crashDirs(context).flatMap { dir ->
            dir.listFiles().orEmpty()
                .filter { it.isFile }
                .map { TroubleshootLogFile(KIND_CRASH, it.name, it) }
        }
        return (runtime + crash).sortedByDescending { it.file.lastModified() }
    }

    fun read(context: Context, kind: String, name: String): Pair<String?, Boolean> {
        val file = resolve(context, kind, name) ?: return null to false
        return runCatching {
            file.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(MAX_READ_CHARS + 1)
                var total = 0
                while (total < buffer.size) {
                    val read = reader.read(buffer, total, buffer.size - total)
                    if (read < 0) break
                    total += read
                }
                val truncated = total > MAX_READ_CHARS
                String(buffer, 0, minOf(total, MAX_READ_CHARS)) to truncated
            }
        }.getOrNull() ?: (null to false)
    }

    fun delete(context: Context, kind: String, name: String): Boolean =
        resolve(context, kind, name)
            ?.let { runCatching { it.delete() }.getOrDefault(false) }
            ?: false

    fun resolve(context: Context, kind: String, name: String): File? {
        if (name.isBlank() || name == "." || name == ".." ||
            name.contains('/') || name.contains('\\')
        ) {
            return null
        }
        val dirs = when (kind) {
            KIND_RUNTIME -> listOf(RuntimeLogStore.dir(context), RuntimeEventLog.dir(context))
            KIND_CRASH -> crashDirs(context)
            else -> return null
        }
        return dirs.map { File(it, name) }.firstOrNull { it.isFile }
    }

    private fun crashDirs(context: Context): List<File> = listOf(
        File(context.filesDir, CRASH_DIR),
        File(context.filesDir, LEGACY_CRASH_DIR),
    )
}
