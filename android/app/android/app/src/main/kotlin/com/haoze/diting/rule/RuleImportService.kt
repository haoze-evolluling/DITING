package com.haoze.diting.rule

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.util.Log
import com.haoze.diting.core.rule.RuleDataset
import com.haoze.diting.core.rule.RuleSnapshotStore
import com.haoze.diting.platform.mainThreadHandler
import com.haoze.diting.platform.singleThreadExecutor

/**
 * 规则导入专用进程（`:ruleimport`）。
 *
 * 规则导入由 Rust 的 bundled SQLite 直接写库，而主进程同时用 Android 系统
 * SQLite（sqflite 与引擎）打开同一个 WAL 规则库。两套 SQLite 在同一进程里
 * 不共享锁表，只有跨进程的文件锁才能让它们正确协调，因此导入必须放在这里。
 *
 * 绑定即用：主进程的 [com.haoze.diting.platform.RuleImportBridge] 绑定后发送
 * 请求，本服务在后台线程调用 JNI，原文与结果都通过缓存文件传递。
 */
class RuleImportService : Service() {
    companion object {
        private const val TAG = "RuleImportService"

        const val MSG_IMPORT = 1
        const val MSG_RESULT = 2
        const val MSG_REFRESH_INDEX = 3
        const val KEY_REQUEST = "request"
        const val KEY_DATASET = "dataset"
        const val KEY_OK = "ok"
        const val KEY_ERROR = "error"
    }

    private val worker = singleThreadExecutor("rule-import")

    private val messenger = Messenger(
        mainThreadHandler { message ->
            when (message.what) {
                MSG_IMPORT -> {
                    val request = message.data?.getString(KEY_REQUEST)
                    val replyTo = message.replyTo
                    worker.execute { runImport(request, replyTo) }
                    true
                }
                MSG_REFRESH_INDEX -> {
                    val dataset = message.data?.getString(KEY_DATASET)
                    val replyTo = message.replyTo
                    worker.execute { runIndexRefresh(dataset, replyTo) }
                    true
                }
                else -> false
            }
        },
    )

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    /**
     * 规则索引编译放在 `:ruleimport`：和导入共用同一个进程，避免主进程在
     * 导入后还要编译大规则集。导入（Rust bundled SQLite）与索引（Android
     * SQLite）串行执行——本服务是单线程 worker——不会同时打开同一个库。
     */
    private fun runIndexRefresh(datasetName: String?, replyTo: Messenger?) {
        val dataset = runCatching { RuleDataset.valueOf(datasetName.orEmpty()) }
            .getOrDefault(RuleDataset.NORMAL)
        val outcome = runCatching {
            RuleSnapshotStore.refreshIndexes(applicationContext, dataset)
        }
        outcome.onFailure { Log.w(TAG, "rule index refresh failed", it) }
        val payload = Bundle().apply {
            putBoolean(KEY_OK, outcome.isSuccess)
            outcome.exceptionOrNull()?.let {
                putString(KEY_ERROR, it.message ?: it.javaClass.simpleName)
            }
        }
        runCatching {
            replyTo?.send(Message.obtain(null, MSG_RESULT).apply { data = payload })
        }.onFailure { Log.w(TAG, "rule index reply failed", it) }
    }

    private fun runImport(request: String?, replyTo: Messenger?) {
        val outcome: Pair<Boolean, String?> = if (request.isNullOrEmpty()) {
            false to "missing request"
        } else {
            runCatching { RuleImportNative.callOrThrow(request.toByteArray(Charsets.UTF_8)) }
                .fold(
                    // 结果正文已经由内核写到 resultPath，这里只回一个成功标记。
                    onSuccess = { true to null },
                    onFailure = { failure ->
                        Log.w(TAG, "rule import failed", failure)
                        false to (failure.message ?: failure.javaClass.simpleName)
                    },
                )
        }
        val (ok, error) = outcome
        val payload = Bundle().apply {
            putBoolean(KEY_OK, ok)
            if (error != null) putString(KEY_ERROR, error)
        }
        runCatching {
            replyTo?.send(Message.obtain(null, MSG_RESULT).apply { data = payload })
        }.onFailure { Log.w(TAG, "rule import reply failed", it) }
    }
}
