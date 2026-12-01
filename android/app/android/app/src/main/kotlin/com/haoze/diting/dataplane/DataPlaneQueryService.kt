package com.haoze.diting.dataplane

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.util.Log
import com.haoze.diting.control.BlockPauseLink
import com.haoze.diting.net.EngineAccess
import com.haoze.diting.platform.mainThreadHandler
import com.haoze.diting.platform.singleThreadExecutor
import com.haoze.diting.server.ServerDnsService
import com.haoze.diting.vpn.VpnModeProfile
import com.haoze.diting.vpn.VpnServiceApi
import org.json.JSONObject

/**
 * 数据面进程内的实时查询服务。
 *
 * 只处理「必须拿到运行中引擎实例」的请求（连接流、经内核解析、应用 DNS 配置、
 * 暂停状态、刷新通知）。状态轮询走 [DataPlaneState] 的状态文件，不经过这里。
 *
 * 主进程侧的 [DataPlaneClient] 按需绑定、拿到结果即解绑；服务本身不做常驻工作，
 * 也不会因为被绑定而额外启动一个数据面进程（客户端先检查状态）。
 */
class DataPlaneQueryService : Service() {
    private val worker = singleThreadExecutor("diting-dataplane-query")

    private val messenger = Messenger(
        mainThreadHandler { message ->
            if (message.what != MSG_QUERY) return@mainThreadHandler false
            val data = message.data
            val reply = message.replyTo
            worker.execute { runCatching { handle(data) }.fold(
                onSuccess = { send(reply, true, it, null) },
                onFailure = { send(reply, false, null, it.message ?: it.javaClass.simpleName) },
            ) }
            true
        },
    )

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 只支持绑定式调用；被显式 start 时立即退出，避免常驻。
        stopSelf(startId)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun handle(data: Bundle?): String? {
        val op = data?.getString(KEY_OP).orEmpty()
        val mode = DataPlaneState.Mode.fromWire(data?.getString(KEY_MODE))
            ?: DataPlaneState.Mode.NORMAL
        val args = runCatching { JSONObject(data?.getString(KEY_ARGS).orEmpty()) }
            .getOrDefault(JSONObject())
        return when (op) {
            OP_FLOWS -> flows(args)
            OP_DNS_LOOKUP -> dnsLookup(args)
            OP_APPLY_DNS_CONFIG -> applyDnsConfig(mode, args)
            OP_APPLY_PAUSE -> applyPause(mode, args)
            OP_REFRESH_NOTIFICATION -> refreshNotification(mode)
            OP_CLEAR_CACHE -> clearCache(mode)
            else -> throw IllegalArgumentException("unknown op: $op")
        }
    }

    private fun flows(args: JSONObject): String? {
        val since = args.optLong("sinceSeq", 0L)
        val limit = args.optLong("limit", 0L)
        return EngineAccess.current(applicationContext)?.flowSnapshot(since, limit) ?: EMPTY_FLOWS
    }

    private fun dnsLookup(args: JSONObject): String {
        val host = args.optString("domain")
        val ipv4 = args.optBoolean("ipv4", true)
        val engine = EngineAccess.current(applicationContext)
            ?: return "{\"error\":\"隧道未运行，无法经内核解析（可用系统解析）\"}"
        return engine.resolveDomain(host, ipv4)
            ?: "{\"error\":\"隧道解析未返回结果\"}"
    }

    private fun applyDnsConfig(mode: DataPlaneState.Mode, args: JSONObject): String? {
        val config = args.optString("dnsConfig")
        if (config.isBlank()) return "缺少 DNS 配置"
        val context = applicationContext
        return when (mode) {
            DataPlaneState.Mode.NORMAL -> applyProfile(context, VpnModeProfile.NORMAL, config)
            DataPlaneState.Mode.EXPRESS -> applyProfile(context, VpnModeProfile.EXPRESS, config)
            DataPlaneState.Mode.SERVER -> null
        }
    }

    private fun applyProfile(
        context: Context,
        profile: VpnModeProfile,
        config: String,
    ): String? {
        val engine = profile.runtime.engine ?: return "服务未运行"
        engine.applyDNSConfig(config)
        profile.startConfig.rememberConfig(context, config)
        VpnServiceApi.refreshNotification(context, profile)
        return null
    }

    private fun applyPause(mode: DataPlaneState.Mode, args: JSONObject): String? {
        val engine = when (mode) {
            DataPlaneState.Mode.NORMAL -> VpnModeProfile.NORMAL.runtime.engine
            DataPlaneState.Mode.EXPRESS -> VpnModeProfile.EXPRESS.runtime.engine
            DataPlaneState.Mode.SERVER -> ServerDnsService.engineForDiagnostics()
        } ?: return "数据面未运行"
        // 暂停值由主进程（UI/自动化）提供，避免数据面进程读到过期的偏好缓存。
        if (args.has("pausedUntil") || args.has("allowlistOnly")) {
            engine.setBlockPause(args.optLong("pausedUntil", 0L))
            engine.setAllowlistOnly(args.optBoolean("allowlistOnly", false))
        } else {
            BlockPauseLink.applyTo(applicationContext, engine)
        }
        return null
    }

    private fun refreshNotification(mode: DataPlaneState.Mode): String? {
        val refreshed = when (mode) {
            DataPlaneState.Mode.NORMAL ->
                VpnServiceApi.refreshNotification(applicationContext, VpnModeProfile.NORMAL)
            DataPlaneState.Mode.EXPRESS ->
                VpnServiceApi.refreshNotification(applicationContext, VpnModeProfile.EXPRESS)
            else -> false
        }
        return if (refreshed) null else "通知未刷新"
    }

    private fun clearCache(mode: DataPlaneState.Mode): String? = when {
        mode != DataPlaneState.Mode.SERVER -> "该模式不支持清空缓存"
        ServerDnsService.clearCache() -> null
        else -> "缓存未清空"
    }

    private fun send(reply: Messenger?, ok: Boolean, result: String?, error: String?) {
        val payload = Bundle().apply {
            putBoolean(KEY_OK, ok)
            if (result != null) putString(KEY_RESULT, result)
            if (error != null) putString(KEY_ERROR, error)
        }
        runCatching {
            reply?.send(Message.obtain(null, MSG_RESULT).apply { data = payload })
        }.onFailure { Log.w(TAG, "query reply failed", it) }
    }

    companion object {
        private const val TAG = "DataPlaneQueryService"

        const val MSG_QUERY = 1
        const val MSG_RESULT = 2
        const val KEY_OP = "op"
        const val KEY_MODE = "mode"
        const val KEY_ARGS = "args"
        const val KEY_OK = "ok"
        const val KEY_RESULT = "result"
        const val KEY_ERROR = "error"

        const val OP_FLOWS = "flows"
        const val OP_DNS_LOOKUP = "dnsLookup"
        const val OP_APPLY_DNS_CONFIG = "applyDnsConfig"
        const val OP_APPLY_PAUSE = "applyPause"
        const val OP_REFRESH_NOTIFICATION = "refreshNotification"
        const val OP_CLEAR_CACHE = "clearCache"

        private const val EMPTY_FLOWS =
            "{\"baseSeq\":0,\"nextSeq\":0,\"total\":0,\"truncated\":false,\"sessions\":[]}"
    }
}
