package com.haoze.diting.platform

import android.content.Context
import com.haoze.diting.dataplane.DataPlaneClient
import com.haoze.diting.dataplane.DataPlaneQueryService
import com.haoze.diting.dataplane.DataPlaneState
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

class NotificationBridge(private val context: Context) :
    MethodChannel.MethodCallHandler, DisposableBridge {

    companion object {
        const val CHANNEL = "com.haoze.diting/notification"
    }

    private val workers = singleThreadExecutor("diting-notification-bridge")

    fun register(messenger: BinaryMessenger) {
        MethodChannel(messenger, CHANNEL).setMethodCallHandler(this)
    }

    override fun dispose() {
        workers.shutdown()
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "refresh" -> workers.execute { result.success(refresh()) }
            else -> result.notImplemented()
        }
    }

    private fun refresh(): Boolean {
        var refreshed = false
        for (mode in listOf(
            DataPlaneState.Mode.NORMAL,
            DataPlaneState.Mode.EXPRESS,
        )) {
            if (!DataPlaneState.isRunning(context, mode)) continue
            val outcome = DataPlaneClient.call(
                context,
                mode,
                DataPlaneQueryService.OP_REFRESH_NOTIFICATION,
            )
            refreshed = refreshed || outcome.ok
        }
        return refreshed
    }
}
