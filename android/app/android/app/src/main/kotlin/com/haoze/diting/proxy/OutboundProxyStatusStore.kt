package com.haoze.diting.proxy

import android.content.Context
import android.os.Process
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

internal object OutboundProxyStatusStore {
    const val STATE_CONNECTING = "connecting"
    const val STATE_READY = "ready"
    const val STATE_ERROR = "error"
    const val STATE_DISABLED = "disabled"

    private const val TAG = "OutboundProxyStatus"
    private const val DIR = "dataplane"
    private const val FILE_NAME = "outbound-proxy-status.json"
    private const val KEY_STATE = "state"
    private const val KEY_MESSAGE = "message"
    private const val KEY_UPDATED_AT = "updatedAt"

    private val writeLock = Any()

    data class Status(val state: String, val message: String)

    fun write(context: Context, state: String, message: String) {
        val app = context.applicationContext
        synchronized(writeLock) {
            val directory = File(app.filesDir, DIR).apply { mkdirs() }
            val target = File(directory, FILE_NAME)
            val temp = File(directory, "$FILE_NAME.${Process.myPid()}.tmp")
            val document = JSONObject()
                .put(KEY_STATE, state.ifEmpty { STATE_DISABLED })
                .put(KEY_MESSAGE, message)
                .put(KEY_UPDATED_AT, System.currentTimeMillis())
            runCatching {
                FileOutputStream(temp).use { out ->
                    out.write(document.toString().toByteArray(Charsets.UTF_8))
                    out.flush()
                    out.fd.sync()
                }
                if (!temp.renameTo(target)) {
                    target.delete()
                    if (!temp.renameTo(target)) {
                        temp.delete()
                    }
                }
            }.onFailure {
                Log.w(TAG, "write status failed", it)
                temp.delete()
            }
        }
    }

    fun read(context: Context): Status? {
        val file = statusFile(context.applicationContext)
        if (!file.isFile) return null
        return runCatching {
            val document = JSONObject(file.readText(Charsets.UTF_8))
            val state = document.optString(KEY_STATE)
                .takeIf { it.isNotEmpty() } ?: STATE_DISABLED
            Status(state, document.optString(KEY_MESSAGE))
        }.onFailure {
            Log.w(TAG, "read status failed", it)
        }.getOrNull()
    }

    fun clear(context: Context) {
        synchronized(writeLock) {
            statusFile(context.applicationContext).delete()
        }
    }

    fun resolve(
        enabled: Boolean,
        stored: Status?,
        tunnelRunning: Boolean,
    ): Status {
        if (!enabled) return Status(STATE_DISABLED, "")
        if (stored?.state == STATE_ERROR) return stored
        if (!tunnelRunning) return Status(STATE_DISABLED, "")
        return stored ?: Status(STATE_CONNECTING, "")
    }

    private fun statusFile(context: Context): File =
        File(File(context.filesDir, DIR), FILE_NAME)
}
