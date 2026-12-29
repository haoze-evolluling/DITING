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
import com.haoze.diting.engine.Engine
import com.haoze.diting.net.EngineAccess
import com.haoze.diting.platform.mainThreadHandler
import com.haoze.diting.platform.singleThreadExecutor
import com.haoze.diting.server.ServerDnsService
import com.haoze.diting.vpn.VpnModeProfile
import com.haoze.diting.vpn.VpnServiceApi
import org.json.JSONObject

class DataPlaneQueryService : Service() {
    private val worker = singleThreadExecutor("diting-dataplane-query")

    private val messenger = Messenger(
        mainThreadHandler { message ->
            if (message.what != MSG_QUERY) return@mainThreadHandler false
            val data = message.data
            val reply = message.replyTo
            worker.execute { runCatching { handle(data) }.fold(
                onSuccess = { send(reply, true, it, null) },
                onFailure = {
                    send(
                        reply,
                        false,
                        null,
                        it.message ?: it.javaClass.simpleName,
                        "dataPlaneQueryFailed",
                    )
                },
            ) }
            true
        },
    )

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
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
            OP_SET_MITM_HOST_SCOPE -> setMitmHostScope(args)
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
            ?: return "{\"errorCode\":\"tunnelInactive\"}"
        return engine.resolveDomain(host, ipv4)
    }

    private fun applyDnsConfig(mode: DataPlaneState.Mode, args: JSONObject): String? {
        val config = args.optString("dnsConfig")
        if (config.isBlank()) return "missingDnsConfig"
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
        val engine = profile.runtime.engine ?: return "serviceNotRunning"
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
        } ?: return "dataPlaneNotRunning"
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
        return if (refreshed) null else "notificationNotRefreshed"
    }

    private fun clearCache(mode: DataPlaneState.Mode): String? = when {
        mode != DataPlaneState.Mode.SERVER -> "clearCacheUnsupported"
        ServerDnsService.clearCache() -> null
        else -> "cacheNotCleared"
    }

    // The HTTPS inspection engine only exists in this process, so this op is
    // the only way the app process can reach it. A missing engine is the
    // stopped-tunnel answer, which the page reports as "saved only".
    private fun setMitmHostScope(args: JSONObject): String {
        val engine = mitmEngine() ?: return INACTIVE_HOST_LIST
        return engine.setMitmHostList(args.optString("content"))
    }

    private fun mitmEngine(): Engine? = EngineAccess.current(applicationContext) as? Engine

    private fun send(
        reply: Messenger?,
        ok: Boolean,
        result: String?,
        error: String?,
        errorCode: String? = null,
    ) {
        val payload = Bundle().apply {
            putBoolean(KEY_OK, ok)
            if (result != null) putString(KEY_RESULT, result)
            if (error != null) putString(KEY_ERROR, error)
            if (errorCode != null) putString(KEY_ERROR_CODE, errorCode)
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
        const val KEY_ERROR_CODE = "errorCode"

        const val OP_FLOWS = "flows"
        const val OP_DNS_LOOKUP = "dnsLookup"
        const val OP_APPLY_DNS_CONFIG = "applyDnsConfig"
        const val OP_APPLY_PAUSE = "applyPause"
        const val OP_REFRESH_NOTIFICATION = "refreshNotification"
        const val OP_CLEAR_CACHE = "clearCache"
        const val OP_SET_MITM_HOST_SCOPE = "setMitmHostScope"

        private const val EMPTY_FLOWS =
            "{\"baseSeq\":0,\"nextSeq\":0,\"total\":0,\"truncated\":false,\"sessions\":[]}"

        const val INACTIVE_HOST_LIST =
            "{\"accepted\":0,\"errors\":[],\"errorCode\":\"tunnelNotRunning\"}"
    }
}
