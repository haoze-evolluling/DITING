part of 'work_mode_providers.dart';

class PowerNotifier extends Notifier<PowerState> {
  static const Duration _consentTimeout = Duration(seconds: 90);

  static const Duration _launchTimeout = Duration(seconds: 30);

  static const Duration _serviceReadyTimeout = Duration(seconds: 10);

  bool _disposed = false;
  bool _pendingPermissionStart = false;

  bool _restoreOnLaunch = false;
  bool _awaitingService = false;
  bool _statsPollingWanted = false;
  Timer? _statsTimer;
  Timer? _uptimeTimer;
  Timer? _guardTimer;
  Timer? _readyTimer;

  String? lastError;

  bool get _isExpress => ref.read(workModeProvider) == AppWorkMode.express;

  VpnController get _controller => _isExpress
      ? ref.read(expressVpnControllerProvider)
      : ref.read(vpnControllerProvider);

  @override
  PowerState build() {
    ref.onDispose(() {
      _disposed = true;
      _statsTimer?.cancel();
      _uptimeTimer?.cancel();
      _guardTimer?.cancel();
      _readyTimer?.cancel();
    });
    ref.listen<bool>(
      appForegroundProvider,
      (_, _) => _syncStatsPolling(refreshNow: true),
    );
    final watchers = ref.read(serviceStatsWatchersProvider);
    watchers.addListener(_onStatsWatchersChanged);
    ref.onDispose(() => watchers.removeListener(_onStatsWatchersChanged));
    ref.read(vpnControllerProvider).onPrepareResult = _onPrepareResult;
    ref.read(expressVpnControllerProvider).onPrepareResult = _onPrepareResult;
    final settings = ref.read(legacySettingsProvider);
    final persisted = _isExpress
        ? settings.expressVpnRunning
        : settings.vpnRunning;
    if (persisted) {
      _restoreOnLaunch =
          settings.autoStartOnLaunchEnabled &&
          settings.initialAgreementAccepted;
      scheduleMicrotask(syncStatus);
      _armGuard(_launchTimeout);
      return PowerState.starting;
    }
    return PowerState.stopped;
  }

  Future<void> syncStatus() async {
    if (_disposed) return;
    final mode = ref.read(workModeProvider);
    final express = mode == AppWorkMode.express;
    final controller = express
        ? ref.read(expressVpnControllerProvider)
        : ref.read(vpnControllerProvider);
    final settings = ref.read(legacySettingsProvider);
    final restore = _restoreOnLaunch;
    _restoreOnLaunch = false;
    try {
      final status = await controller.status();
      if (_disposed) return;
      if (restore &&
          !status.running &&
          !status.starting &&
          !status.reclaiming &&
          ref.read(workModeProvider) == mode) {
        state = PowerState.stopped;
        await _start();
        return;
      }
      final starting = status.starting && !status.running;
      final active = status.running || status.reclaiming;
      final failed = status.error != null && !status.running;
      if (_awaitingService && !active && !starting && !failed) {
        _ensureStatsPolling();
        return;
      }
      if (active || failed) _clearAwaitingService();
      final wanted = active || starting;
      if (express) {
        settings.setExpressVpnRunning(wanted);
      } else {
        settings.setVpnRunning(wanted);
      }
      if (failed) {
        lastError = status.error;
        state = PowerState.error;
      } else if (status.running) {
        state = PowerState.running;
      } else if (starting) {
        state = PowerState.starting;
      } else {
        state = PowerState.stopped;
      }
      if (!starting) {
        _guardTimer?.cancel();
      }
      ref
          .read(serviceStatsProvider.notifier)
          .applyNative(
            status.stats,
            running: status.running,
            startedAt: status.startedAt,
          );
      if (active || starting) {
        _ensureStatsPolling();
      } else {
        _cancelStatsPolling();
      }
    } catch (_) {
      if (!_disposed) {
        state = PowerState.stopped;
        _guardTimer?.cancel();
      }
    }
  }

  Future<void> toggle() async {
    if (state.isBusy) return;
    if (state.isRunning) {
      await stop();
      return;
    }
    await _start();
  }

