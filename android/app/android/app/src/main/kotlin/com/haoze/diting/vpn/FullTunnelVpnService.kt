package com.haoze.diting.vpn

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import com.haoze.diting.engine.Engine
import com.haoze.diting.engine.SocketProtector
import com.haoze.diting.log.DnsLogWriter
import com.haoze.diting.log.EngineDataPlane
import com.haoze.diting.log.AutoCleanupServiceLoop
import com.haoze.diting.log.RuntimeEventLog
import com.haoze.diting.log.TrafficRateMonitor
import com.haoze.diting.platform.mainThreadHandler
import com.haoze.diting.tile.QuickSettingsTileUpdater
import com.haoze.diting.watchdog.VpnReclaimer

internal abstract class FullTunnelVpnService : VpnService() {
    protected abstract fun modeProfile(): VpnModeProfile

    private val profile: VpnModeProfile by lazy(LazyThreadSafetyMode.NONE) { modeProfile() }

    private val runtime: VpnRuntime get() = profile.runtime

    private var tun: ParcelFileDescriptor? = null
    private var engine: Engine? = null
    private var dataPlane: EngineDataPlane? = null
    private var networkMonitor: UnderlyingNetworkMonitor? = null

    private var startArgs: TunnelStartArgs? = null

    private var appliedIpv6: Ipv6Plan? = null

    private var appliedClat = false

    private val socketProtector = object : SocketProtector {
        override fun protect(fd: Long): Boolean = this@FullTunnelVpnService.protect(fd.toInt())
    }

    @Volatile
    private var worker: Thread? = null

    @Volatile
    private var stopping = false

    private val mainHandler = mainThreadHandler()

    @Volatile
    private var tunnelGeneration = 0

    @Volatile
    private var mitmPressureReset: Runnable? = null

    @Volatile
    private var sessionStartedElapsed = 0L

    private val speedTicker by lazy {
        SpeedTicker(
            context = this,
            active = { runtime.isRunning && !stopping },
            onTick = {
                VpnModeNotification.refresh(this, profile)
                runtime.publish(this, broadcast = false)
                maybeAutoRestart()
            },
        )
    }

    private val reclaimer by lazy {
        VpnReclaimer(
            service = this,
            workMode = profile.workMode,
            modeTitleRes = profile.modeTitleRes,
            channelId = profile.channelId,
            notificationId = profile.notificationId,
            stopIntent = { VpnServiceApi.stopIntent(this, profile) },
            restoreIntent = { VpnServiceApi.restoreIntent(this, profile) },
            onWaitingChanged = {
                runtime.reclaiming = it
                runtime.publish(this)
            },
            onGiveUp = { stopTunnel() },
        )
    }

