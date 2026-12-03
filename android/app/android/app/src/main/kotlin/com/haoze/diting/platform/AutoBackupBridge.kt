package com.haoze.diting.platform

import android.content.Context
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

class AutoBackupBridge(private val context: Context) : MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/auto_backup"
    }

    private val store = AutoBackupStore(context)

    private val workers = singleThreadExecutor("diting-auto-backup")

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "begin" -> result.success(
                store.begin(call.argument<String>("name").orEmpty()),
            )
            "append" -> result.success(
                store.append(
                    call.argument<Int>("handle") ?: -1,
                    call.argument<String>("chunk").orEmpty(),
                ),
            )
            "end" -> result.success(store.end(call.argument<Int>("handle") ?: -1))
            "abort" -> {
                store.abort()
                result.success(null)
            }
            "purge" -> ChannelResults.ship(result, runCatching { store.purge() }, "purge_failed")
            "info" -> ChannelResults.ship(result, runCatching { store.info() }, "info_failed")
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
            "consumeCrashRecoveryNotice" ->
                result.success(CrashGuard.consumeNotice(context))
            "markStartupHealthy" -> {
                CrashGuard.markHealthy(context)
                result.success(null)
            }
            else -> result.notImplemented()
        }
    }
}
