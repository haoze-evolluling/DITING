package com.haoze.diting.rule

import com.haoze.diting.platform.ChannelResults
import android.content.Context
import com.haoze.diting.core.rule.RuleDataset
import com.haoze.diting.core.rule.RuleSnapshotStore
import com.haoze.diting.engine.RuleTestNative
import com.haoze.diting.platform.DisposableBridge
import com.haoze.diting.platform.singleThreadExecutor
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.util.concurrent.ExecutorService
import org.json.JSONObject

class RuleTestBridge(
    private val context: Context,
    messenger: BinaryMessenger,
) : MethodChannel.MethodCallHandler, DisposableBridge {
    private val channel = MethodChannel(messenger, CHANNEL)
    private val executor: ExecutorService = singleThreadExecutor("diting-rule-test")

    init {
        channel.setMethodCallHandler(this)
    }

    override fun dispose() {
        executor.shutdown()
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "check" -> check(call, result)
            else -> result.notImplemented()
        }
    }

    private fun check(call: MethodCall, result: MethodChannel.Result) {
        val domain = call.argument<String>("domain")?.trim().orEmpty()
        if (domain.isEmpty()) {
            ChannelResults.error(result, "invalid_domain", "domain required")
            return
        }
        val app = call.argument<String>("app")?.trim().orEmpty()
        val qtype = (call.argument<Any>("qtype") as? Number)?.toInt() ?: 1
        val dataset = when (call.argument<String>("dataset")) {
            "express" -> RuleDataset.EXPRESS
            "server" -> RuleDataset.SERVER
            else -> RuleDataset.NORMAL
        }
        executor.execute {
            runCatching {
                val snapshot = RuleSnapshotStore.testSnapshot(context.applicationContext, dataset)
                val answer = JSONObject(
                    RuleTestNative.check(
                        snapshot.snapshotJson,
                        snapshot.rewriteJson,
                        domain,
                        app,
                        qtype,
                    ),
                )
                val rewriteEntry = answer.optJSONObject("rewrite")
                val map = HashMap<String, Any?>().apply {
                    put("action", answer.getString("action"))
                    put("blocked", answer.getBoolean("blocked"))
                    put("reason", answer.getString("reason"))
                    put(
                        "rewrite",
                        rewriteEntry?.let {
                            hashMapOf(
                                "cname" to it.optString("cname"),
                                "ip4" to it.optString("ip4"),
                                "ip6" to it.optString("ip6"),
                            )
                        },
                    )
                }
                result.success(map)
            }.onFailure {
                ChannelResults.error(result, "rule_test_failed", it.message ?: "failed")
            }
        }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/rule_test"
    }
}
