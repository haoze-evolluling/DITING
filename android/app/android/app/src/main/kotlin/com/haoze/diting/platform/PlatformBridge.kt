package com.haoze.diting.platform

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.io.File
import java.io.OutputStream

class PlatformBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/platform"

        private const val REQUEST_EXPORT_DOCUMENT = 0x5701
        private const val REQUEST_IMPORT_DOCUMENT = 0x5702

        private const val REQUEST_PICK_TEXT_FILE = 0x5703

        private const val REQUEST_PICK_FONT_FILE = 0x5704

        private const val REQUEST_IGNORE_BATTERY = 0x5706

        private const val EXPORT_DIR = "exports"

        private const val HIDE_FROM_RECENTS_KEY = "hide_from_recents_enabled"

        private const val UI_PREFS = "dns_vpn_prefs"

        private val workers = singleThreadExecutor("diting-platform-worker")
    }

    private val context: Context get() = activity

    private val storage = AppStorageCleaner(activity)

    private val ruleCache = RuleFileCache(activity)

    private val wifi = WifiSsidReader(activity)

    private val fontStore = FontFileStore(activity)

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    fun reapplyRecentsPrivacy() {
        runCatching {
            val hide = context
                .getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
                .getBoolean(HIDE_FROM_RECENTS_KEY, false)
            applyRecentsPrivacyInternal(hide)
        }
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "applyRecentsPrivacy" -> applyRecentsPrivacy(call, result)
            "isIgnoringBatteryOptimizations" -> result.success(isIgnoringBatteryOptimizations())
            "requestIgnoreBatteryOptimizations" -> requestIgnoreBatteryOptimizations(result)
            "crashLogCount" -> workers.execute {
                ChannelResults.success(result, runCatching { storage.crashLogCount() }.getOrDefault(0))
            }
            "readCrashLogs" -> workers.execute {
                ChannelResults.success(result, runCatching { storage.readCrashLogs() }.getOrDefault(""))
            }
            "clearCrashLogs" -> workers.execute {
                ChannelResults.success(result, runCatching { storage.clearCrashLogs() }.getOrDefault(0))
            }
            "exportText" -> exportText(call, result)
            "memoryInfo" -> workers.execute {
                ChannelResults.ship(
                    result,
                    runCatching { MemoryReporter.snapshot(context) },
                    "memory_info_failed",
                )
            }
            "currentSsid" -> workers.execute {
                ChannelResults.success(result, runCatching { wifi.currentSsid() }.getOrNull())
            }
            "clearUpdateCache" -> {
                val includeTemp = call.argument<Boolean>("includeTemp") ?: true
                workers.execute {
                    ChannelResults.success(
                        result,
                        runCatching { storage.clearUpdateCache(includeTemp) }.getOrDefault(0),
                    )
                }
            }
            "clearCustomBackgroundCache" -> workers.execute {
                ChannelResults.success(
                    result,
                    runCatching { storage.clearCustomBackgroundCache() }.getOrDefault(0),
                )
            }
            "beginExportDocument" -> beginExportDocument(call, result)
            "appendExportChunk" -> appendExportChunk(call, result)
            "endExportDocument" -> endExportDocument(call, result)
            "abortExportDocument" -> abortExportDocument(result)
            "importDocument" -> importDocument(result)
            "pickPersistableTextFile" -> pickPersistableTextFile(result)
            "pickFontFile" -> pickFontFile(result)
            "deleteFontFile" -> deleteFontFile(call, result)
            "readPersistedText" -> readPersistedText(call, result)
            "releasePersistedText" -> releasePersistedText(call, result)
            else -> result.notImplemented()
        }
    }

    private fun startPicker(result: MethodChannel.Result, requestCode: Int, intent: Intent) {
        if (pendingPicks.containsKey(requestCode)) {
            ChannelResults.error(result, "picker_busy", "另一个文件选择器仍在打开")
            return
        }
        pendingPicks[requestCode] = result
        runCatching { activity.startActivityForResult(intent, requestCode) }
            .onFailure {
                pendingPicks.remove(requestCode)
                ChannelResults.error(result, "picker_failed", it)
            }
    }

    private fun finishPick(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
        cancel: Map<String, Any?>,
        onError: (Throwable) -> Map<String, Any?>,
        transform: (Uri) -> Map<String, Any?>,
    ): Boolean {
        val pending = pendingPicks.remove(requestCode) ?: return false
        val uri = data?.data
        if (resultCode != Activity.RESULT_OK || uri == null) {
            pending.success(cancel)
            return true
        }
        pending.success(runCatching { transform(uri) }.getOrElse(onError))
        return true
    }

    private fun finishPickAsync(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
        cancel: Map<String, Any?>,
        onError: (Throwable) -> Map<String, Any?>,
        transform: (Uri) -> Map<String, Any?>,
    ): Boolean {
        val pending = pendingPicks.remove(requestCode) ?: return false
        val uri = data?.data
        if (resultCode != Activity.RESULT_OK || uri == null) {
            pending.success(cancel)
            return true
        }
        workers.execute {
            ChannelResults.success(
                pending,
                runCatching { transform(uri) }.getOrElse(onError),
            )
        }
        return true
    }

    private fun beginExportDocument(call: MethodCall, result: MethodChannel.Result) {
        val suggested = call.argument<String>("name")?.takeIf { it.isNotBlank() }
            ?: "diting-backup.json"
        val mimeType = call.argument<String>("mimeType")?.takeIf { it.isNotBlank() }
            ?: "application/json"
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeType
            putExtra(Intent.EXTRA_TITLE, suggested)
        }
        startPicker(result, REQUEST_EXPORT_DOCUMENT, intent)
    }

    private fun appendExportChunk(call: MethodCall, result: MethodChannel.Result) {
        val handle = call.argument<Int>("handle")
        val chunk = call.argument<String>("chunk").orEmpty()
        workers.execute {
            val session = synchronized(exportLock) { exportSession }
            if (session == null || handle != session.handle) {
                ChannelResults.error(result, "export_closed", "导出文件已关闭")
                return@execute
            }
            try {
                session.stream.write(chunk.toByteArray(Charsets.UTF_8))
                session.stream.flush()
                ChannelResults.success(result, true)
            } catch (error: Throwable) {
                closeExportSession(delete = true)
                ChannelResults.error(result, "export_failed", error.message ?: "写入失败")
            }
        }
    }

    private fun endExportDocument(call: MethodCall, result: MethodChannel.Result) {
        val handle = call.argument<Int>("handle")
        workers.execute {
            val session = synchronized(exportLock) {
                val current = exportSession
                if (current != null && handle == current.handle) {
                    exportSession = null
                    current
                } else {
                    null
                }
            }
            if (session == null) {
                ChannelResults.error(result, "export_closed", "导出文件已关闭")
                return@execute
            }
            ChannelResults.success(
                result,
                runCatching {
                    session.stream.flush()
                    session.stream.close()
                    mapOf(
                        "saved" to true,
                        "name" to (displayNameOf(session.uri) ?: session.uri.lastPathSegment ?: ""),
                        "cancelled" to false,
                    )
                }.getOrElse { error ->
                    mapOf(
                        "saved" to false,
                        "name" to null,
                        "cancelled" to false,
                        "error" to error.reason(),
                    )
                },
            )
        }
    }

    private fun abortExportDocument(result: MethodChannel.Result) {
        workers.execute {
            closeExportSession(delete = true)
            ChannelResults.success(result, true)
        }
    }

    private fun closeExportSession(delete: Boolean) {
        val session = synchronized(exportLock) {
            val current = exportSession ?: return
            exportSession = null
            current
        }
        runCatching { session.stream.close() }
        if (delete) runCatching { activity.contentResolver.delete(session.uri, null, null) }
    }

    private fun importDocument(result: MethodChannel.Result) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startPicker(result, REQUEST_IMPORT_DOCUMENT, intent)
    }

    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean =
        when (requestCode) {
            REQUEST_PICK_TEXT_FILE -> finishPickTextFile(resultCode, data)
            REQUEST_PICK_FONT_FILE -> finishPickFontFile(resultCode, data)
            REQUEST_EXPORT_DOCUMENT -> finishExportDocument(resultCode, data)
            REQUEST_IMPORT_DOCUMENT -> finishImportDocument(resultCode, data)
            REQUEST_IGNORE_BATTERY -> finishIgnoreBatteryOptimizations()
            else -> false
        }

    private fun finishExportDocument(resultCode: Int, data: Intent?): Boolean =
        finishPick(
            REQUEST_EXPORT_DOCUMENT,
            resultCode,
            data,
            cancel = mapOf("saved" to false, "name" to null, "cancelled" to true),
            onError = {
                mapOf("saved" to false, "name" to null, "cancelled" to false, "error" to it.reason())
            },
        ) { uri ->
            val stream = activity.contentResolver.openOutputStream(uri, "wt")
                ?: error("无法打开导出文件")
            closeExportSession(delete = false)
            synchronized(exportLock) {
                exportHandle += 1
                exportSession = ExportSession(exportHandle, uri, stream)
                mapOf(
                    "saved" to true,
                    "name" to (displayNameOf(uri) ?: uri.lastPathSegment ?: ""),
                    "cancelled" to false,
                    "handle" to exportHandle,
                )
            }
        }

    private fun finishImportDocument(resultCode: Int, data: Intent?): Boolean =
        finishPickAsync(
            REQUEST_IMPORT_DOCUMENT,
            resultCode,
            data,
            cancel = mapOf("saved" to false, "name" to null, "cancelled" to true),
            onError = {
                mapOf("saved" to false, "name" to null, "cancelled" to false, "error" to it.reason())
            },
        ) { uri ->
            val text = activity.contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            } ?: error("无法读取该文件")
            mapOf(
                "text" to text,
                "name" to (displayNameOf(uri) ?: uri.lastPathSegment ?: ""),
                "cancelled" to false,
            )
        }

    private fun pickPersistableTextFile(result: MethodChannel.Result) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/*"
        }
        startPicker(result, REQUEST_PICK_TEXT_FILE, intent)
    }

    private fun finishPickTextFile(resultCode: Int, data: Intent?): Boolean =
        finishPickAsync(
            REQUEST_PICK_TEXT_FILE,
            resultCode,
            data,
            cancel = mapOf("cancelled" to true),
            onError = { mapOf("cancelled" to false, "error" to it.reason()) },
        ) { uri ->
            val granted = runCatching {
                activity.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }.isSuccess
            val text = readUriText(uri) ?: error("无法读取该文件")
            if (!granted) ruleCache.write(uri, text)
            mapOf(
                "uri" to uri.toString(),
                "name" to (displayNameOf(uri) ?: uri.lastPathSegment ?: ""),
                "text" to text,
                "persisted" to granted,
                "cancelled" to false,
            )
        }

    private fun pickFontFile(result: MethodChannel.Result) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startPicker(result, REQUEST_PICK_FONT_FILE, intent)
    }

    private fun finishPickFontFile(resultCode: Int, data: Intent?): Boolean =
        finishPickAsync(
            REQUEST_PICK_FONT_FILE,
            resultCode,
            data,
            cancel = mapOf("cancelled" to true),
            onError = { mapOf("cancelled" to false, "error" to it.reason()) },
        ) { uri ->
            val bytes = activity.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("无法读取该文件")
            val file = fontStore.save(bytes)
            mapOf(
                "path" to file.absolutePath,
                "name" to (displayNameOf(uri) ?: uri.lastPathSegment ?: "字体"),
                "bytes" to bytes.size,
                "cancelled" to false,
            )
        }

    private fun deleteFontFile(call: MethodCall, result: MethodChannel.Result) {
        val path = call.argument<String>("path")?.takeIf { it.isNotBlank() }
        workers.execute {
            path?.let(fontStore::delete)
            ChannelResults.success(result, null)
        }
    }

    private fun readPersistedText(call: MethodCall, result: MethodChannel.Result) {
        val raw = call.argument<String>("uri")
        if (raw.isNullOrBlank()) {
            ChannelResults.error(result, "invalid_uri", "缺少文件地址")
            return
        }
        val uri = Uri.parse(raw)
        workers.execute {
            ChannelResults.success(
                result,
                runCatching {
                    val text = runCatching { readUriText(uri) }.getOrNull()
                        ?: ruleCache.read(uri)
                        ?: error("无法读取该文件")
                    mapOf("text" to text, "error" to null)
                }.getOrElse { error ->
                    mapOf("text" to null, "error" to error.reason())
                },
            )
        }
    }

    private fun releasePersistedText(call: MethodCall, result: MethodChannel.Result) {
        val raw = call.argument<String>("uri")
        workers.execute {
            if (!raw.isNullOrBlank()) {
                val uri = Uri.parse(raw)
                runCatching {
                    activity.contentResolver.releasePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                ruleCache.delete(uri)
            }
            ChannelResults.success(result, null)
        }
    }

    private fun readUriText(uri: Uri): String? = activity.contentResolver
        .openInputStream(uri)
        ?.use { it.readBytes().toString(Charsets.UTF_8) }

    private fun displayNameOf(uri: Uri): String? = runCatching {
        activity.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0)
            } else {
                null
            }
        }
    }.getOrNull()

    private val pendingPicks = mutableMapOf<Int, MethodChannel.Result>()
    private var pendingBatteryResult: MethodChannel.Result? = null

    private val exportLock = Any()

    private var exportSession: ExportSession? = null

    private var exportHandle = 0

    private class ExportSession(val handle: Int, val uri: Uri, val stream: OutputStream)

    private fun applyRecentsPrivacy(call: MethodCall, result: MethodChannel.Result) {
        val hide = call.argument<Boolean>("hide") ?: false
        result.success(applyRecentsPrivacyInternal(hide))
    }

    private fun applyRecentsPrivacyInternal(hide: Boolean): Boolean = runCatching {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return false
        manager.appTasks.forEach { task ->
            runCatching { task.setExcludeFromRecents(hide) }
        }
        true
    }.getOrDefault(false)

    private fun isIgnoringBatteryOptimizations(): Boolean =
        BatteryOptimizationProbe.isIgnoring(context)

    private fun requestIgnoreBatteryOptimizations(result: MethodChannel.Result) {
        if (pendingBatteryResult != null) {
            ChannelResults.error(result, "request_busy", "另一个电池优化请求仍在等待")
            return
        }
        if (isIgnoringBatteryOptimizations()) {
            result.success(true)
            return
        }
        val intent = BatteryOptimizationProbe.requestIntent(context)
        pendingBatteryResult = result
        runCatching { activity.startActivityForResult(intent, REQUEST_IGNORE_BATTERY) }
            .onFailure {
                pendingBatteryResult = null
                result.success(false)
            }
    }

    private fun finishIgnoreBatteryOptimizations(): Boolean {
        val pending = pendingBatteryResult ?: return false
        pendingBatteryResult = null
        BatteryOptimizationProbe.awaitSettled(activity) { pending.success(it) }
        return true
    }

    private fun exportText(call: MethodCall, result: MethodChannel.Result) {
        val name = call.argument<String>("name")
            ?.takeIf { it.isNotBlank() }
            ?.replace(Regex("[^A-Za-z0-9._-]"), "_")
            ?: "diting-export.txt"
        val content = call.argument<String>("content").orEmpty()
        workers.execute {
            ChannelResults.ship(
                result,
                runCatching {
                    val root = context.getExternalFilesDir(null) ?: context.filesDir
                    val dir = File(root, EXPORT_DIR).apply { mkdirs() }
                    val file = File(dir, name)
                    file.writeText(content)
                    file.absolutePath
                },
                "export_failed",
            )
        }
    }
}
