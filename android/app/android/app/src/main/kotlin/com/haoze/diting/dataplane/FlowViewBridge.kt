package com.haoze.diting.dataplane

import android.content.Context
import com.haoze.diting.platform.DisposableBridge
import com.haoze.diting.platform.singleThreadExecutor
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import org.json.JSONObject

class FlowViewBridge(context: Context, messenger: BinaryMessenger) :
    MethodChannel.MethodCallHandler, DisposableBridge {
    private val appContext: Context = context.applicationContext
    private val channel = MethodChannel(messenger, CHANNEL)

    private val workers = singleThreadExecutor("diting-flow-view")

    init {
        channel.setMethodCallHandler(this)
    }

    override fun dispose() {
        workers.shutdown()
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "snapshot" -> {
                val since = (call.argument<Any>("sinceSeq") as? Number)?.toLong() ?: 0L
                val limit = (call.argument<Any>("limit") as? Number)?.toLong() ?: 0L
                workers.execute {
                    val outcome = DataPlaneClient.call(
                        appContext,
                        DataPlaneClient.activeMode(appContext),
                        DataPlaneQueryService.OP_FLOWS,
                        JSONObject().put("sinceSeq", since).put("limit", limit),
                    )
                    result.success(outcome.textOrNull() ?: EMPTY)
                }
            }
            else -> result.notImplemented()
        }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/flow_view"
        private const val EMPTY =
            "{\"baseSeq\":0,\"nextSeq\":0,\"total\":0,\"truncated\":false,\"sessions\":[]}"
    }
}
