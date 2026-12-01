package com.haoze.diting.server

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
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
import com.haoze.diting.log.LogRetention
import com.haoze.diting.log.RuntimeEventLog
import com.haoze.diting.platform.reason
import com.haoze.diting.platform.singleThreadExecutor
import com.haoze.diting.platform.singleThreadScheduledExecutor
import com.haoze.diting.tile.QuickSettingsTileUpdater
import com.haoze.diting.vpn.VpnServiceForeground
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * 服务器模式的进程内 DNS 服务。
 *
 * 与普通/简洁模式共用同一个 Rust 内核：启动 [Engine]、应用同一份 DNS 配置、
 * 装载同一套规则快照，并把日志写进服务器模式自己的日志库。对局域网提供 DNS
 * 由内核的 standalone 监听完成，不再拉起独立的 Rust 进程。
 */
class ServerDnsService : Service() {
    private val worker = singleThreadExecutor("diting-server-engine")

    private var monitor: ScheduledExecutorService? = null
    private var monitorTask: ScheduledFuture<*>? = null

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

    /** 本次启动的 Root 偏好；不能在这里反向读跨进程状态（会拿到上一次的值）。 */
    @Volatile
    private var preferRootSetting: Boolean = false

    /** 本次启动是否同时接管本机 DNS，以及是否拒绝 853。 */
    @Volatile
    private var localTakeoverSetting: Boolean = false

    @Volatile
    private var blockDotSetting: Boolean = true

    /** 本机接管是否真正生效；Root 不可用或规则安装失败时为 false。 */
    @Volatile
    private var localTakeoverActive: Boolean = false

    /** 内核是否支持 `ip6tables nat`；不支持时本机 IPv6 DNS 无法被重定向。 */
    @Volatile
    private var ipv6NatActive: Boolean = false

    /** 本机接管生效、但当前网络走 IPv6 DNS 且内核无法重定向时为 true。 */
    @Volatile
    private var localIpv6Bypass: Boolean = false

    @Volatile
    private var ipv6CheckAt: Long = 0L

    /** 上一次按 VPN 变化重装规则的 UID 与时间，失败后限频重试。 */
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
        stopRequested = false
        restartAttempts = 0
        preferRootSetting = preferRoot
        localTakeoverSetting = preferRoot && localTakeover
        blockDotSetting = blockDot
        ServerPreference.setPreferRoot(this, preferRoot)
        ServerPreference.setLocalTakeover(this, localTakeoverSetting)
        ServerPreference.setBlockDot(this, blockDotSetting)
        ServerProcessState.begin(preferRoot, localTakeoverSetting)
        publishState(notifyBar = false)
        worker.execute { launch(config, preferRoot) }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopRequested = true
        ServerPortRedirect.clear()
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
            // 上一次进程若在 Private DNS 已关闭后异常退出，这里先恢复原值；
            // 存活的重定向脚本会被 reconcile 跳过。
            ServerPortRedirect.reconcile(this)
            val current = Engine()
            engine = current
            configureEngine(current, config)
            if (stopRequested) {
                stopEngine()
                return
            }
            current.startStandalone(ServerPortRedirect.INTERNAL_PORT, ServerPortRedirect.LOCAL_PORT)
            val redirect = if (preferRoot) {
                applyPortRedirect()
            } else {
                ServerPortRedirect.Result(lan = false, local = false)
            }
            localTakeoverActive = redirect.local
            ipv6NatActive = redirect.ipv6Nat
            localIpv6Bypass = localTakeoverActive && !ipv6NatActive &&
                LocalDnsIpv6.activeNetworkUsesIpv6Dns(this)
            if (localIpv6Bypass) {
                RuntimeEventLog.warn("server", "local_takeover.ipv6_bypass")
            }
            val rooted = redirect.lan
            dnsConfig = config
            ServerProcessState.ready(
                root = rooted,
                port = if (rooted) 53 else ServerPortRedirect.INTERNAL_PORT,
                addresses = listOf(
                    "0.0.0.0:${if (rooted) 53 else ServerPortRedirect.INTERNAL_PORT}",
                ),
                pid = Process.myPid().toLong(),
                localTakeover = localTakeoverActive,
                localIpv6Bypass = localIpv6Bypass,
            )
            publishState(notifyBar = false)
            LogRetention.start(
                context = this,
                databaseName = RuleDataset.SERVER.logsDatabase(),
                prefsName = RuleDataset.SERVER.prefsName(),
                includeHttpAndTraffic = false,
            )
            startMonitor()
            publishState(notifyBar = true)
            Log.i(TAG, "server DNS listening on 0.0.0.0:${if (rooted) 53 else ServerPortRedirect.INTERNAL_PORT}")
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

    /** 启动参数优先；缺失时回退到已保存的偏好。 */
    private fun flag(intent: Intent?, extra: String, fallback: Boolean): Boolean =
        intent?.getBooleanExtra(extra, fallback) ?: fallback

