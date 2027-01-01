package com.haoze.diting.server

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.haoze.diting.R
import com.haoze.diting.control.BlockPauseLink
import com.haoze.diting.core.rule.EngineRuleLoader
import com.haoze.diting.core.rule.RuleDataset
import com.haoze.diting.dataplane.DataPlaneState
import com.haoze.diting.engine.Engine
import com.haoze.diting.log.DnsLogWriter
import com.haoze.diting.log.EngineDataPlane
import com.haoze.diting.log.EngineLogCallbacks
import com.haoze.diting.log.AutoCleanupServiceLoop
import com.haoze.diting.log.RuntimeEventLog
import com.haoze.diting.platform.reason
import com.haoze.diting.platform.singleThreadExecutor
import com.haoze.diting.platform.singleThreadScheduledExecutor
import com.haoze.diting.tile.QuickSettingsTileUpdater
import com.haoze.diting.vpn.VpnServiceForeground
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

class ServerDnsService : Service() {
    private val worker = singleThreadExecutor("diting-server-engine")

    @Volatile
    private var monitor: ScheduledExecutorService? = null

    @Volatile
    private var monitorTask: ScheduledFuture<*>? = null

    private val restartLock = Any()
    private var restartTask: ScheduledFuture<*>? = null
    private var restartInProgress = false

    @Volatile
    private var engine: Engine? = null

    @Volatile
    private var dataPlane: EngineDataPlane? = null

    @Volatile
    private var dnsConfig: String? = null

    @Volatile
    private var stopRequested = false

    @Volatile
    private var restartAttempts = 0

    @Volatile
    private var lastError: String? = null

    @Volatile
    private var preferRootSetting: Boolean = false

    @Volatile
    private var localTakeoverSetting: Boolean = false

    @Volatile
    private var blockDotSetting: Boolean = true

    @Volatile
    private var listenPortSetting: Int = ServerPorts.INTERNAL_PORT

    @Volatile
    private var localTakeoverActive: Boolean = false

    @Volatile
    private var ipv6NatActive: Boolean = false

    @Volatile
    private var localIpv6Bypass: Boolean = false

    @Volatile
    private var ipv6CheckAt: Long = 0L

    @Volatile
    private var vpnRefreshUid: Int = Int.MIN_VALUE

    @Volatile
    private var vpnRefreshAt: Long = 0L

    override fun onCreate() {
        super.onCreate()
        live = this
        VpnServiceForeground.createChannel(
            this,
            ServerNotification.CHANNEL_ID,
            getString(R.string.server_channel_name),
            getString(R.string.server_channel_description),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRequested = true
                cancelRestart()
                ServerProcessState.stopping()
                publishState(notifyBar = true)
                worker.execute { stopInternal(stopSelf = true) }
                return START_NOT_STICKY
            }
            ACTION_RELOAD_RULES -> {
                worker.execute { reloadRules() }
                return START_NOT_STICKY
            }
            ACTION_APPLY_CONFIG -> {
                val config = intent.getStringExtra(EXTRA_DNS_CONFIG)
                if (!config.isNullOrBlank()) {
                    worker.execute { applyConfig(config) }
                }
                return START_STICKY
            }
        }

