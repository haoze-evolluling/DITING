package com.haoze.diting.log

import android.content.Context
import com.haoze.diting.platform.ChannelResults
import com.haoze.diting.platform.DisposableBridge
import com.haoze.diting.platform.singleThreadExecutor
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

class AutoCleanupBridge(private val context: Context) :
    MethodChannel.MethodCallHandler, DisposableBridge {

    companion object {
        const val CHANNEL = "com.haoze.diting/auto_cleanup"
    }

    private val workers = singleThreadExecutor("diting-auto-cleanup")

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun dispose() {
        workers.shutdown()
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "sync" -> {
                val json = call.argument<String>("json")
                workers.execute {
                    ChannelResults.ship(
                        result,
                        runCatching {
                            mapOf("nextRunAtMs" to AutoCleanupScheduler.sync(context, json))
                        },
                        "sync_failed",
                    )
                }
            }
            else -> result.notImplemented()
        }
    }
}
