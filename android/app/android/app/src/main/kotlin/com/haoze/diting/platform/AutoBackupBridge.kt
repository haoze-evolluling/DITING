package com.haoze.diting.platform

import android.content.Context
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

class AutoBackupBridge(private val context: Context) :
    MethodChannel.MethodCallHandler, DisposableBridge {

    companion object {
        const val CHANNEL = "com.haoze.diting/auto_backup"
    }

    private val store = AutoBackupStore(context)

    private val workers = singleThreadExecutor("diting-auto-backup")

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun dispose() {
        workers.shutdown()
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "begin" -> {
                val name = call.argument<String>("name").orEmpty()
                workers.execute {
                    ChannelResults.success(result, store.begin(name))
                }
            }
            "append" -> {
                val handle = call.argument<Int>("handle") ?: -1
                val chunk = call.argument<String>("chunk").orEmpty()
                workers.execute {
                    ChannelResults.success(result, store.append(handle, chunk))
                }
            }
            "end" -> {
                val handle = call.argument<Int>("handle") ?: -1
                workers.execute {
                    ChannelResults.success(result, store.end(handle))
                }
            }
            "abort" -> workers.execute {
                store.abort()
                ChannelResults.success(result, null)
            }
            "purge" -> workers.execute {
                ChannelResults.ship(result, runCatching { store.purge() }, "purge_failed")
            }
            "info" -> workers.execute {
                ChannelResults.ship(result, runCatching { store.info() }, "info_failed")
            }
            "list" -> workers.execute {
                ChannelResults.ship(result, runCatching { store.list() }, "list_failed")
            }
            "read" -> {
                val name = call.argument<String>("name").orEmpty()
                workers.execute {
                    ChannelResults.ship(
                        result,
                        runCatching { store.read(name) },
                        "read_failed",
                    )
                }
            }
            "consumeCrashRecoveryNotice" -> workers.execute {
                ChannelResults.success(result, CrashGuard.consumeNotice(context))
            }
            "markStartupHealthy" -> workers.execute {
                CrashGuard.markHealthy(context)
                ChannelResults.success(result, null)
            }
            else -> result.notImplemented()
        }
    }
}