        val config = intent?.getStringExtra(EXTRA_DNS_CONFIG)
            ?.takeIf { it.isNotBlank() }
            ?: (DataPlaneState.startConfig(this, DataPlaneState.Mode.SERVER)
                ?.get("dnsConfig") as? String)
            ?: ServerPreference.lastDnsConfig(this)
        if (config.isNullOrBlank()) {
            fail(getString(R.string.server_dns_config_missing))
            return START_NOT_STICKY
        }
        if (engine != null && ServerProcessState.running) {
            worker.execute { applyConfig(config) }
            return START_STICKY
        }
        if (!startForegroundNow(ServerNotification.text(this))) {
            fail(getString(R.string.server_start_failed))
            return START_NOT_STICKY
        }
        val preferRoot = flag(intent, EXTRA_PREFER_ROOT, ServerPreference.preferRoot(this))
        val localTakeover = flag(intent, EXTRA_LOCAL_TAKEOVER, ServerPreference.localTakeover(this))
        val blockDot = flag(intent, EXTRA_BLOCK_DOT, ServerPreference.blockDot(this))
        val rawPort = if (intent?.hasExtra(EXTRA_PORT) == true) {
            intent.getIntExtra(EXTRA_PORT, ServerPorts.INTERNAL_PORT)
        } else {
            ServerPreference.port(this, preferRoot)
        }
        val listenPort = ServerPorts.normalize(rawPort, preferRoot)
        stopRequested = false
        restartAttempts = 0
        preferRootSetting = preferRoot
        localTakeoverSetting = preferRoot && localTakeover
        blockDotSetting = blockDot
        listenPortSetting = listenPort
        ServerPreference.setPreferRoot(this, preferRoot)
        ServerPreference.setLocalTakeover(this, localTakeoverSetting)
        ServerPreference.setBlockDot(this, blockDotSetting)
        ServerPreference.setPort(this, listenPort)
        ServerProcessState.begin(preferRoot, localTakeoverSetting, listenPort)
        publishState(notifyBar = false)
        worker.execute { launch(config, preferRoot) }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopRequested = true
        ServerPortRedirect.clear()
        cancelRestart()
        monitorTask?.cancel(false)
        monitorTask = null
        monitor?.shutdownNow()
        monitor = null
        stopEngine()
        if (live === this) live = null
        worker.shutdown()
        super.onDestroy()
    }

    private fun launch(config: String, preferRoot: Boolean) {
        RuntimeEventLog.info("server", "service.start")
        try {
            if (stopRequested) {
                stopInternal(stopSelf = true)
                return
            }
            ServerPortRedirect.reconcile(this)
            val current = Engine()
            engine = current
            configureEngine(current, config)
            if (stopRequested) {
                stopEngine()
                return
            }
            val serving = startServing(current, preferRoot)
            localTakeoverActive = serving.localTakeover
            ipv6NatActive = serving.ipv6Nat
            localIpv6Bypass = localTakeoverActive && !ipv6NatActive &&
                LocalDnsIpv6.activeNetworkUsesIpv6Dns(this)
            if (localIpv6Bypass) {
                RuntimeEventLog.warn("server", "local_takeover.ipv6_bypass")
            }
            dnsConfig = config
            ServerProcessState.ready(
                root = serving.rooted,
                port = serving.port,
                addresses = listOf("0.0.0.0:${serving.port}"),
                pid = Process.myPid().toLong(),
                localTakeover = localTakeoverActive,
                localIpv6Bypass = localIpv6Bypass,
            )
            publishState(notifyBar = false)
            AutoCleanupServiceLoop.acquire(this, AutoCleanupServiceLoop.OWNER_SERVER)
            startMonitor()
            publishState(notifyBar = true)
            Log.i(TAG, "server DNS listening on 0.0.0.0:${serving.port}")
        } catch (t: Throwable) {
            Log.e(TAG, "server DNS failed", t)
            RuntimeEventLog.error(
                "server",
                "service.fail",
                "error" to t.reason(),
            )
            stopEngine()
            fail(t.message ?: getString(R.string.server_start_failed))
        }
    }

    private fun flag(intent: Intent?, extra: String, fallback: Boolean): Boolean =
        intent?.getBooleanExtra(extra, fallback) ?: fallback

    private data class Serving(
        val rooted: Boolean,
        val port: Int,
        val localTakeover: Boolean,
        val ipv6Nat: Boolean,
    )

    private fun startServing(current: Engine, preferRoot: Boolean): Serving {
        val listenPort = listenPortSetting
        // 配置端口本身可以绑定时直接监听它，只有特权端口才借道 1053 由 Root 脚本转发，
        // 否则自定义端口在 Root 下依然会去抢 1053，被别的程序占用时启动失败。
        val enginePort = ServerPorts.enginePortFor(listenPort)
        val localPort = ServerPorts.localPortFor(enginePort)
        val needsLanRedirect = preferRoot && listenPort != enginePort
        val needsLocal = preferRoot && localTakeoverSetting
        val redirect = if (needsLanRedirect || needsLocal) {
            applyPortRedirect(listenPort)
        } else {
            ServerPortRedirect.Result(lan = false, local = false)
        }
        val lanRedirected = needsLanRedirect && redirect.lan
        current.startStandalone(enginePort, localPort)
        val port = if (lanRedirected) listenPort else enginePort
        val rooted = preferRoot && (lanRedirected || (needsLocal && redirect.local))
        return Serving(
            rooted = rooted,
            port = port,
            localTakeover = redirect.local,
            ipv6Nat = redirect.ipv6Nat,
        )
    }

    private fun applyPortRedirect(listenPort: Int): ServerPortRedirect.Result {
        val enginePort = ServerPorts.enginePortFor(listenPort)
        val applied = ServerPortRedirect.apply(
            context = this,
            publicPort = listenPort,
            port = enginePort,
            localPort = ServerPorts.localPortFor(enginePort),
            appUid = applicationInfo.uid,
            vpnUid = VpnOwner.activeUid(this),
            localTakeover = localTakeoverSetting,
            blockDot = blockDotSetting,
        )
        if (!applied.lan) {
            if (listenPort >= ServerPorts.MIN_UNPRIVILEGED_PORT) {
                Log.w(TAG, "root 授权不可用，改为直接监听端口 $listenPort")
            } else {
                Log.w(TAG, "root 授权不可用，回退到端口 ${ServerPorts.INTERNAL_PORT}")
            }
        }
        if (localTakeoverSetting && !applied.local) {
            Log.w(TAG, "本机 DNS 接管未生效，继续只提供局域网 DNS")
            RuntimeEventLog.warn("server", "local_takeover.fail")
        }
        return applied
    }

    private fun configureEngine(current: Engine, config: String) {
        current.applyDNSConfig(config)
        val logMode = getSharedPreferences(RuleDataset.SERVER.prefsName(), MODE_PRIVATE)
            .getString(KEY_LOG_MODE, DnsLogWriter.MODE_ALL)
            ?: DnsLogWriter.MODE_ALL
        val database = RuleDataset.SERVER.logsDatabase()
        val plane = EngineDataPlane(applicationContext, logMode, database)
        dataPlane = plane
        EngineLogCallbacks.attach(
            current,
            applicationContext,
            database,
            logMode,
            plane.tableWriters,
        )
        plane.attachResolvers(current)
        plane.attachBootstrap(current)
        plane.attachCacheMirror(current)

        current.setFilterDNS(true)
        current.setBlockIpv6(false)
        BlockPauseLink.applyTo(this, current)
        EngineRuleLoader.apply(this, current, RuleDataset.SERVER, TAG)
    }

    private fun applyConfig(config: String) {
        val current = engine ?: return
        if (stopRequested || !ServerProcessState.running) return
        try {
            current.applyDNSConfig(config)
            dnsConfig = config
            publishState(notifyBar = false)
            reloadRules()
        } catch (t: Throwable) {
            Log.w(TAG, "apply DNS config failed", t)
            lastError = t.reason()
        }
    }

    private fun reloadRules() {
        val current = engine ?: return
        if (stopRequested || !ServerProcessState.running) return
        runCatching {
            EngineRuleLoader.apply(this, current, RuleDataset.SERVER, TAG)
        }.onFailure {
            Log.w(TAG, "rule reload failed; keeping previous rules", it)
            RuntimeEventLog.warn(
                "server",
                "rule.reload_fail",
                "error" to it.reason(),
            )
        }
    }

    private fun startMonitor() {
        val scheduler = monitor
            ?: singleThreadScheduledExecutor("diting-server-monitor").also { monitor = it }
        monitorTask?.cancel(false)
        monitorTask = scheduler.scheduleWithFixedDelay(
            { checkEngine() },
            MONITOR_INTERVAL_MS,
            MONITOR_INTERVAL_MS,
            TimeUnit.MILLISECONDS,
        )
    }

    private fun checkEngine() {
        if (stopRequested) return
        val current = engine ?: return
        refreshVpnExemption()
        refreshLocalIpv6Bypass()
        if (current.isRunning()) return
        if (restartPending()) return
        val message = lastError ?: getString(R.string.server_engine_exited)
        if (!ServerPreference.autoRestart(this) ||
            restartAttempts >= MAX_AUTO_RESTARTS
        ) {
            stopEngine()
            fail(message)
            return
        }
        restartAttempts += 1
        val delay = (RESTART_BASE_DELAY_MS shl (restartAttempts - 1))
            .coerceAtMost(RESTART_MAX_DELAY_MS)
        val previous = ServerProcessState.snapshot()
        val previousRoot = previous["root"] == true
        val previousPort = (previous["port"] as? Number)?.toInt()
            ?: ServerPortRedirect.INTERNAL_PORT
        val previousLocal = previous["localTakeover"] == true
        ServerProcessState.restarting(message, previousRoot, previousPort, previousLocal)
        publishState(notifyBar = true)
        val config = dnsConfig
            ?: (DataPlaneState.startConfig(this, DataPlaneState.Mode.SERVER)
                ?.get("dnsConfig") as? String)
            ?: ServerPreference.lastDnsConfig(this)
        if (config.isNullOrBlank()) {
            stopEngine()
            fail(message)
            return
        }
        val scheduler = monitor ?: return
        synchronized(restartLock) {
            if (restartInProgress || restartTask?.isDone == false) return
            restartTask = runCatching {
                scheduler.schedule(
                    {
                        val shouldRun = synchronized(restartLock) {
                            restartTask = null
                            if (stopRequested) {
                                false
                            } else {
                                restartInProgress = true
                                true
                            }
                        }
                        if (!shouldRun) return@schedule
                        val submitted = runCatching {
                            worker.execute {
                                try {
                                    restartEngine(config, previousRoot)
                                } finally {
                                    synchronized(restartLock) { restartInProgress = false }
                                }
                            }
                        }.isSuccess
                        if (!submitted) {
                            synchronized(restartLock) { restartInProgress = false }
                        }
                    },
                    delay,
                    TimeUnit.MILLISECONDS,
                )
            }.getOrNull()
        }
    }

    private fun restartPending(): Boolean = synchronized(restartLock) {
        restartInProgress || restartTask?.isDone == false
    }

    private fun cancelRestart() {
        synchronized(restartLock) {
            restartTask?.cancel(false)
            restartTask = null
            restartInProgress = false
        }
    }

    private fun restartEngine(config: String, previousRoot: Boolean) {
        if (stopRequested) return
        val previousEngine = engine
        if (previousEngine?.isRunning() == true) return
        val previousPlane = dataPlane
        dataPlane = null
        runCatching { previousPlane?.close() }
        runCatching { previousEngine?.stop() }
        runCatching { previousEngine?.close() }
        if (stopRequested) return
        try {
            val next = Engine()
            engine = next
            configureEngine(next, config)
            if (stopRequested) {
                stopEngine()
                return
            }
            val serving = startServing(next, previousRoot)
            if (stopRequested) {
                stopEngine()
                return
            }
            localTakeoverActive = serving.localTakeover
            ipv6NatActive = serving.ipv6Nat
            ipv6CheckAt = 0L
            localIpv6Bypass = localTakeoverActive && !ipv6NatActive &&
                LocalDnsIpv6.activeNetworkUsesIpv6Dns(this@ServerDnsService)
            ServerProcessState.ready(
                root = serving.rooted,
                port = serving.port,
                addresses = listOf("0.0.0.0:${serving.port}"),
                pid = Process.myPid().toLong(),
                localTakeover = localTakeoverActive,
                localIpv6Bypass = localIpv6Bypass,
            )
            AutoCleanupServiceLoop.acquire(this, AutoCleanupServiceLoop.OWNER_SERVER)
            publishState(notifyBar = true)
        } catch (t: Throwable) {
            lastError = t.reason()
        }
    }

    private fun refreshVpnExemption() {
        if (!preferRootSetting || !localTakeoverSetting || !localTakeoverActive) return
        if (!ServerProcessState.running) return
        val vpnUid = VpnOwner.activeUid(this)
        if (vpnUid == ServerPortRedirect.currentVpnUid()) return
        val now = SystemClock.elapsedRealtime()
        if (vpnUid == vpnRefreshUid && now - vpnRefreshAt < VPN_REFRESH_RETRY_MS) return
        vpnRefreshUid = vpnUid
        vpnRefreshAt = now
        RuntimeEventLog.info("server", "local_takeover.vpn_change", "uid" to vpnUid.toString())
        val applied = applyPortRedirect(listenPortSetting)
        ipv6NatActive = applied.ipv6Nat
        ipv6CheckAt = 0L
        if (applied.local != localTakeoverActive) {
            localTakeoverActive = applied.local
            if (!localTakeoverActive) localIpv6Bypass = false
            ServerProcessState.updateLocalTakeover(applied.local)
            publishState(notifyBar = false)
        }
        if (!applied.lan) {
            Log.w(TAG, "VPN 变化后重新安装端口重定向失败")
            RuntimeEventLog.error("server", "local_takeover.reapply_fail")
        }
    }

    private fun refreshLocalIpv6Bypass() {
        if (!localTakeoverActive) {
            if (localIpv6Bypass) {
                localIpv6Bypass = false
                ServerProcessState.updateLocalIpv6Bypass(false)
                publishState(notifyBar = false)
            }
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - ipv6CheckAt < IPV6_CHECK_INTERVAL_MS) return
        ipv6CheckAt = now
        val bypass = !ipv6NatActive && LocalDnsIpv6.activeNetworkUsesIpv6Dns(this)
        if (bypass == localIpv6Bypass) return
        localIpv6Bypass = bypass
        ServerProcessState.updateLocalIpv6Bypass(bypass)
        if (bypass) {
            RuntimeEventLog.warn("server", "local_takeover.ipv6_bypass")
        } else {
            RuntimeEventLog.info("server", "local_takeover.ipv6_bypass_cleared")
        }
        publishState(notifyBar = false)
    }

    private fun stopInternal(stopSelf: Boolean) {
        stopRequested = true
        cancelRestart()
        monitorTask?.cancel(false)
        monitorTask = null
        ServerPortRedirect.clear()
        localTakeoverActive = false
        ipv6NatActive = false
        localIpv6Bypass = false
        stopEngine()
        if (stopSelf) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            ServerProcessState.stopped()
            publishState(notifyBar = false)
            stopSelf()
        } else {
            ServerProcessState.stopped()
            publishState(notifyBar = true)
        }
    }

    private fun stopEngine() {
        cancelRestart()
        monitorTask?.cancel(false)
        monitorTask = null
        AutoCleanupServiceLoop.release(AutoCleanupServiceLoop.OWNER_SERVER)
        val plane = dataPlane
        dataPlane = null
        val current = engine
        engine = null
        dnsConfig = null
        if (plane == null && current == null) return
        val release = Runnable {
            runCatching { plane?.close() }
            runCatching { current?.stop() }
            runCatching { current?.close() }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Thread(release, "diting-server-teardown").start()
        } else {
            release.run()
        }
    }

    private fun fail(message: String) {
        lastError = message
        ServerPortRedirect.clear()
        localTakeoverActive = false
        ipv6NatActive = false
        localIpv6Bypass = false
        stopEngine()
        stopForeground(STOP_FOREGROUND_REMOVE)
        ServerProcessState.failed(
            message,
            root = false,
            port = listenPortSetting,
            localTakeover = false,
        )
        publishState(notifyBar = false)
        stopSelf()
    }

    private fun publishState(notifyBar: Boolean) {
        val startConfig = mutableMapOf<String, Any?>(
            "preferRoot" to preferRootSetting,
            "localTakeover" to localTakeoverSetting,
            "blockDot" to blockDotSetting,
            "port" to listenPortSetting,
        )
        dnsConfig?.takeIf { it.isNotBlank() }?.let { startConfig["dnsConfig"] = it }
        ServerProcessState.publish(this, startConfig)
        if (notifyBar) {
            runCatching {
                getSystemService(android.app.NotificationManager::class.java)
                    .notify(
                        ServerNotification.NOTIFICATION_ID,
                        ServerNotification.build(this, ServerNotification.text(this)),
                    )
            }.onFailure { Log.w(TAG, "Failed to update server notification", it) }
        }
        QuickSettingsTileUpdater.requestTileUpdate(this)
    }

    private fun startForegroundNow(text: String): Boolean {
        val error = VpnServiceForeground.promote(
            this,
            ServerNotification.NOTIFICATION_ID,
            ServerNotification.build(this, text),
        )
        if (error == null) return true
        Log.e(TAG, "Failed to promote server foreground notification", error)
        return false
    }

    companion object {
        private const val TAG = "ServerDnsService"
        private const val KEY_LOG_MODE = "dns_log_mode"
        private const val MONITOR_INTERVAL_MS = 1_000L
        private const val VPN_REFRESH_RETRY_MS = 10_000L
        private const val IPV6_CHECK_INTERVAL_MS = 5_000L
        private const val MAX_AUTO_RESTARTS = 5
        private const val RESTART_BASE_DELAY_MS = 1_500L
        private const val RESTART_MAX_DELAY_MS = 30_000L
        const val ACTION_START = "com.haoze.diting.server.START"
        const val ACTION_STOP = "com.haoze.diting.server.STOP"
        const val ACTION_APPLY_CONFIG = "com.haoze.diting.server.APPLY_CONFIG"
        const val ACTION_RELOAD_RULES = "com.haoze.diting.server.RELOAD_RULES"
        const val EXTRA_DNS_CONFIG = "dns_config"
        const val EXTRA_PREFER_ROOT = "prefer_root"
        const val EXTRA_LOCAL_TAKEOVER = "local_takeover"
        const val EXTRA_BLOCK_DOT = "block_dot"
        const val EXTRA_PORT = "port"

        @Volatile
        private var live: ServerDnsService? = null

        fun clearCache(): Boolean {
            val current = live?.engine ?: return false
            return runCatching {
                current.clearDNSCache()
                true
            }.getOrDefault(false)
        }

        fun start(
            context: Context,
            preferRoot: Boolean,
            dnsConfig: String?,
            localTakeover: Boolean? = null,
            blockDot: Boolean? = null,
            port: Int? = null,
        ): Boolean {
            val config = dnsConfig?.takeIf { it.isNotBlank() }
                ?: ServerPreference.lastDnsConfig(context)
            if (config.isNullOrBlank()) return false
            val resolvedPort = ServerPorts.normalize(
                port ?: ServerPreference.port(context, preferRoot),
                preferRoot,
            )
            val intent = Intent(context, ServerDnsService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PREFER_ROOT, preferRoot)
                putExtra(
                    EXTRA_LOCAL_TAKEOVER,
                    preferRoot && (localTakeover ?: ServerPreference.localTakeover(context)),
                )
                putExtra(EXTRA_BLOCK_DOT, blockDot ?: ServerPreference.blockDot(context))
                putExtra(EXTRA_PORT, resolvedPort)
                putExtra(EXTRA_DNS_CONFIG, config)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrElse {
                Log.e(TAG, "Failed to start server service", it)
                false
            }
        }

        fun applyConfig(context: Context, dnsConfig: String): Boolean {
            if (!isRunning(context)) return false
            val intent = Intent(context, ServerDnsService::class.java).apply {
                action = ACTION_APPLY_CONFIG
                putExtra(EXTRA_DNS_CONFIG, dnsConfig)
            }
            return runCatching {
                context.startService(intent)
                true
            }.getOrElse {
                Log.e(TAG, "Failed to apply server DNS config", it)
                false
            }
        }

        fun reloadRules(context: Context): Boolean {
            if (!isRunning(context)) return false
            val intent = Intent(context, ServerDnsService::class.java)
                .setAction(ACTION_RELOAD_RULES)
            return runCatching {
                context.startService(intent)
                true
            }.getOrElse {
                Log.e(TAG, "Failed to reload server rules", it)
                false
            }
        }

        fun stop(context: Context): Boolean {
            if (!isRunning(context)) {
                ServerPortRedirect.clear()
                return true
            }
            val intent = Intent(context, ServerDnsService::class.java)
                .setAction(ACTION_STOP)
            return runCatching {
                context.startService(intent)
                true
            }.getOrElse {
                Log.e(TAG, "Failed to stop server service", it)
                ServerPortRedirect.clear()
                false
            }
        }

        fun status(context: Context): Map<String, Any?> =
            DataPlaneState.detail(context, DataPlaneState.Mode.SERVER)

        fun isRunning(context: Context): Boolean =
            DataPlaneState.isRunning(context, DataPlaneState.Mode.SERVER)

        fun engineForDiagnostics(): Engine? = live?.engine
    }
}
