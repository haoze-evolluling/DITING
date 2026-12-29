package com.haoze.diting.dataplane

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Process
import android.util.Log
import androidx.core.content.ContextCompat
import com.haoze.diting.platform.ProcessLiveness
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.json.JSONObject

object DataPlaneState {
    const val ACTION_CHANGED = "com.haoze.diting.dataplane.STATE_CHANGED"

    enum class Mode(val wire: String) {
        NORMAL("normal"),
        EXPRESS("express"),
        SERVER("server");

        companion object {
            fun fromWire(value: String?): Mode? = entries.firstOrNull { it.wire == value }
        }
    }

    private const val TAG = "DataPlaneState"
    private const val DIR = "dataplane"
    private const val KEY_MODE = "mode"
    private const val KEY_RUNNING = "running"
    private const val KEY_PERSISTED = "persisted"
    private const val KEY_PHASE = "phase"
    private const val KEY_PID = "pid"
    private const val KEY_UPDATED_AT = "updatedAt"
    private const val KEY_DETAIL = "detail"
    private const val KEY_START_CONFIG = "startConfig"

    private const val RATE_MAX_AGE_MS = 12_000L
    private const val STATS_PERSIST_INTERVAL_MS = 5_000L

    private val writeLock = Any()
    private val cacheLock = Any()
    private val envelopeCache = HashMap<Mode, CachedEnvelope>()
    private val startConfigCache = HashMap<Mode, Map<String, Any?>>()
    private val lastKeySignature = HashMap<Mode, String>()
    private val lastStatsWriteAt = HashMap<Mode, Long>()

    private data class FileStamp(
        val key: Any?,
        val size: Long,
        val modifiedNanos: Long,
    )

    private data class CachedEnvelope(
        val stamp: FileStamp,
        val envelope: Map<String, Any?>,
    )

    private val ACTIVE_KEYS = listOf(
        "running",
        "starting",
        "stopping",
        "restarting",
        "reclaiming",
    )

    private val listeners = CopyOnWriteSet<() -> Unit>()
    private var receiverRegistered = false

    fun publish(
        context: Context,
        mode: Mode,
        detail: Map<String, Any?>,
        startConfig: Map<String, Any?>? = null,
    ) {
        val app = context.applicationContext
        val changed = synchronized(writeLock) {
            val previous = read(app, mode)
            val cachedStart = startConfigCache[mode] ?: readStartConfig(app, mode).orEmpty()
            val mergedStart = cachedStart + startConfig.orEmpty()
            val envelope = buildEnvelope(mode, detail, mergedStart)
            writeLocked(app, mode, envelope, sync = true)
            startConfigCache[mode] = mergedStart
            lastKeySignature[mode] = signature(envelope)
            lastStatsWriteAt[mode] = System.currentTimeMillis()
            signature(previous) != signature(envelope)
        }
        if (changed) {
            app.sendBroadcast(Intent(ACTION_CHANGED).setPackage(app.packageName))
        }
    }

    fun publishStats(context: Context, mode: Mode, detail: Map<String, Any?>) {
        val app = context.applicationContext
        synchronized(writeLock) {
            val now = System.currentTimeMillis()
            val cachedStart = startConfigCache[mode]
            val startConfig = cachedStart ?: readStartConfig(app, mode).orEmpty()
            val envelope = buildEnvelope(mode, detail, startConfig)
            val keySignature = signature(envelope)
            val keyChanged = lastKeySignature[mode] != keySignature
            val lastWrite = lastStatsWriteAt[mode] ?: 0L
            if (!keyChanged && now - lastWrite < STATS_PERSIST_INTERVAL_MS) return
            writeLocked(app, mode, envelope, sync = keyChanged)
            if (cachedStart == null) startConfigCache[mode] = startConfig
            lastKeySignature[mode] = keySignature
            lastStatsWriteAt[mode] = now
        }
    }

    fun detail(context: Context, mode: Mode): Map<String, Any?> {
        val app = context.applicationContext
        val envelope = read(app, mode)
        val raw = envelope[KEY_DETAIL].asStringMap().toMutableMap()
        if (raw.isEmpty()) return raw
        if (!isLiveEnvelope(app, envelope)) {
            for (key in ACTIVE_KEYS) {
                if (raw.containsKey(key)) raw[key] = false
            }
        }
        return raw
    }

