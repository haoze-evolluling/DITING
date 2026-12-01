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
import org.json.JSONArray
import org.json.JSONObject

/**
 * 数据面运行状态的跨进程契约。
 *
 * 只有 `:dataplane` 进程写；任何进程都可以读。状态落在
 * `filesDir/dataplane/state-<mode>.json`，原子替换，读取时校验 pid 仍存活，
 * 因此不会出现「进程已死但界面显示运行中」的僵尸状态。
 *
 * 为什么不用 SharedPreferences：多进程下每个进程各有一份缓存，两个进程写同一个
 * key 会互相覆盖，跨进程读取也可能拿到旧值。
 */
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

    private val writeLock = Any()

    private val ACTIVE_KEYS = listOf(
        "running",
        "starting",
        "stopping",
        "restarting",
        "reclaiming",
    )

    /** 进程内监听器，由广播驱动；只在注册进程生效。 */
    private val listeners = CopyOnWriteSet<() -> Unit>()
    private var receiverRegistered = false

    fun publish(
        context: Context,
        mode: Mode,
        detail: Map<String, Any?>,
        startConfig: Map<String, Any?>? = null,
    ) {
        val app = context.applicationContext
        // 读取旧状态、合并 startConfig、写回必须是一个整体：统计心跳线程与
        // 主线程可能同时发布，分开做会把刚写进去的 startConfig 覆盖回旧值。
        val changed = synchronized(writeLock) {
            val previous = read(app, mode)
            // startConfig 是增量：只覆盖本次给出的字段，其余沿用上一次的值，
            // 这样状态迁移（例如只更新 preferRoot）不会丢掉最近一次 DNS 配置。
            val mergedStart = readStartConfig(app, mode).orEmpty() + startConfig.orEmpty()
            val envelope = buildEnvelope(mode, detail, mergedStart)
            writeLocked(app, mode, envelope)
            signature(previous) != signature(envelope)
        }
        if (changed) {
            app.sendBroadcast(Intent(ACTION_CHANGED).setPackage(app.packageName))
        }
    }

    /** 只刷新统计/速率：不触发广播，避免 1Hz 广播。 */
    fun publishStats(context: Context, mode: Mode, detail: Map<String, Any?>) {
        val app = context.applicationContext
        synchronized(writeLock) {
            val startConfig = readStartConfig(app, mode)
            writeLocked(app, mode, buildEnvelope(mode, detail, startConfig))
        }
    }

    /**
     * 对外状态。
     *
     * 文件里的 `running` 是写入时刻的快照；如果数据面进程已经被杀，这里把
     * 运行相关字段折算成 false，避免界面读到「僵尸运行中」。
     */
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

    /** 流量速率；数据面没在跑时返回全零，并保留 `running` 语义。 */
    fun rates(context: Context, mode: Mode): Map<String, Any?> {
        val detail = detail(context, mode)
        @Suppress("UNCHECKED_CAST")
        val rates = detail["rates"] as? Map<String, Any?>
        if (rates != null) return rates
        return mapOf(
            "running" to (detail["running"] == true),
            "txBps" to 0L,
            "rxBps" to 0L,
        )
    }

    fun startConfig(context: Context, mode: Mode): Map<String, Any?>? =
        readStartConfig(context.applicationContext, mode)

    /** 是否真的在运行：pid 存活才算。 */
    fun isRunning(context: Context, mode: Mode): Boolean {
        val app = context.applicationContext
        return isLiveEnvelope(app, read(app, mode))
    }

    private fun isLiveEnvelope(context: Context, envelope: Map<String, Any?>): Boolean {
        if (envelope[KEY_RUNNING] != true) return false
        val pid = (envelope[KEY_PID] as? Number)?.toInt() ?: return false
        // 注意：这里不能用 /proc/<pid>，release 构建下同 UID 的兄弟进程互相不可见。
        return pid > 0 && ProcessLiveness.isAlive(context, pid)
    }

    fun isRunning(context: Context, vararg modes: Mode): Boolean =
        modes.any { isRunning(context, it) }

    /** 清除某个模式的状态（只在确认数据面进程结束、且不会马上重写时使用）。 */
    fun clear(context: Context, mode: Mode) {
        val app = context.applicationContext
        synchronized(writeLock) {
            stateFile(app, mode).delete()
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
        val file = stateFile(context, mode)
        if (!file.isFile) return emptyMap()
        // 不做 mtime/size 缓存：状态每秒都会刷新，而同一秒内「长度相同、内容不同」
        // 的两次写入会让缓存命中旧值，宁可多读一个 1~2 KB 的小文件。
        return runCatching {
            JSONObject(file.readText(Charsets.UTF_8)).toMap()
        }.onFailure {
            Log.w(TAG, "read state failed for ${mode.wire}", it)
        }.getOrDefault(emptyMap())
    }

    private fun readStartConfig(context: Context, mode: Mode): Map<String, Any?>? {
        val raw = read(context, mode)[KEY_START_CONFIG]
        val map = raw.asStringMap()
        return map.takeIf { it.isNotEmpty() }
    }

    /** 调用方必须持有 [writeLock]。 */
    private fun writeLocked(context: Context, mode: Mode, envelope: Map<String, Any?>) {
        runCatching {
            val directory = File(context.filesDir, DIR).apply { mkdirs() }
            val target = File(directory, "state-${mode.wire}.json")
            val temp = File(directory, "state-${mode.wire}.json.tmp")
            FileOutputStream(temp).use { out ->
                out.write(JSONObject(envelope.toJsonFriendly()).toString().toByteArray())
                out.flush()
                out.fd.sync()
            }
            if (!temp.renameTo(target)) {
                target.delete()
                if (!temp.renameTo(target)) {
                    temp.delete()
                    return
                }
            }
        }.onFailure {
            // 状态文件写失败不应影响数据面本身；读取方会退回「未运行」。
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
