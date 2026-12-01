package com.haoze.diting

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.haoze.diting.core.rule.RuleDataset
import com.haoze.diting.platform.ServiceBindErrors
import com.haoze.diting.platform.ServiceReply
import com.haoze.diting.platform.mainThreadHandler
import com.haoze.diting.platform.queryService
import com.haoze.diting.platform.singleThreadExecutor
import com.haoze.diting.rule.RuleImportService
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/**
 * 规则索引编译入口。
 *
 * 编译会读规则库并调用 native 索引内核，属于重活，放到 `:ruleimport` 进程执行：
 * 导入与索引共用单线程 worker，串行访问同一个规则库（Rust bundled SQLite 的导入
 * 结束后才轮到 Android SQLite 的索引编译），不会出现两套 SQLite 同时打开。
 */
class RuleIndexBridge(
    private val context: Context,
    messenger: BinaryMessenger,
) : MethodChannel.MethodCallHandler {
    private val channel = MethodChannel(messenger, CHANNEL)
    private val executor = singleThreadExecutor("diting-rule-index")
    private val mainHandler = mainThreadHandler()
    private val appContext: Context = context.applicationContext

    init {
        channel.setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "refresh" -> {
                val dataset = when (call.arguments as? String) {
                    "express" -> RuleDataset.EXPRESS
                    "server" -> RuleDataset.SERVER
                    else -> RuleDataset.NORMAL
                }
                executor.execute {
                    val ok = refreshInRuleProcess(dataset)
                    // 编译结束后再回复，让 Dart 侧可以先刷新索引再通知引擎重载。
                    mainHandler.post { runCatching { result.success(ok) } }
                }
            }
            else -> result.notImplemented()
        }
    }

    private fun refreshInRuleProcess(dataset: RuleDataset): Boolean {
        val reply = queryService(
            context = appContext,
            service = RuleImportService::class.java,
            what = RuleImportService.MSG_REFRESH_INDEX,
            payload = Bundle().apply {
                putString(RuleImportService.KEY_DATASET, dataset.name)
            },
            timeoutMs = INDEX_TIMEOUT_MS,
            errors = BIND_ERRORS,
            onError = ::errorBundle,
        )
        val data = (reply as? ServiceReply.Data)?.bundle ?: return false
        val ok = data.getBoolean(RuleImportService.KEY_OK, false)
        if (!ok) {
            Log.w(
                "RuleIndexBridge",
                "index refresh failed: ${data.getString(RuleImportService.KEY_ERROR)}",
            )
        }
        return ok
    }

    private fun errorBundle(message: String): Bundle = Bundle().apply {
        putBoolean(RuleImportService.KEY_OK, false)
        putString(RuleImportService.KEY_ERROR, message)
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/rule_index"

        private const val INDEX_TIMEOUT_MS = 120_000L
        private val BIND_ERRORS = ServiceBindErrors(
            noBinder = "规则索引服务未返回 Binder",
            disconnected = "规则索引进程已断开",
            died = "规则索引进程已退出",
            nullBinding = "规则索引服务不可用",
        )
    }
}