    fun rates(context: Context, mode: Mode): Map<String, Any?> {
        val app = context.applicationContext
        val envelope = read(app, mode)
        val live = isLiveEnvelope(app, envelope)
        val updatedAt = (envelope[KEY_UPDATED_AT] as? Number)?.toLong() ?: 0L
        val fresh = live && System.currentTimeMillis() - updatedAt <= RATE_MAX_AGE_MS
        @Suppress("UNCHECKED_CAST")
        val rates = envelope[KEY_DETAIL].asStringMap()["rates"] as? Map<String, Any?>
        if (fresh && rates != null) return LinkedHashMap(rates)
        return mapOf(
            "running" to live,
            "txBps" to 0L,
            "rxBps" to 0L,
        )
    }

    fun startConfig(context: Context, mode: Mode): Map<String, Any?>? =
        readStartConfig(context.applicationContext, mode)

    fun isRunning(context: Context, mode: Mode): Boolean {
        val app = context.applicationContext
        return isLiveEnvelope(app, read(app, mode))
    }

    private fun isLiveEnvelope(context: Context, envelope: Map<String, Any?>): Boolean {
        if (envelope[KEY_RUNNING] != true) return false
        val pid = (envelope[KEY_PID] as? Number)?.toInt() ?: return false
        return pid > 0 && ProcessLiveness.isAlive(context, pid)
    }

    fun isRunning(context: Context, vararg modes: Mode): Boolean =
        modes.any { isRunning(context, it) }

    fun clear(context: Context, mode: Mode) {
        val app = context.applicationContext
        synchronized(writeLock) {
            stateFile(app, mode).delete()
            startConfigCache.remove(mode)
            lastKeySignature.remove(mode)
            lastStatsWriteAt.remove(mode)
            synchronized(cacheLock) { envelopeCache.remove(mode) }
        }
        app.sendBroadcast(Intent(ACTION_CHANGED).setPackage(app.packageName))
    }

