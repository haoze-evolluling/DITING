package com.haoze.diting.platform

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Process
import android.util.Log
import androidx.core.content.FileProvider
import com.haoze.diting.log.RuntimeEventLog
import com.haoze.diting.log.RuntimeLogService
import com.haoze.diting.log.RuntimeLogStore
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.io.File

class RuntimeLogBridge(private val context: Context) : MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/runtime_log"
        private const val PREFS = "diting_runtime_log"
        private const val KEY_DETAILED = "detailed"

        private val eventWriter = singleThreadExecutor("diting-runtime-events")

        private val workers = singleThreadExecutor("diting-runtime-log-bridge")

        fun restore(context: Context) {
            if (!RuntimeLogStore.isCapturing(context)) return
            val detailed = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_DETAILED, false)
            runCatching { RuntimeLogService.start(context, Process.myPid(), detailed) }
        }
    }

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "isCapturing" -> workers.execute {
                ChannelResults.success(result, RuntimeLogStore.isCapturing(context))
            }
            "start" -> {
                val detailed = call.argument<Boolean>("detailed") ?: detailedMode()
                workers.execute {
                    ChannelResults.success(
                        result,
                        runCatching {
                            setDetailedMode(detailed)
                            RuntimeLogService.start(context, Process.myPid(), detailed)
                            RuntimeLogStore.isCapturing(context)
                        }.getOrDefault(false),
                    )
                }
            }
            "stop" -> workers.execute {
                runCatching { RuntimeLogService.stop(context) }
                ChannelResults.success(result, false)
            }
            "status" -> workers.execute {
                ChannelResults.success(result, status())
            }
            "setMode" -> {
                val detailed = call.argument<Boolean>("detailed") ?: false
                workers.execute {
                    ChannelResults.success(
                        result,
                        runCatching {
                            setDetailedMode(detailed)
                            if (RuntimeLogStore.isCapturing(context)) {
                                RuntimeLogService.start(context, Process.myPid(), detailed)
                            }
                            status()
                        }.getOrElse { status() },
                    )
                }
            }
            "read" -> workers.execute {
                ChannelResults.success(
                    result,
                    runCatching { RuntimeLogStore.read(context) }.getOrDefault(""),
                )
            }
            "readEvents" -> {
                val limit = call.argument<Int>("limit") ?: 80
                workers.execute {
                    ChannelResults.success(
                        result,
                        runCatching { RuntimeEventLog.readRecent(limit) }.getOrDefault(""),
                    )
                }
            }
            "appendEvent" -> {
                appendEvent(call)
                result.success(true)
            }
            "clear" -> workers.execute {
                ChannelResults.success(
                    result,
                    runCatching { RuntimeLogStore.clear(context) }.getOrDefault(0),
                )
            }
            "shareText" -> {
                val text = call.argument<String>("text")
                val name = call.argument<String>("name")?.takeIf { it.isNotBlank() }
                    ?: "runtime-events.txt"
                workers.execute {
                    ChannelResults.success(result, shareText(text, name))
                }
            }
            else -> result.notImplemented()
        }
    }

    private fun appendEvent(call: MethodCall) {
        val module = call.argument<String>("module") ?: "app"
        val event = call.argument<String>("event") ?: "?"
        val level = call.argument<Int>("level") ?: RuntimeEventLog.LEVEL_INFO
        @Suppress("UNCHECKED_CAST")
        val raw = call.argument<Map<String, Any?>>("fields")
        val fields = raw?.entries
            ?.map { it.key to (it.value?.toString() ?: "") }
            ?.toTypedArray()
            ?: emptyArray()
        eventWriter.execute { RuntimeEventLog.log(level, module, event, fields) }
    }

    private fun status(): Map<String, Any> = runCatching {
        val capturing = RuntimeLogStore.isCapturing(context)
        val detailed = detailedMode()
        val events = RuntimeEventLog.files(context)
        mapOf(
            "capturing" to capturing,
            "fileCount" to RuntimeLogStore.files(context).size,
            "sizeBytes" to RuntimeLogStore.sizeBytes(context),
            "detailed" to detailed,
            "eventFiles" to events.size,
            "eventBytes" to events.sumOf { it.length() },
        )
    }.getOrElse { error ->
        Log.w("RuntimeLogBridge", "status failed", error)
        mapOf(
            "capturing" to false,
            "fileCount" to 0,
            "sizeBytes" to 0L,
            "detailed" to false,
            "eventFiles" to 0,
            "eventBytes" to 0L,
        )
    }

    private fun detailedMode(): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DETAILED, false)

    private fun setDetailedMode(detailed: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_DETAILED, detailed).apply()
    }

    private fun shareText(text: String?, name: String): Boolean = runCatching {
        if (text == null) return false
        val dir = File(context.cacheDir, "troubleshooting-share").apply { mkdirs() }
        val file = File(dir, name).apply { writeText(text) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "DITING").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        mainThreadHandler().post {
            runCatching { context.startActivity(chooser) }
                .onFailure { Log.w("RuntimeLogBridge", "share launch failed", it) }
        }
        true
    }.onFailure {
        Log.w("RuntimeLogBridge", "share text failed", it)
    }.getOrDefault(false)
}
