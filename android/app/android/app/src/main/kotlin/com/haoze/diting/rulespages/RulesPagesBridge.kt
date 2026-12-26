package com.haoze.diting.rulespages

import android.app.Activity
import com.haoze.diting.composeshared.composeIntent
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** 与 Flutter 侧「规则与订阅」页面的桥：Dart → 原生启动 Activity，原生 → Dart 复用规则库/订阅/设置实现。 */
class RulesPagesBridge(private val activity: Activity) : MethodChannel.MethodCallHandler {
    private var channel: MethodChannel? = null

    fun register(messenger: BinaryMessenger) {
        RulesPageChannel.attach(messenger)
        val methodChannel = MethodChannel(messenger, CHANNEL)
        methodChannel.setMethodCallHandler(this)
        channel = methodChannel
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            METHOD_OPEN -> {
                val payload = call.arguments as? Map<*, *>
                val page = payload?.get("page") as? String ?: "rules"
                val target = activityFor(page)
                if (target == null) {
                    result.error("unknown_page", "Unknown rules page: $page", null)
                    return
                }
                runCatching {
                    activity.startActivity(composeIntent(activity, target, payload))
                }.onSuccess { result.success(null) }
                    .onFailure { result.error("open_failed", it.message, null) }
            }
            METHOD_CONFIRM_LARGE -> {
                val byteLength = ((call.arguments as? Map<*, *>)?.get("byteLength") as? Number)?.toInt() ?: 0
                RulesPagesHost.requestConfirmLarge(byteLength) { confirmed ->
                    result.success(confirmed)
                }
            }
            else -> result.notImplemented()
        }
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/rules_pages"
        const val METHOD_OPEN = "open"
        const val METHOD_CONFIRM_LARGE = "confirmLarge"

        fun activityFor(page: String): Class<out Activity>? = when (page) {
            "rules" -> RulesActivity::class.java
            "batch" -> BatchEditorActivity::class.java
            "ruleControl" -> RuleControlActivity::class.java
            "blockResponse" -> BlockResponseActivity::class.java
            "ruleTest" -> RuleTestActivity::class.java
            "blockPause" -> BlockPauseActivity::class.java
            "subscriptions" -> SubscriptionsActivity::class.java
            "subscriptionEdit" -> SubscriptionEditActivity::class.java
            "subscriptionVersions" -> SubscriptionVersionActivity::class.java
            "autoUpdate" -> AutoUpdateActivity::class.java
            "mirrorTemplates" -> MirrorTemplatesActivity::class.java
            else -> null
        }
    }
}

/** 原生 Activity 侧向 Dart 发起请求的静态通道。 */
internal object RulesPageChannel {
    private const val METHOD_REQUEST = "request"

    @Volatile
    private var messenger: BinaryMessenger? = null

    fun attach(messenger: BinaryMessenger) {
        this.messenger = messenger
    }

    suspend fun request(method: String, args: Map<String, Any?> = emptyMap()): Map<String, Any?> =
        suspendCancellableCoroutine { continuation ->
            val binaryMessenger = messenger
            if (binaryMessenger == null) {
                continuation.resume(emptyMap())
                return@suspendCancellableCoroutine
            }
            runCatching {
                MethodChannel(binaryMessenger, RulesPagesBridge.CHANNEL).invokeMethod(
                    METHOD_REQUEST,
                    mapOf("method" to method, "args" to args),
                    object : MethodChannel.Result {
                        override fun success(result: Any?) {
                            if (continuation.isActive) {
                                continuation.resume(result.asMap())
                            }
                        }

                        override fun error(
                            errorCode: String,
                            errorMessage: String?,
                            errorDetails: Any?,
                        ) {
                            if (continuation.isActive) continuation.resume(emptyMap())
                        }

                        override fun notImplemented() {
                            if (continuation.isActive) continuation.resume(emptyMap())
                        }
                    },
                )
            }.onFailure {
                if (continuation.isActive) continuation.resume(emptyMap())
            }
        }
}

private fun Any?.asMap(): Map<String, Any?> =
    (this as? Map<*, *>)?.entries?.associate { (it.key?.toString() ?: "") to it.value } ?: emptyMap()

/** 当前前台规则页面的大订阅确认宿主（由 SubscriptionsActivity / SubscriptionEditActivity 安装）。 */
internal object RulesPagesHost {
    @Volatile
    private var confirmHandler: ((Int, (Boolean) -> Unit) -> Unit)? = null

    fun installConfirmHandler(handler: ((Int, (Boolean) -> Unit) -> Unit)?) {
        confirmHandler = handler
    }

    fun requestConfirmLarge(byteLength: Int, callback: (Boolean) -> Unit) {
        val handler = confirmHandler
        if (handler == null) {
            callback(false)
            return
        }
        handler(byteLength, callback)
    }
}

internal data class RulesConfirmRequest(
    val byteLength: Int,
    val callback: (Boolean) -> Unit,
)

internal data class PendingRulesTasks(
    val updateIds: List<Int>,
    val updateAll: Boolean,
    val snack: String?,
)

/** 订阅编辑页关闭后交给订阅列表页执行的更新任务与提示。 */
internal object RulesPagesTasks {
    private val updateIds = mutableListOf<Int>()
    private var updateAll = false
    private var snack: String? = null

    @Synchronized
    fun queueUpdateIds(ids: List<Int>) {
        updateIds.addAll(ids)
    }

    @Synchronized
    fun queueUpdateAll() {
        updateAll = true
    }

    @Synchronized
    fun queueSnack(message: String?) {
        if (!message.isNullOrEmpty()) snack = message
    }

    @Synchronized
    fun take(): PendingRulesTasks {
        val result = PendingRulesTasks(updateIds.toList(), updateAll, snack)
        updateIds.clear()
        updateAll = false
        snack = null
        return result
    }
}