    fun addListener(context: Context, listener: () -> Unit) {
        listeners.add(listener)
        registerReceiver(context.applicationContext)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun buildEnvelope(
        mode: Mode,
        detail: Map<String, Any?>,
        startConfig: Map<String, Any?>?,
    ): Map<String, Any?> {
        val running = isActive(mode, detail)
        return mapOf(
            KEY_MODE to mode.wire,
            KEY_RUNNING to running,
            KEY_PERSISTED to (detail["persisted"] == true),
            KEY_PHASE to phaseOf(mode, detail),
            KEY_PID to Process.myPid(),
            KEY_UPDATED_AT to System.currentTimeMillis(),
            KEY_DETAIL to detail,
            KEY_START_CONFIG to (startConfig ?: emptyMap<String, Any?>()),
        )
    }

    private fun isActive(mode: Mode, detail: Map<String, Any?>): Boolean =
        when (mode) {
            Mode.SERVER -> detail["running"] == true ||
                detail["starting"] == true ||
                detail["restarting"] == true ||
                detail["stopping"] == true
            else -> detail["running"] == true
        }

    private fun phaseOf(mode: Mode, detail: Map<String, Any?>): String = when {
        detail["restarting"] == true -> "restarting"
        detail["starting"] == true -> "starting"
        detail["stopping"] == true -> "stopping"
        detail["reclaiming"] == true -> "reclaiming"
        detail["running"] == true -> "ready"
        mode == Mode.SERVER && detail["error"] != null -> "failed"
        else -> "stopped"
    }

    private fun signature(data: Map<String, Any?>): String = listOf(
        data[KEY_RUNNING],
        data[KEY_PERSISTED],
        data[KEY_PHASE],
        data[KEY_PID],
        (data[KEY_DETAIL] as? Map<*, *>)?.get("error"),
        (data[KEY_DETAIL] as? Map<*, *>)?.get("startedAt"),
        (data[KEY_DETAIL] as? Map<*, *>)?.get("port"),
    ).joinToString("|")

    private fun read(context: Context, mode: Mode): Map<String, Any?> {
        synchronized(cacheLock) {
            val cached = envelopeCache[mode]
            val ownerPid = (cached?.envelope?.get(KEY_PID) as? Number)?.toInt()
            if (cached != null && ownerPid == Process.myPid()) return cached.envelope
        }
        val file = stateFile(context, mode)
        val stamp = stampOf(file)
        if (stamp == null) {
            synchronized(cacheLock) { envelopeCache.remove(mode) }
            return emptyMap()
        }
        synchronized(cacheLock) {
            val cached = envelopeCache[mode]
            if (cached != null && cached.stamp == stamp) return cached.envelope
        }
        val envelope = runCatching {
            JSONObject(file.readText(Charsets.UTF_8)).toMap()
        }.onFailure {
            Log.w(TAG, "read state failed for ${mode.wire}", it)
        }.getOrDefault(emptyMap())
        if (envelope.isNotEmpty()) {
            synchronized(cacheLock) { envelopeCache[mode] = CachedEnvelope(stamp, envelope) }
        }
        return envelope
    }

    private fun stampOf(file: File): FileStamp? = try {
        val attributes = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
        if (!attributes.isRegularFile) {
            null
        } else {
            FileStamp(
                key = attributes.fileKey(),
                size = attributes.size(),
                modifiedNanos = attributes.lastModifiedTime().to(TimeUnit.NANOSECONDS),
            )
        }
    } catch (_: Exception) {
        null
    }

    private fun readStartConfig(context: Context, mode: Mode): Map<String, Any?>? {
        val raw = read(context, mode)[KEY_START_CONFIG]
        val map = raw.asStringMap()
        return map.takeIf { it.isNotEmpty() }
    }

    private fun writeLocked(
        context: Context,
        mode: Mode,
        envelope: Map<String, Any?>,
        sync: Boolean,
    ) {
        runCatching {
            val directory = File(context.filesDir, DIR).apply { mkdirs() }
            val target = File(directory, "state-${mode.wire}.json")
            val temp = File(directory, "state-${mode.wire}.json.tmp")
            FileOutputStream(temp).use { out ->
                out.write(JSONObject(envelope.toJsonFriendly()).toString().toByteArray())
                out.flush()
                if (sync) out.fd.sync()
            }
            if (!temp.renameTo(target)) {
                target.delete()
                if (!temp.renameTo(target)) {
                    temp.delete()
                    synchronized(cacheLock) { envelopeCache.remove(mode) }
                    return
                }
            }
            synchronized(cacheLock) { envelopeCache.remove(mode) }
        }.onFailure {
            Log.w(TAG, "write state failed for ${mode.wire}", it)
        }
    }

    private fun stateFile(context: Context, mode: Mode): File =
        File(File(context.filesDir, DIR), "state-${mode.wire}.json")

    private fun registerReceiver(context: Context) {
        if (receiverRegistered) return
        receiverRegistered = true
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                for (listener in listeners) {
                    runCatching { listener() }
                }
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(ACTION_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }.onFailure {
            receiverRegistered = false
        }
    }

    private class CopyOnWriteSet<T> {
        private val delegate = java.util.concurrent.CopyOnWriteArraySet<T>()
        fun add(value: T) { delegate.add(value) }
        fun remove(value: T) { delegate.remove(value) }
        operator fun iterator(): Iterator<T> = delegate.iterator()
    }

    private fun JSONObject.toMap(): Map<String, Any?> {
        val result = LinkedHashMap<String, Any?>(length())
        val keys = keys()
        while (keys.hasNext()) {
            val key = keys.next()
            result[key] = fromJson(get(key))
        }
        return result
    }

    private fun fromJson(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is JSONObject -> value.toMap()
        is JSONArray -> List(value.length()) { fromJson(value.get(it)) }
        else -> value
    }

    private fun Map<String, Any?>.toJsonFriendly(): Map<String, Any?> =
        entries.associate { (key, value) -> key to toJsonFriendly(value) }

    private fun toJsonFriendly(value: Any?): Any? = when (value) {
        null -> JSONObject.NULL
        is Map<*, *> -> JSONObject(
            value.entries.associate { (key, item) -> key.toString() to toJsonFriendly(item) },
        )
        is Iterable<*> -> JSONArray(value.map { toJsonFriendly(it) })
        is Array<*> -> JSONArray(value.map { toJsonFriendly(it) })
        else -> value
    }

    private fun Any?.asStringMap(): Map<String, Any?> =
        (this as? Map<*, *>)?.entries
            ?.associate { (key, value) -> key.toString() to value }
            ?: emptyMap()
}
