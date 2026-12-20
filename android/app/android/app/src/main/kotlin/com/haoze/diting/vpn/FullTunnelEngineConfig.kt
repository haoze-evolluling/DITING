package com.haoze.diting.vpn

import android.content.Context
import android.util.Log
import com.haoze.diting.control.BlockPauseLink
import com.haoze.diting.core.rule.RuleDataset
import com.haoze.diting.engine.Engine
import com.haoze.diting.engine.OutboundProxyStatusCallback
import com.haoze.diting.log.EngineDataPlane
import com.haoze.diting.log.EngineLogCallbacks
import com.haoze.diting.log.PackageUids
import com.haoze.diting.log.RequestStats
import com.haoze.diting.log.RuntimeEventLog
import com.haoze.diting.proxy.OutboundProxyBridge
import com.haoze.diting.proxy.OutboundProxyScope
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal object FullTunnelEngineConfig {
    private const val MITM_DIR = "go-mitm"

    const val KEY_HTTPS_HOST_SCOPE = "https_host_scope"

    fun configure(
        context: Context,
        dataset: RuleDataset,
        engine: Engine,
        args: TunnelStartArgs,
        blockIpv6: Boolean,
        preferIpv6: Boolean,
        logMode: String,
        httpsBypassRules: Set<String>,
        dnsOnly: Boolean,
        logTag: String,
    ): EngineDataPlane {
        if (!dnsOnly) {
            val proxyError = engine.configureOutboundProxy(
                OutboundProxyScope.resolve(
                    context,
                    args.proxyJson.ifBlank { VpnPlanNative.startDefaults.outboundProxy },
                ),
            )
            if (proxyError.isNotBlank()) {
                OutboundProxyBridge.publishStatus(context, "error", proxyError)
            }
            require(proxyError.isBlank()) { proxyError }
            engine.setOutboundProxyStatusCallback(object : OutboundProxyStatusCallback {
                override fun onOutboundProxyStatus(state: String, message: String) {
                    OutboundProxyBridge.publishStatus(context, state, message)
                }
            })
        }
        engine.applyDNSConfig(args.dnsConfig)
        RequestStats.reset()
        val logDatabase = dataset.logsDatabase()
        EngineLogCallbacks.attach(engine, context, logDatabase, logMode)
        engine.setFilterDNS(true)
        if (!dnsOnly) {
            engine.setBlockIpv6(blockIpv6)
            engine.setPreferIpv6(preferIpv6)
        }
        BlockPauseLink.applyTo(context, engine)

        val plane = EngineDataPlane(context, logMode, logDatabase)
        try {
            plane.attachResolvers(engine)
            plane.attachBootstrap(engine)
            plane.attachCacheMirror(engine)
            if (!dnsOnly) {
                plane.attachTraffic(engine)
                plane.attachHttp(engine)
                configurePerApp(
                    context = context,
                    engine = engine,
                    args = args,
                    httpsBypassRules = httpsBypassRules,
                    logTag = logTag,
                )
            }
        } catch (t: Throwable) {
            runCatching { plane.close() }
            throw t
        }
        return plane
    }

    private fun configurePerApp(
        context: Context,
        engine: Engine,
        args: TunnelStartArgs,
        httpsBypassRules: Set<String>,
        logTag: String,
    ) {
        val blockedUidCsv = PackageUids.csv(context, args.blockedPackages)
        if (blockedUidCsv.isNotEmpty()) {
            engine.setBlockedUIDs(blockedUidCsv)
        }

        if (args.inspectionEnabled) {
            val mitmDir = File(context.filesDir, MITM_DIR).apply { mkdirs() }
            val caPem = runCatching { engine.startStackMitm(mitmDir.absolutePath) }
                .getOrDefault("")
            if (caPem.isBlank()) {
                Log.w(logTag, "startStackMitm produced no CA; HTTPS inspection stays off")
            } else {
                engine.setMitmAllowedUIDs(PackageUids.csv(context, args.inspectionPackages))
                if (httpsBypassRules.isNotEmpty()) {
                    engine.setHttpsBypassRules(httpsBypassRules.joinToString("\n"))
                }
                applyHostScope(context, engine, logTag)
                engine.setMitmMemoryPressure(MitmMemoryPressure.NORMAL)
                engine.setFilterHttp3(true)
            }
        } else {
            engine.setMitmAllowedUIDs("")
        }
    }

    private fun applyHostScope(context: Context, engine: Engine, logTag: String) {
        val scope = context.getSharedPreferences(VpnRuntime.NORMAL_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_HTTPS_HOST_SCOPE, null)
            .orEmpty()
        if (scope.isBlank()) return
        val outcome = runCatching { engine.setMitmHostList(scope) }
            .getOrElse { error ->
                reportHostScope("host scope rejected: ${error.message}", logTag)
                return
            }
        val document = runCatching { JSONObject(outcome) }.getOrNull()
            ?: return reportHostScope("host scope rejected by engine: $outcome", logTag)
        document.optString("error").takeIf { it.isNotBlank() }?.let { error ->
            return reportHostScope("host scope rejected: $error", logTag)
        }
        val errors = document.optJSONArray("errors").orEmptyEntries()
        if (errors.isNotEmpty()) {
            reportHostScope(
                "host scope accepted ${document.optInt("accepted", 0)} rules, " +
                    "rejected ${errors.size}: ${errors.joinToString("; ")}",
                logTag,
            )
        }
    }

    private fun JSONArray?.orEmptyEntries(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }
    }

    private fun reportHostScope(message: String, logTag: String) {
        Log.w(logTag, message)
        RuntimeEventLog.warn("vpn", "mitm.host_scope", "detail" to message)
    }
}
