package com.haoze.diting.log

import android.content.Context
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

class AutoCleanupBridge(private val context: Context) :
    MethodChannel.MethodCallHandler {

    companion object {
        const val CHANNEL = "com.haoze.diting/auto_cleanup"
    }

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "sync" -> {
                val json = call.argument<String>("json")
                val next = AutoCleanupScheduler.sync(context, json)
                result.success(mapOf("nextRunAtMs" to next))
            }
            else -> result.notImplemented()
        }
    }
}