    override fun onCreate() {
        super.onCreate()
        RuntimeEventLog.info(profile.eventDomain, "service.create")
        VpnServiceForeground.createChannel(
            this,
            profile.channelId,
            getString(profile.channelNameRes),
            getString(profile.channelDescriptionRes),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promoteToForeground()
        if (intent?.action == profile.reloadAction) {
            reloadRules()
            return START_NOT_STICKY
        }
        if (intent?.action == profile.stopAction) {
            stopTunnel()
            return START_NOT_STICKY
        }
        if (intent?.action == profile.ipv6ModeAction) {
            updateIpv6Mode(intent.getStringExtra(VpnServiceApi.EXTRA_IPV6_MODE))
            return START_NOT_STICKY
        }
        reclaimer.cancel()
        val dnsConfig = intent?.getStringExtra(VpnServiceApi.EXTRA_DNS_CONFIG)
        if (dnsConfig.isNullOrBlank()) {
            Log.w(profile.logTag, "start intent without DNS config")
            RuntimeEventLog.warn(profile.eventDomain, "start.no_config")
            stopTunnel()
            return START_NOT_STICKY
        }
        val args = TunnelStartArgsReader.read(intent, dnsConfig)
        profile.startConfig.remember(this, args)
        try {
            startTunnel(args)
        } catch (t: Throwable) {
            Log.e(profile.logTag, "tunnel start failed", t)
            fail(tunnelGeneration, "隧道启动失败：${t.message ?: t.javaClass.simpleName}")
        }
        return START_NOT_STICKY
    }

    @Synchronized
    private fun startTunnel(args: TunnelStartArgs, sessionStartedAt: Long = 0L) {
        if (engine != null) {
            Log.i(profile.logTag, "tunnel already running; ignoring duplicate start")
            return
        }
        val generation = ++tunnelGeneration
        stopping = false
        runtime.lastError = null
        startArgs = args

        val clat = VpnRouteConfig.clatDetected(this)
        val ipv6 = Ipv6Policy.resolve(
            mode = Ipv6Mode.fromWire(args.ipv6Mode),
            hasRoutableIpv6 = Ipv6Policy.hasRoutableIpv6(this),
            clat = clat,
        )
        appliedIpv6 = ipv6
        appliedClat = clat
        val established = VpnRouteConfig.establish(
            service = this,
            excludedPackages = args.excludedPackages,
            proxyPackage = args.proxyAppPackage.ifBlank { null },
            bypassPrivate = args.bypassLan,
            tunnelIpv6 = ipv6.tunnelIpv6,
            clat = clat,
            routeAddress = args.routeAddress,
            routeExcludeAddress = args.routeExcludeAddress,
            dnsOnly = profile.dnsOnly,
            logTag = profile.logTag,
        )
        val pfd = established.fd
        if (pfd == null) {
            fail(generation, "无法建立 VPN 接口")
            return
        }
        tun = pfd
        val tunFd = try {
            pfd.fd
        } catch (t: IllegalStateException) {
            fail(generation, "无法获取隧道文件描述符：${t.message ?: t.javaClass.simpleName}")
            return
        }
        val blockIpv6 = ipv6.blockIpv6 && !established.clatOnly

        val rustEngine = try {
            Engine()
        } catch (t: Throwable) {
            Log.e(profile.logTag, "Unable to load the engine", t)
            RuntimeEventLog.error(
                profile.eventDomain,
                "engine.load_fail",
                "error" to (t.message ?: t.javaClass.simpleName),
            )
            fail(generation, "引擎加载失败：${t.message ?: t.javaClass.simpleName}")
            return
        }
        engine = rustEngine
        runtime.engine = rustEngine

        try {
            val logMode = getSharedPreferences(profile.settingsPrefs, MODE_PRIVATE)
                .getString(KEY_LOG_MODE, DnsLogWriter.MODE_ALL)
                ?: DnsLogWriter.MODE_ALL
            val httpsBypassRules = getSharedPreferences(VpnRuntime.NORMAL_PREFS, MODE_PRIVATE)
                .getStringSet(KEY_HTTPS_BYPASS_RULES, null)
                .orEmpty()
            val plane = EngineDataPlane(this, logMode, profile.dataset.logsDatabase())
            dataPlane = plane
            FullTunnelEngineConfig.configure(
                context = this,
                dataset = profile.dataset,
                engine = rustEngine,
                args = args,
                blockIpv6 = blockIpv6,
                preferIpv6 = ipv6.preferIpv6,
                logMode = logMode,
                httpsBypassRules = httpsBypassRules,
                dnsOnly = profile.dnsOnly,
                logTag = profile.logTag,
                plane = plane,
            )
        } catch (t: Throwable) {
            Log.e(profile.logTag, "Unable to configure the engine", t)
            RuntimeEventLog.error(
                profile.eventDomain,
                "engine.config_fail",
                "error" to (t.message ?: t.javaClass.simpleName),
            )
            fail(generation, "隧道配置失败：${t.message ?: t.javaClass.simpleName}")
            return
        }

        networkMonitor = UnderlyingNetworkMonitor(this, this) { state, networkChanged ->
            state.applyTo(rustEngine, networkChanged)
            if (state.networkKey != 0L) {
                startArgs?.let { reapplyIpv6Policy(it, "network", state) }
            }
        }.also { it.start() }

        runtime.isRunning = true
        runtime.startedAt = sessionStartedAt.takeIf { it > 0L }
            ?: System.currentTimeMillis()
        sessionStartedElapsed = SystemClock.elapsedRealtime()
        runtime.setPersistedRunning(this, true)
        speedTicker.start()
        runtime.publish(this, profile.startConfig.toMap(args))
        AutoCleanupServiceLoop.acquire(this, AutoCleanupServiceLoop.OWNER_VPN)
        worker = TunnelRunner.start(
            context = this,
            engine = rustEngine,
            dataset = profile.dataset,
            eventDomain = profile.eventDomain,
            threadName = profile.tunnelThreadName,
            logTag = profile.logTag,
            tunFd = tunFd,
            protect = { fd -> this.protect(fd) },
            isStopping = { stopping || generation != tunnelGeneration },
            onFatal = { fail(generation, it) },
        )
    }

    private fun reloadRules() {
        val current = engine
        if (current == null || !runtime.isRunning) {
            Log.i(profile.logTag, "rule reload requested but the tunnel is not running")
            return
        }
        TunnelRunner.reload(
            context = this,
            engine = current,
            dataset = profile.dataset,
            eventDomain = profile.eventDomain,
            threadName = profile.reloadThreadName,
            logTag = profile.logTag,
            isStopping = { stopping },
        )
    }

    @Synchronized
    private fun updateIpv6Mode(raw: String?) {
        if (raw.isNullOrBlank()) return
        val mode = Ipv6Mode.fromWire(raw)
        val args = startArgs ?: return
        if (args.ipv6Mode == mode.wire) return
        val updated = args.copy(ipv6Mode = mode.wire)
        startArgs = updated
        profile.startConfig.remember(this, updated)
        runtime.publish(this, profile.startConfig.toMap(updated))
        if (engine == null || !runtime.isRunning) return
        applyIpv6Policy(updated, mode, "setting")
    }

    @Synchronized
    private fun reapplyIpv6Policy(
        args: TunnelStartArgs,
        reason: String,
        state: UnderlyingNetworkMonitor.State,
    ) {
        applyIpv6Policy(args, Ipv6Mode.fromWire(args.ipv6Mode), reason, state)
    }

    @Synchronized
    private fun applyIpv6Policy(
        args: TunnelStartArgs,
        mode: Ipv6Mode,
        reason: String,
        state: UnderlyingNetworkMonitor.State? = networkMonitor?.currentState,
    ) {
        val engine = engine ?: return
        if (profile.dnsOnly || stopping || !runtime.isRunning) return
        val clat = state?.clatOnly ?: VpnRouteConfig.clatDetected(this)
        val plan = Ipv6Policy.resolve(
            mode = mode,
            hasRoutableIpv6 = state?.routableIpv6 ?: Ipv6Policy.hasRoutableIpv6(this),
            clat = clat,
        )
        val previous = appliedIpv6
        val interfaceChanged = previous == null ||
            previous.tunnelIpv6 != plan.tunnelIpv6 ||
            appliedClat != clat
        if (!interfaceChanged) {
            if (previous != plan) applyEngineIpv6(engine, plan)
            appliedIpv6 = plan
            return
        }
        switchTunnel(args, mode, plan, clat, reason)
    }

    @Synchronized
    private fun switchTunnel(
        args: TunnelStartArgs,
        mode: Ipv6Mode,
        plan: Ipv6Plan,
        clat: Boolean,
        reason: String,
    ) {
        val engine = engine ?: return
        val swap = TunnelSwitcher.swap(
            engine = engine,
            protector = socketProtector,
            previous = tun,
            logTag = profile.logTag,
        ) {
            VpnRouteConfig.establish(
                service = this,
                excludedPackages = args.excludedPackages,
                proxyPackage = args.proxyAppPackage.ifBlank { null },
                bypassPrivate = args.bypassLan,
                tunnelIpv6 = plan.tunnelIpv6,
                clat = clat,
                routeAddress = args.routeAddress,
                routeExcludeAddress = args.routeExcludeAddress,
                dnsOnly = profile.dnsOnly,
                logTag = profile.logTag,
            ).fd
        }
        when (swap) {
            is TunnelSwap.Unchanged -> return
            is TunnelSwap.Restored -> {
                attachGuard(engine)
                RuntimeEventLog.warn(
                    profile.eventDomain,
                    "ipv6.switch_fail",
                    "error" to (swap.error.message ?: swap.error.javaClass.simpleName),
                )
                return
            }
            is TunnelSwap.Failed -> {
                fail(
                    ++tunnelGeneration,
                    "IPv6 策略切换失败：${swap.error.message ?: swap.error.javaClass.simpleName}",
                )
                return
            }
            is TunnelSwap.Switched -> {
                tun = swap.tun
                runCatching { swap.previous?.close() }
            }
        }
        networkMonitor?.rebind()
        appliedIpv6 = plan
        appliedClat = clat
        applyEngineIpv6(engine, plan)
        attachGuard(engine)
        Log.i(
            profile.logTag,
            "ipv6 switch: mode=${mode.wire}, tunnelIpv6=${plan.tunnelIpv6}, " +
                "clat=$clat, reason=$reason",
        )
        RuntimeEventLog.info(
            profile.eventDomain,
            "ipv6.switch",
            "mode" to mode.wire,
            "tunnelIpv6" to plan.tunnelIpv6.toString(),
            "clat" to clat.toString(),
            "reason" to reason,
        )
    }

    private fun attachGuard(engine: Engine) {
        val generation = ++tunnelGeneration
        worker = TunnelRunner.guard(
            engine = engine,
            eventDomain = profile.eventDomain,
            threadName = profile.tunnelThreadName,
            logTag = profile.logTag,
            isStopping = { stopping || generation != tunnelGeneration },
            onFatal = { fail(generation, it) },
        )
    }

    private fun applyEngineIpv6(engine: Engine, plan: Ipv6Plan) {
        if (profile.dnsOnly) return
        engine.setBlockIpv6(plan.blockIpv6)
        engine.setPreferIpv6(plan.preferIpv6)
    }

    private class TunnelResources(
        val engine: Engine?,
        val plane: EngineDataPlane?,
        val tun: ParcelFileDescriptor?,
        val networkMonitor: UnderlyingNetworkMonitor?,
    )

    @Synchronized
    private fun detachTunnel(): TunnelResources {
        stopping = true
        sessionStartedElapsed = 0L
        val resources = TunnelResources(
            engine = engine,
            plane = dataPlane,
            tun = tun,
            networkMonitor = networkMonitor,
        )
        engine = null
        runtime.engine = null
        dataPlane = null
        tun = null
        networkMonitor = null
        startArgs = null
        appliedIpv6 = null
        appliedClat = false
        runtime.isRunning = false
        runtime.startedAt = 0L
        return resources
    }

    @Synchronized
    private fun stopTunnel() {
        reclaimer.cancel()
        val generation = tunnelGeneration
        val resources = detachTunnel()
        runtime.publish(this)
        resources.networkMonitor?.stop()
        Thread({
            releaseTunnel(resources.engine, resources.plane)
            runCatching { resources.tun?.close() }
            mainHandler.post {
                if (generation != tunnelGeneration) return@post
                releaseResources()
                runtime.setPersistedRunning(this@FullTunnelVpnService, false)
                VpnServiceForeground.stop(this@FullTunnelVpnService)
                stopSelf()
            }
        }, profile.teardownThreadName).start()
    }

    @Synchronized
    private fun teardown(
        publish: Boolean = true,
        async: Boolean = true,
        onReleased: (() -> Unit)? = null,
    ) {
        val resources = detachTunnel()
        if (publish) runtime.publish(this)
        releaseQuick(resources)
        if (!async) {
            releaseTunnel(resources.engine, resources.plane)
            runCatching { resources.tun?.close() }
            onReleased?.invoke()
            return
        }
        if (resources.engine == null && resources.plane == null && resources.tun == null) {
            onReleased?.invoke()
            return
        }
        Thread({
            releaseTunnel(resources.engine, resources.plane)
            runCatching { resources.tun?.close() }
            onReleased?.invoke()
        }, profile.teardownThreadName).start()
    }

    private fun releaseTunnel(engine: Engine?, plane: EngineDataPlane?) {
        runCatching { engine?.stop() }
            .onFailure { Log.w(profile.logTag, "engine.stop failed", it) }
        runCatching { engine?.stopStackMitm() }
        runCatching { engine?.releaseTun() }
        runCatching { plane?.close() }
        runCatching { engine?.close() }
            .onFailure { Log.w(profile.logTag, "engine.close failed", it) }
    }

    private fun releaseQuick(resources: TunnelResources) {
        resources.networkMonitor?.stop()
        worker = null
        speedTicker.stop()
        TrafficRateMonitor.reset()
        AutoCleanupServiceLoop.release(AutoCleanupServiceLoop.OWNER_VPN)
    }

    private fun releaseResources() {
        networkMonitor?.stop()
        networkMonitor = null
        runCatching { tun?.close() }
        tun = null
        worker = null
        speedTicker.stop()
        TrafficRateMonitor.reset()
        AutoCleanupServiceLoop.release(AutoCleanupServiceLoop.OWNER_VPN)
    }

    @Synchronized
    private fun fail(generation: Int, message: String) {
        if (generation != tunnelGeneration) {
            Log.i(profile.logTag, "ignoring failure from a stale tunnel generation")
            return
        }
        RuntimeEventLog.error(profile.eventDomain, "tunnel.fail", "message" to message)
        runtime.lastError = message
        teardown(publish = false)
        runtime.setPersistedRunning(this, false)
        runtime.publish(this)
        VpnServiceForeground.stop(this)
        stopSelf()
    }

    @Synchronized
    private fun maybeAutoRestart() {
        if (sessionStartedElapsed <= 0L) return
        if (SystemClock.elapsedRealtime() - sessionStartedElapsed < AUTO_RESTART_INTERVAL_MS) return
        if (stopping || !runtime.isRunning) return
        val args = startArgs ?: return
        RuntimeEventLog.info(profile.eventDomain, "tunnel.auto_restart")
        val sessionStartedAt = runtime.startedAt
        teardown(publish = false, async = false)
        try {
            startTunnel(args, sessionStartedAt)
        } catch (t: Throwable) {
            Log.e(profile.logTag, "auto restart failed", t)
            fail(++tunnelGeneration, "自动重启失败：${t.message ?: t.javaClass.simpleName}")
        }
    }

    override fun onRevoke() {
        RuntimeEventLog.warn(profile.eventDomain, "revoked")
        if (reclaimer.shouldFollow()) {
            Log.w(profile.logTag, "VPN revoked; waiting for the slot to free up")
            teardown(onReleased = {
                mainHandler.post {
                    QuickSettingsTileUpdater.requestTileUpdate(this)
                    reclaimer.begin()
                }
            })
            return
        }
        Log.w(profile.logTag, "VPN permission revoked")
        stopTunnel()
        super.onRevoke()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val pressure = MitmMemoryPressure.fromTrimLevel(level) ?: return
        val current = engine ?: return
        runCatching { current.setMitmMemoryPressure(pressure) }
            .onFailure { Log.w(profile.logTag, "setMitmMemoryPressure failed", it) }
        scheduleMitmPressureReset()
    }

    private fun scheduleMitmPressureReset() {
        mitmPressureReset?.let { mainHandler.removeCallbacks(it) }
        val reset = Runnable {
            mitmPressureReset = null
            val current = engine ?: return@Runnable
            runCatching { current.setMitmMemoryPressure(MitmMemoryPressure.NORMAL) }
                .onFailure { Log.w(profile.logTag, "resetMitmMemoryPressure failed", it) }
        }
        mitmPressureReset = reset
        mainHandler.postDelayed(reset, MITM_PRESSURE_RESET_DELAY_MS)
    }

    private fun cancelMitmPressureReset() {
        val pending = mitmPressureReset ?: return
        mitmPressureReset = null
        mainHandler.removeCallbacks(pending)
    }

    override fun onDestroy() {
        RuntimeEventLog.info(profile.eventDomain, "service.destroy")
        reclaimer.cancel()
        cancelMitmPressureReset()
        if (engine != null || runtime.isRunning || dataPlane != null) {
            teardown()
            runtime.setPersistedRunning(this, false)
            VpnServiceForeground.stop(this)
        }
        super.onDestroy()
    }

    private fun promoteToForeground() {
        val error = VpnServiceForeground.promote(
            this,
            profile.notificationId,
            VpnModeNotification.build(this, profile),
        ) ?: return
        Log.e(profile.logTag, "startForeground failed", error)
        RuntimeEventLog.error(
            profile.eventDomain,
            "foreground.fail",
            "error" to (error.message ?: error.javaClass.simpleName),
        )
    }

    private companion object {
        const val KEY_LOG_MODE = "dns_log_mode"

        const val KEY_HTTPS_BYPASS_RULES = "https_bypass_rules"

        const val AUTO_RESTART_INTERVAL_MS = 3L * 60L * 60L * 1000L

        // Android never sends a Service a "memory is fine again" callback, so a trim
        // latch would disable MITM injection for the rest of the session. Instead the
        // applied level self-clears back to normal after this delay; a repeated trim
        // cancels the pending reset and re-arms it rather than stacking callbacks.
        const val MITM_PRESSURE_RESET_DELAY_MS = 30L * 1000L
    }
}