  Future<void> _start() async {
    final mode = ref.read(workModeProvider);
    state = PowerState.starting;
    lastError = null;
    _armGuard(_launchTimeout);
    try {
      final prepared = await _controller.prepare();
      if (_disposed) return;
      if (!prepared) {
        _pendingPermissionStart = true;
        _armGuard(_consentTimeout);
        return;
      }
      await _launch(mode);
    } catch (error) {
      _fail(error);
    }
  }

  void _armGuard(Duration timeout) {
    _guardTimer?.cancel();
    _guardTimer = Timer(timeout, () {
      if (_disposed) return;
      final pending = _pendingPermissionStart;
      _pendingPermissionStart = false;
      if (state != PowerState.starting && state != PowerState.stopping) return;
      if (state == PowerState.stopping) {
        state = PowerState.stopped;
        return;
      }
      if (pending) {
        _fail(currentL10n.workModeNoVpnConsent);
        return;
      }
      syncStatus().then((_) {
        if (_disposed) return;
        if (state != PowerState.starting) return;
        _fail(currentL10n.workModeStartTimeout);
      });
    });
  }

  Future<void> _onPrepareResult(bool granted) async {
    if (!_pendingPermissionStart) return;
    _pendingPermissionStart = false;
    _armGuard(_launchTimeout);
    if (_disposed) return;
    if (!granted) {
      final settings = ref.read(legacySettingsProvider);
      settings.setVpnRunning(false);
      settings.setExpressVpnRunning(false);
      state = PowerState.stopped;
      return;
    }
    try {
      await _launch(ref.read(workModeProvider));
    } catch (error) {
      _fail(error);
    }
  }

  Future<void> _launch(AppWorkMode mode) async {
    if (ref.read(workModeProvider) != mode) {
      state = PowerState.stopped;
      return;
    }
    final express = mode == AppWorkMode.express;
    final settings = ref.read(legacySettingsProvider);

    final config = buildDnsConfig(settings);
    final statusText = defaultRunningNotificationText(settings);
    if (express) {
      settings.setNotificationDefaultExpressText(statusText);
    } else {
      settings.setNotificationDefaultRunningText(statusText);
    }
    final controller = express
        ? ref.read(expressVpnControllerProvider)
        : ref.read(vpnControllerProvider);
    final request = express
        ? VpnStartRequest(dnsConfig: config.encode(settings))
        : await _fullTunnelRequest(settings, config);
    if (_disposed) return;
    final result = await controller.start(request);
    if (_disposed) return;
    if (!result.started) {
      _fail(result.error ?? currentL10n.workModeVpnStartFailed);
      return;
    }
    if (express) {
      settings.setExpressVpnRunning(true);
    } else {
      settings.setVpnRunning(true);
    }
    ref.read(serviceStatsProvider.notifier).markStarted();
    state = PowerState.running;
    _guardTimer?.cancel();
    _ensureStatsPolling();
    _awaitServiceReady();
    Timer(const Duration(milliseconds: 700), syncStatus);
  }

  void _awaitServiceReady() {
    _awaitingService = true;
    _readyTimer?.cancel();
    _readyTimer = Timer(_serviceReadyTimeout, () {
      if (_disposed) return;
      _awaitingService = false;
      syncStatus();
    });
  }

  void _clearAwaitingService() {
    _awaitingService = false;
    _readyTimer?.cancel();
    _readyTimer = null;
  }

  Future<VpnStartRequest> _fullTunnelRequest(
    LegacySettings settings,
    DnsConfig config,
  ) async {
    final proxy = await ref.read(outboundProxyStoreProvider).read();
    final proxyUsable = proxy.enabled && proxy.validationError() == null;
    return VpnStartRequest(
      dnsConfig: config.encode(settings),
      outboundProxy: proxyUsable ? proxy.toEngineJson() : '',
      proxyAppPackage: proxyUsable ? proxy.proxyAppPackage : '',
      bypassLan: settings.bypassLanEnabled,
      ipv6Mode: settings.dataset.ipv6Mode.storageValue,
      routeAddress: settings.vpnRouteAddress,
      routeExcludeAddress: settings.vpnRouteExcludeAddress,
      excludedPackages: settings.excludedPackages.toList(),
      blockedPackages: settings.blockedAppPackages.toList(),
      inspectionPackages: settings.httpInspectionPackages.toList(),
      inspectionEnabled: settings.httpsInspectionOperational,
    );
  }

