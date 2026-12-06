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
