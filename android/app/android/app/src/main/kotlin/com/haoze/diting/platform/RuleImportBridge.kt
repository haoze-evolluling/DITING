package com.haoze.diting.platform

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.util.Log
import com.haoze.diting.rule.RuleImportService
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.io.File
import java.util.UUID

class RuleImportBridge(private val context: Context) :
    MethodChannel.MethodCallHandler, DisposableBridge {
    companion object {
        const val CHANNEL = "com.haoze.diting/rule_import"

        private const val TAG = "RuleImportBridge"
        private const val TRANSFER_DIR = "rule_import"
        private const val TIMEOUT_MS = 10 * 60 * 1000L
        private const val MAX_TRANSFER_AGE_MS = 24 * 60 * 60 * 1000L
    }

    private val main = mainThreadHandler()
    private val worker = singleThreadExecutor("rule-import-bridge")

    private var pending: Pending? = null

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun dispose() {
        pending?.cancel()
        worker.shutdown()
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "newTransfer" -> result.success(newTransfer())
            "import" -> startImport(call, result)
            else -> result.notImplemented()
        }
    }

    private fun newTransfer(): Map<String, Any> {
        val directory = readyDir()
        worker.execute { pruneOldFiles(directory) }
        val token = UUID.randomUUID().toString()
        return mapOf(
            "documentPath" to File(directory, "$token.txt").absolutePath,
            "resultPath" to File(directory, "$token.json").absolutePath,
        )
    }

    private fun startImport(call: MethodCall, result: MethodChannel.Result) {
        if (pending != null) {
            ChannelResults.error(result, "busy", "another rule import is running")
            return
        }
        val request = call.argument<String>("request").orEmpty()
        val resultPath = call.argument<String>("resultPath").orEmpty()
        if (request.isEmpty()) {
            ChannelResults.error(result, "badRequest", "missing request")
            return
        }
        val target = File(resultPath)
        if (resultPath.isEmpty() || !target.isAbsolute || !isTransferFile(target)) {
            ChannelResults.error(result, "badRequest", "invalid result path")
            return
        }

        val entry = Pending(request, result, target)
        entry.timeout = Runnable { entry.fail("timeout", "rule import timed out") }
        pending = entry
        entry.bound = true
        val bound = runCatching {
            context.bindService(
                Intent(context, RuleImportService::class.java),
                entry.connection,
                Context.BIND_AUTO_CREATE,
            )
        }.getOrDefault(false)
        if (!bound) {
            entry.bound = false
            entry.fail("unavailable", "rule import process unavailable")
            return
        }
        main.postDelayed(entry.timeout, TIMEOUT_MS)
    }

    private fun readyDir(): File = File(context.cacheDir, TRANSFER_DIR).apply { mkdirs() }

    private fun isTransferFile(file: File): Boolean = runCatching {
        file.canonicalFile.parentFile == readyDir().canonicalFile
    }.getOrDefault(false)

    private fun pruneOldFiles(directory: File) {
        val cutoff = System.currentTimeMillis() - MAX_TRANSFER_AGE_MS
        runCatching {
            directory.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff) file.delete()
            }
        }.onFailure { Log.w(TAG, "prune rule import transfers failed", it) }
    }

    private fun unbind(entry: Pending) {
        if (!entry.bound) return
        entry.bound = false
        runCatching { context.unbindService(entry.connection) }
            .onFailure { Log.w(TAG, "unbind rule import service failed", it) }
    }

    private inner class Pending(
        private val request: String,
        private val result: MethodChannel.Result,
        private val resultPath: File,
    ) {
        var bound = false
        var finished = false
        lateinit var timeout: Runnable

        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                if (binder == null) {
                    fail("unavailable", "rule import service returned no binder")
                    return
                }
                val reply = Messenger(
                    mainThreadHandler { message ->
                        if (message.what == RuleImportService.MSG_RESULT) {
                            complete(message)
                            true
                        } else {
                            false
                        }
                    },
                )
                runCatching {
                    Messenger(binder).send(
                        Message.obtain(null, RuleImportService.MSG_IMPORT).apply {
                            data = Bundle().apply {
                                putString(RuleImportService.KEY_REQUEST, request)
                            }
                            replyTo = reply
                        },
                    )
                }.onFailure { fail("unavailable", it.message ?: it.javaClass.simpleName) }
            }

            override fun onServiceDisconnected(name: ComponentName?) =
                fail("unavailable", "rule import process disconnected")

            override fun onBindingDied(name: ComponentName?) =
                fail("unavailable", "rule import process died")

            override fun onNullBinding(name: ComponentName?) =
                fail("unavailable", "rule import service returned no binding")
        }

        fun complete(message: Message) {
            if (finished) return
            finished = true
            main.removeCallbacks(timeout)
            unbind(this)
            if (pending === this) pending = null

            val data = message.data
            if (data?.getBoolean(RuleImportService.KEY_OK) != true) {
                ChannelResults.error(
                    result,
                    "importFailed",
                    data?.getString(RuleImportService.KEY_ERROR) ?: "rule import failed",
                )
                return
            }
            worker.execute {
                val exists = runCatching { resultPath.isFile }.getOrDefault(false)
                if (!exists) {
                    ChannelResults.error(
                        result,
                        "importFailed",
                        IllegalStateException("rule import result missing"),
                    )
                } else {
                    ChannelResults.success(result, resultPath.absolutePath)
                }
            }
        }

        fun fail(code: String, message: String) {
            if (finished) return
            finished = true
            main.removeCallbacks(timeout)
            unbind(this)
            if (pending === this) pending = null
            ChannelResults.error(result, code, message)
        }

        fun cancel() {
            if (finished) return
            finished = true
            main.removeCallbacks(timeout)
            unbind(this)
            if (pending === this) pending = null
        }
    }
}