  bool get _canPollStats =>
      ref.read(appForegroundProvider) &&
      ref.read(serviceStatsWatchersProvider).hasWatchers;

  void _onStatsWatchersChanged() {
    if (_disposed) return;
    scheduleMicrotask(() {
      if (_disposed) return;
      _syncStatsPolling(refreshNow: true);
    });
  }

  void _ensureStatsPolling() {
    _statsPollingWanted = true;
    _syncStatsPolling();
  }

  void _cancelStatsPolling() {
    _statsPollingWanted = false;
    _stopStatsPolling();
  }

  void _stopStatsPolling() {
    _statsTimer?.cancel();
    _statsTimer = null;
    _uptimeTimer?.cancel();
    _uptimeTimer = null;
  }

  void _syncStatsPolling({bool refreshNow = false}) {
    if (_disposed) return;
    if (!_statsPollingWanted) {
      _stopStatsPolling();
      return;
    }
    if (!_canPollStats) {
      _stopStatsPolling();
      if (refreshNow && ref.read(appForegroundProvider)) {
        unawaited(syncStatus());
      }
      return;
    }
    if (_statsTimer != null && _uptimeTimer != null) return;
    _stopStatsPolling();
    _statsTimer = Timer.periodic(
      const Duration(seconds: 3),
      (_) => syncStatus(),
    );
    _uptimeTimer = Timer.periodic(
      const Duration(seconds: 1),
      (_) => ref.read(serviceStatsProvider.notifier).refreshUptime(),
    );
    if (refreshNow) {
      unawaited(syncStatus());
      ref.read(serviceStatsProvider.notifier).refreshUptime();
    }
  }

  Future<void> stop() async {
    final express = _isExpress;
    _restoreOnLaunch = false;
    _clearAwaitingService();
    _cancelStatsPolling();
    _pendingPermissionStart = false;
    state = PowerState.stopping;
    _armGuard(_launchTimeout);
    try {
      await _controller.stop();
    } catch (error) {
      lastError = _messageOf(error);
      state = PowerState.stopped;
    }
    if (_disposed) return;
    final settings = ref.read(legacySettingsProvider);
    if (express) {
      settings.setExpressVpnRunning(false);
    } else {
      settings.setVpnRunning(false);
    }
    ref.read(serviceStatsProvider.notifier).reset();
    state = PowerState.stopped;
  }

  void _fail(Object error) {
    _pendingPermissionStart = false;
    _clearAwaitingService();
    _guardTimer?.cancel();
    lastError = presentAppError(
      error,
      domain: 'SY',
      source: 'work_mode_runtime',
    );
    final settings = ref.read(legacySettingsProvider);
    settings.setVpnRunning(false);
    settings.setExpressVpnRunning(false);
    state = PowerState.error;
  }

  static String _messageOf(Object error) =>
      presentNativeError(error, source: 'work_mode_power');

  void fail() => state = PowerState.error;

  Future<String?> applyDnsConfigIfRunning() async {
    if (!state.isRunning) return null;
    final settings = ref.read(legacySettingsProvider);
    final express = _isExpress;
    final statusText = defaultRunningNotificationText(settings);
    if (express) {
      settings.setNotificationDefaultExpressText(statusText);
    } else {
      settings.setNotificationDefaultRunningText(statusText);
    }
    try {
      return await _controller.applyDnsConfig(
        buildDnsConfig(settings).encode(settings),
      );
    } catch (error) {
      return _messageOf(error);
    }
  }

  void reset() {
    state = PowerState.stopped;
  }
}

final powerProvider = NotifierProvider<PowerNotifier, PowerState>(
  PowerNotifier.new,
);