    private fun applyPortRedirect(): ServerPortRedirect.Result {
        val applied = ServerPortRedirect.apply(
            context = this,
            port = ServerPortRedirect.INTERNAL_PORT,
            appUid = applicationInfo.uid,
            vpnUid = VpnOwner.activeUid(this),
            localTakeover = localTakeoverSetting,
            blockDot = blockDotSetting,
        )
        if (!applied.lan) {
            Log.w(TAG, "root 授权不可用，回退到端口 ${ServerPortRedirect.INTERNAL_PORT}")
        } else if (localTakeoverSetting && !applied.local) {
            Log.w(TAG, "本机 DNS 接管未生效，继续只提供局域网 DNS")
            RuntimeEventLog.warn("server", "local_takeover.fail")
        }
        return applied
    }

    private fun configureEngine(current: Engine, config: String) {
        current.applyDNSConfig(config)
        // 日志模式复用普通模式页面写入的 dns_log_mode，服务器数据集同一份偏好。
        val logMode = getSharedPreferences(RuleDataset.SERVER.prefsName(), MODE_PRIVATE)
            .getString(KEY_LOG_MODE, DnsLogWriter.MODE_ALL)
            ?: DnsLogWriter.MODE_ALL
        val database = RuleDataset.SERVER.logsDatabase()
        EngineLogCallbacks.attach(current, applicationContext, database, logMode)

        val plane = EngineDataPlane(applicationContext, logMode, database)
        dataPlane = plane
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
        worker.execute {
            runCatching { Thread.sleep(delay) }
            if (stopRequested) return@execute
            try {
                val next = Engine()
                engine = next
                configureEngine(next, config)
                next.startStandalone(ServerPortRedirect.INTERNAL_PORT, ServerPortRedirect.LOCAL_PORT)
                val redirect = if (previousRoot) {
                    applyPortRedirect()
                } else {
                    ServerPortRedirect.Result(lan = false, local = false)
                }
                localTakeoverActive = redirect.local
                ipv6NatActive = redirect.ipv6Nat
                ipv6CheckAt = 0L
                localIpv6Bypass = localTakeoverActive && !ipv6NatActive &&
                    LocalDnsIpv6.activeNetworkUsesIpv6Dns(this@ServerDnsService)
                val rooted = redirect.lan
                val port = if (rooted) 53 else ServerPortRedirect.INTERNAL_PORT
                ServerProcessState.ready(
                    root = rooted,
                    port = port,
                    addresses = listOf("0.0.0.0:$port"),
                    pid = Process.myPid().toLong(),
                    localTakeover = localTakeoverActive,
                    localIpv6Bypass = localIpv6Bypass,
                )
                publishState(notifyBar = true)
            } catch (t: Throwable) {
                lastError = t.reason()
                checkEngine()
            }
        }
    }

    /**
     * 运行期间 VPN 应用连上或断开时重装规则。
     *
     * 代理类 VPN 自己的上游 DNS 也走本机 socket，必须按 UID 放行；否则它的查询
     * 会被重定向回内核，内核的上游查询又进入 VPN 隧道，两边互相重定向直到超时。
     */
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
        val applied = applyPortRedirect()
        ipv6NatActive = applied.ipv6Nat
        ipv6CheckAt = 0L
        if (applied.local != localTakeoverActive) {
            localTakeoverActive = applied.local
            if (!localTakeoverActive) localIpv6Bypass = false
            ServerProcessState.updateLocalTakeover(applied.local)
            publishState(notifyBar = false)
        }
        if (!applied.lan) {
            Log.w(TAG, "VPN 变化后重新安装 53 端口重定向失败")
            RuntimeEventLog.error("server", "local_takeover.reapply_fail")
        }
    }

    /**
     * 刷新“本机接管生效、但 IPv6 DNS 绕过”的提示状态。
     *
     * 内核没有 `ip6tables nat` 时只能重定向 IPv4 DNS；若当前网络下发了
     * IPv6 DNS，Android 会优先走 IPv6，这部分查询既不接管也不进日志。
     * 这里只更新状态供界面提示，不封禁 IPv6 DNS——netd 会把 ICMP 拒绝
     * 当作内部错误，可能持续选中被拒的服务器导致整机解析中断。
     */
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
        monitorTask?.cancel(false)
        monitorTask = null
        val plane = dataPlane
        dataPlane = null
        runCatching { plane?.close() }
        val current = engine
        engine = null
        runCatching { current?.stop() }
        dnsConfig = null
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
            port = ServerPortRedirect.INTERNAL_PORT,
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
        ): Boolean {
            val config = dnsConfig?.takeIf { it.isNotBlank() }
                ?: ServerPreference.lastDnsConfig(context)
            if (config.isNullOrBlank()) return false
            // 运行状态与启动偏好都由 :dataplane 进程负责落盘；主进程只下发 Intent。
            val intent = Intent(context, ServerDnsService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PREFER_ROOT, preferRoot)
                putExtra(
                    EXTRA_LOCAL_TAKEOVER,
                    preferRoot && (localTakeover ?: ServerPreference.localTakeover(context)),
                )
                putExtra(EXTRA_BLOCK_DOT, blockDot ?: ServerPreference.blockDot(context))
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
