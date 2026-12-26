import 'dart:async';

import 'package:diting_android/app/bootstrap.dart';
import 'package:diting_android/app/initial_agreement.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/database_recovery_strings.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/colors.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/data/db/rule_database_recovery.dart';
import 'package:diting_android/data/native/about_bridge.dart';
import 'package:diting_android/data/native/app_rules_bridge.dart';
import 'package:diting_android/data/cleanup/cleanup_models.dart';
import 'package:diting_android/data/native/config_transfer_bridge.dart';
import 'package:diting_android/data/native/data_cleanup_bridge.dart';
import 'package:diting_android/data/native/deep_link_bridge.dart';
import 'package:diting_android/data/native/developer_settings_bridge.dart';
import 'package:diting_android/data/native/other_settings_bridge.dart';
import 'package:diting_android/data/native/root_pages_bridge.dart';
import 'package:diting_android/data/native/rules_pages_bridge.dart';
import 'package:diting_android/data/native/tab_pages_bridge.dart';
import 'package:diting_android/data/native/troubleshooting_page_bridge.dart';
import 'package:diting_android/data/native/tile_bridge.dart';
import 'package:diting_android/pages/automation/automation_launcher_page.dart';
import 'package:diting_android/pages/hub/config/config_transfer_requests.dart';
import 'package:diting_android/pages/settings/settings_page.dart';
import 'package:diting_android/pages/home/home_native_actions.dart';
import 'package:diting_android/pages/home/home_page.dart';
import 'package:diting_android/pages/logs/logs_dashboard_payload.dart';
import 'package:diting_android/pages/server/server_payload.dart';
import 'package:diting_android/pages/tools/tools_payload.dart';
import 'package:diting_android/pages/traffic/traffic_payload.dart';
import 'package:diting_android/pages/logs/logs_native_actions.dart';
import 'package:diting_android/pages/hub/feature_hub/feature_hub_page.dart';
import 'package:diting_android/state/feature_hub_providers.dart';
import 'package:diting_android/pages/hub/rules/app_rules_requests.dart';
import 'package:diting_android/pages/rules/rules_pages_requests.dart';
import 'package:diting_android/pages/mode/mode_onboarding_page.dart';
import 'package:diting_android/pages/mode/mode_select_page.dart';
import 'package:diting_android/pages/system/developer_page.dart';
import 'package:diting_android/pages/system/language_settings_page.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/data/subscriptions/subscription_deeplink.dart';
import 'package:diting_android/router.dart';
import 'package:diting_android/state/appearance_extra_providers.dart';
import 'package:diting_android/state/appearance_providers.dart';
import 'package:diting_android/state/auto_backup_providers.dart';
import 'package:diting_android/state/auto_update_providers.dart';
import 'package:diting_android/state/auto_update_runner.dart';
import 'package:diting_android/state/cleanup_providers.dart';
import 'package:diting_android/state/db_health_providers.dart';
import 'package:diting_android/state/error_code_providers.dart';
import 'package:diting_android/state/config_providers_resources.dart';
import 'package:diting_android/state/deep_link_providers.dart';
import 'package:diting_android/state/on_demand_runner.dart';
import 'package:diting_android/state/settings_providers.dart';
import 'package:diting_android/state/system_providers.dart';
import 'package:diting_android/state/wallpaper_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:diting_android/widgets/wallpaper_backdrop.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

class DitingApp extends ConsumerStatefulWidget {
  const DitingApp({super.key, this.initialLocation});

  final String? initialLocation;

  @override
  ConsumerState<DitingApp> createState() => _DitingAppState();
}

class _DitingAppState extends ConsumerState<DitingApp> {
  final _themes = AppThemeCache();
  late final GoRouter _router = createRouter(
    initialLocation: widget.initialLocation ?? Routes.home,
  );

  AppLifecycleListener? _lifecycle;
  bool _autoUpdateChecking = false;

  ProviderSubscription<UpdateState>? _updateSubscription;

  ProviderSubscription<AutoBackupSettings>? _autoBackupSettingsSub;

  ProviderSubscription<AsyncValue<AutoBackupInfo>>? _autoBackupInfoSub;

  ProviderSubscription<AsyncValue<List<AutoBackupEntry>>>?
  _autoBackupHistorySub;

  ProviderSubscription<DavState>? _davSub;

  static const _autoUpdateDelay = Duration(seconds: 5);

  Timer? _autoUpdateDelayTimer;

  Timer? _autoUpdateDueTimer;

  static const _autoUpdateBusyRetry = Duration(minutes: 1);

  bool _autoBackupChecking = false;

  static const _autoBackupDelay = Duration(seconds: 8);

  static const _autoBackupRetry = Duration(minutes: 5);

  Timer? _autoBackupDelayTimer;

  Timer? _autoBackupDueTimer;

  bool _crashRecoveryReported = false;

  static const _deferredStartupDelay = Duration(milliseconds: 1500);

  final _messengerKey = GlobalKey<ScaffoldMessengerState>();

  void _showNotice(
    String text, {
    BannerLevel level = BannerLevel.info,
    Duration? duration,
    VoidCallback? onTap,
  }) {
    final context = rootNavigatorKey.currentContext;
    if (context != null) {
      showAppSnack(
        context,
        text,
        level: level,
        onTap: onTap,
        duration: duration ?? const Duration(seconds: 4),
      );
      return;
    }
    _messengerKey.currentState?.showSnackBar(
      SnackBar(
        content: Text(text),
        behavior: SnackBarBehavior.floating,
        duration: duration ?? const Duration(seconds: 4),
        action: onTap == null
            ? null
            : SnackBarAction(label: currentL10n.commonView, onPressed: onTap),
      ),
    );
  }

  bool _dbHealthReported = false;

  bool _ruleRecoveryReported = false;

  bool _startupUpdateCheckStarted = false;

  Timer? _deferredStartupTimer;

  String? _deferredImportUrl;

  @override
  void initState() {
    super.initState();
    _lifecycle = AppLifecycleListener(
      onResume: _onResume,
      onPause: _cancelAutoUpdateDue,
    );
    ref.read(deepLinkBridgeProvider).listen(_handleDeepLink);
    ref.read(otherSettingsBridgeProvider).listen(_handleNativeRoute);
    ref
        .read(tabPagesBridgeProvider)
        .listen(
          onSnapshot: _tabSnapshot,
          onRoute: _handleNativeRoute,
          onAction: _tabAction,
        );
    ref
        .read(rootPagesBridgeProvider)
        .listen(
          onSnapshot: _rootSnapshot,
          onAction: _rootAction,
        );
    ref
        .read(developerSettingsBridgeProvider)
        .listenActions((action) => runDeveloperAction(ref, action));
    ref.read(automationPagesBridgeProvider).listenOnDemandApply(() async {
      final store = ref.read(legacyPrefsStoreProvider);
      await store.reload();
      ref.invalidate(configResourcesProvider);
      ref.read(legacySettingsRevisionProvider.notifier).bump();
      final outcome = await ref.read(onDemandRunnerProvider).apply(force: true);
      return outcome.name;
    });
    ref.read(aboutBridgeProvider).listenUpdateRequests(
      onCheckUpdate: () async {
        await ref.read(updateProvider.notifier).check();
        return updateStatePayload(ref.read(updateProvider));
      },
      onDownloadUpdate: () async {
        await ref.read(updateProvider.notifier).download();
        return updateStatePayload(ref.read(updateProvider));
      },
      onInstallUpdate: () async {
        final ok = await ref.read(updateProvider.notifier).install();
        final state = ref.read(updateProvider);
        return <String, Object?>{
          ...updateStatePayload(state),
          'installOk': ok,
          'installError': state.error,
        };
      },
    );
    _updateSubscription = ref.listenManual<UpdateState>(updateProvider, (_, next) {
      unawaited(
        ref.read(aboutBridgeProvider).publishUpdateState(updateStatePayload(next)),
      );
    });
    final container = ProviderScope.containerOf(context, listen: false);
    ref.read(configTransferBridgeProvider).listenRequests(
      (method, args) =>
          handleConfigTransferRequest(container, method, args),
    );
    ref.read(appRulesBridgeProvider).listenRequests(
      (method, args) => handleAppRulesRequest(container, method, args),
    );
    ref.read(rulesPagesBridgeProvider).listenRequests(
      (method, args) => handleRulesPagesRequest(container, method, args),
    );
    ref.read(dataCleanupBridgeProvider).listenRequests((actionName) async {
      final action = CleanupAction.values.firstWhere(
        (value) => value.name == actionName,
        orElse: () => CleanupAction.logs,
      );
      final result = await ref.read(cleanupRunnerProvider).run(action);
      return <String, Object?>{
        'message': result.message,
        'exitsApp': action.exitsApp,
      };
    });
    ref
        .read(troubleshootingPageBridgeProvider)
        .listenRequests(
          (selectedCode, description, includeEvents) => ref
              .read(errorReportServiceProvider)
              .export(
                l10n: currentL10n,
                version: ref.read(appVersionProvider),
                selectedCode: selectedCode,
                description: description,
                includeEvents: includeEvents,
                records: ref.read(errorRecordsProvider),
              ),
        );
    _autoBackupSettingsSub = ref.listenManual<AutoBackupSettings>(
      autoBackupSettingsProvider,
      (_, _) => _publishConfigTransferState(container),
    );
    _autoBackupInfoSub = ref.listenManual<AsyncValue<AutoBackupInfo>>(
      autoBackupInfoProvider,
      (_, _) => _publishConfigTransferState(container),
    );
    _autoBackupHistorySub = ref.listenManual<AsyncValue<List<AutoBackupEntry>>>(
      autoBackupHistoryProvider,
      (_, _) => _publishConfigTransferState(container),
    );
    _davSub = ref.listenManual<DavState>(
      davProvider,
      (_, _) => _publishConfigTransferState(container),
    );
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _runStartupChecks(immediate: true);
      _deferredStartupTimer = Timer(
        _deferredStartupDelay,
        _runDeferredStartupChecks,
      );
    });
  }

  void _publishConfigTransferState(ProviderContainer container) {
    if (!mounted) return;
    unawaited(
      ref
          .read(configTransferBridgeProvider)
          .publishState(
            configTransferStatePayload(container, currentL10n),
          ),
    );
  }

  void _onResume() {
    _runStartupChecks();
    unawaited(_reloadNativePrefs());
  }

  /// 独立 Activity 会直接写 SharedPreferences；回到 Flutter 时重新同步快照，
  /// 让隐藏功能、运行模式、语言与开发者模式等依赖本地偏好的状态立即反映原生侧的改动。
  Future<void> _reloadNativePrefs() async {
    final store = ref.read(legacyPrefsStoreProvider);
    if (store is! MethodChannelLegacyPrefsStore) return;
    await store.reload();
    if (!mounted) return;
    ref.read(legacySettingsRevisionProvider.notifier).bump();
    final settings = LegacySettings(store);

    final storedMode = AppWorkMode.fromStorageValue(settings.workModeRaw);
    if (ref.read(workModeProvider) != storedMode) {
      ref.read(workModeProvider.notifier).select(storedMode);
    }

    final selected = settings.workModeSelected;
    if (ref.read(workModeSelectedProvider) != selected) {
      if (selected) {
        ref.read(workModeSelectedProvider.notifier).markSelected();
      } else {
        ref.read(workModeSelectedProvider.notifier).reset();
      }
    }

    final onboarding = settings.modeOnboardingCompleted;
    if (ref.read(onboardingProvider) != onboarding) {
      if (onboarding) {
        ref.read(onboardingProvider.notifier).complete();
      } else {
        ref.read(onboardingProvider.notifier).reset();
      }
    }

    final language = AppLanguageMode.fromStorageValue(
      settings.appLanguageModeRaw,
    );
    if (ref.read(languageModeProvider) != language) {
      ref.read(languageModeProvider.notifier).select(language);
    }

    final developer =
        store.read(LegacySettings.uiContainer, 'developer_mode_enabled') ==
        true;
    if (ref.read(developerModeProvider) != developer) {
      ref.read(developerModeProvider.notifier).toggle(developer);
    }

    final autoUpdate = !settings.disableStartupUpdateCheck;
    if (ref.read(appAutoUpdateProvider) != autoUpdate) {
      ref.read(appAutoUpdateProvider.notifier).sync(autoUpdate);
    }

    ref.read(nativePrefsSyncProvider.notifier).bump();
  }

  void _runStartupChecks({bool immediate = false}) {
    _maybeApplyTileStart();
    _maybeApplyDeepLink();
    _maybeApplyNativeRoute();
    _maybeRunAutoUpdate();
    _maybeRunAutoBackup();
    _maybeCheckStartupUpdate();
    _maybeReportCrashRecovery();
    _maybeReportRuleRecovery();
    if (immediate) return;
    _maybeApplyOnDemand();
    _maybeReportDbHealth();
  }

  void _maybeCheckStartupUpdate() {
    if (_startupUpdateCheckStarted || !mounted || !_agreementAccepted) return;
    if (!ref.read(appAutoUpdateProvider)) return;
    _startupUpdateCheckStarted = true;
    unawaited(_runStartupUpdateCheck());
  }

  Future<void> _runStartupUpdateCheck() async {
    await ref.read(updateProvider.notifier).check();
    if (!mounted) return;
    final update = ref.read(updateProvider);
    final version = update.info?.version;
    if (update.stage != UpdateStage.available || version == null) return;
    _showNotice(
      currentL10n.aboutStartupUpdateFound(version),
      level: BannerLevel.info,
      duration: const Duration(seconds: 8),
      onTap: () => _router.push(Routes.about),
    );
  }

  void _maybeReportRuleRecovery() {
    if (_ruleRecoveryReported) return;
    final notices = ref.read(ruleDatabaseRecoveryProvider);
    if (notices.isEmpty) return;
    _ruleRecoveryReported = true;
    final rebuilt = notices.any((notice) => notice.status == 'rebuilt');
    _showNotice(
      currentL10n.databaseRecoveryNotice(rebuilt: rebuilt),
      level: rebuilt ? BannerLevel.warning : BannerLevel.info,
      duration: const Duration(seconds: 8),
    );
  }

  void _runDeferredStartupChecks() {
    if (!mounted) return;
    ScrollActivityGate.whenIdle(() {
      if (!mounted) return;
      _maybeApplyOnDemand();
      _maybeReportDbHealth();
    });
  }

  bool get _agreementAccepted => ref.read(initialAgreementProvider);

  Future<void> _maybeApplyOnDemand() async {
    if (!mounted || !_agreementAccepted) return;
    try {
      await ref.read(onDemandRunnerProvider).apply();
    } catch (_) {}
  }

  Future<void> _maybeApplyTileStart() async {
    if (!mounted || !_agreementAccepted) return;
    if (!await ref.read(tileBridgeProvider).consumeStartRequest()) return;
    if (!mounted) return;
    if (ref.read(powerProvider) == PowerState.stopped) {
      await ref.read(powerProvider.notifier).toggle();
    }
  }

  Future<void> _maybeApplyDeepLink() async {
    if (!mounted) return;
    final link = await ref.read(deepLinkBridgeProvider).consumeInitialLink();
    if (link != null) _handleDeepLink(link);
  }

  /// 「其他设置」Activity 的子入口会带着目标路由回到 MainActivity。
  Future<void> _maybeApplyNativeRoute() async {
    if (!mounted) return;
    final route = await ref
        .read(otherSettingsBridgeProvider)
        .consumeInitialRoute();
    if (route != null) _handleNativeRoute(route);
  }

  void _handleNativeRoute(String route) {
    if (!mounted) return;
    if (route == Routes.home) {
      unawaited(_goHomeAfterSync());
      return;
    }
    final context = rootNavigatorKey.currentContext;
    if (context != null) {
      if (route == Routes.modeSelect) {
        unawaited(openModeSelect(context));
        return;
      }
      if (route == Routes.modeOnboarding) {
        unawaited(openModeOnboarding(context));
        return;
      }
      if (route == '/settings/language') {
        unawaited(openLanguageSettings(context));
        return;
      }
      if (route == '/developer') {
        unawaited(openDeveloperSettings(context));
        return;
      }
      if (route == Routes.settings) {
        unawaited(openOtherSettings(context));
        return;
      }
      if (isBranchRoot(route)) {
        // 原生页面点 dock 切到仍由 Flutter 承载的 tab：切分支而不是压栈，
        // 否则会露出返回按钮。
        if (goToBranch(context, route)) {
          unawaited(_reloadNativePrefs());
        } else {
          _router.go(route);
        }
        return;
      }
    }
    _router.push(route);
  }

  /// 应用流量 / 网络工具箱 / 服务器页面 Activity 拉取的界面快照。
  Future<Map<String, Object?>> _rootSnapshot(String page, String screen) async {
    final context = rootNavigatorKey.currentContext;
    if (context == null) return <String, Object?>{};
    final container = ProviderScope.containerOf(context, listen: false);
    switch (page) {
      case 'traffic':
        return trafficPayload(context, container, screen: screen);
      case 'tools':
        return toolsPayload(context, container, screen: screen);
      case 'server':
        return serverPagePayload(context, container, screen: screen);
      default:
        return <String, Object?>{};
    }
  }

  /// 应用流量 / 网络工具箱 / 服务器页面 Activity 委托的交互动作。
  Future<Map<String, Object?>> _rootAction(
    String page,
    String screen,
    String action,
    Map<String, Object?> args,
  ) async {
    final context = rootNavigatorKey.currentContext;
    if (context == null) return <String, Object?>{};
    final container = ProviderScope.containerOf(context, listen: false);
    switch (page) {
      case 'traffic':
        return handleTrafficAction(
          context,
          container,
          screen,
          action,
          args,
        );
      case 'tools':
        return handleToolsAction(
          context,
          container,
          screen,
          action,
          args,
        );
      case 'server':
        return handleServerAction(
          context,
          container,
          screen,
          action,
          args,
        );
      default:
        return <String, Object?>{'ok': false};
    }
  }

  /// tab 页面（首页 / 功能中心 / 日志仪表盘）Activity 按需拉取的界面快照。
  Future<Map<String, Object?>> _tabSnapshot(String page) async {
    final context = rootNavigatorKey.currentContext;
    if (context == null) return <String, Object?>{};
    final container = ProviderScope.containerOf(context, listen: false);
    switch (page) {
      case TabPageKey.hub:
        return featureHubPayload(context, container);
      case TabPageKey.home:
        return homePayload(context, container);
      case TabPageKey.logs:
        return logsDashboardPayload(context, container);
      default:
        return <String, Object?>{};
    }
  }

  /// tab 页面 Activity 委托的交互动作：复用 Flutter 侧既有实现。
  Future<Map<String, Object?>> _tabAction(
    String action,
    Map<String, Object?> args,
  ) async {
    final context = rootNavigatorKey.currentContext;
    if (context == null) return <String, Object?>{};
    final container = ProviderScope.containerOf(context, listen: false);
    final homeResult = await handleHomeTabAction(context, container, action, args);
    if (homeResult.isNotEmpty) return homeResult;
    final logsResult = await handleLogsTabAction(context, container, action, args);
    if (logsResult.isNotEmpty) return logsResult;
    switch (action) {
      case 'openFeatureRoute':
        final route = args['route'] as String? ?? '';
        if (route.isEmpty) return <String, Object?>{};
        if (args['longPress'] == true) {
          container.read(logLongPressHintProvider.notifier).acknowledge();
        }
        final routeContext = rootNavigatorKey.currentContext;
        if (routeContext == null || !routeContext.mounted) {
          return <String, Object?>{};
        }
        final nativelyHandled = openLocation(routeContext, route);
        return <String, Object?>{'ok': true, 'flutter': !nativelyHandled};
      default:
        return <String, Object?>{};
    }
  }

  Future<void> _goHomeAfterSync() async {
    await _reloadNativePrefs();
    if (!mounted) return;
    _router.go(Routes.home);
  }

  void _handleDeepLink(String link) {
    if (!mounted) return;
    final url = parseSubscriptionDeepLink(link);
    if (url == null) {
      _showNotice(currentL10n.deepLinkImportInvalid, level: BannerLevel.error);
      return;
    }
    if (!_agreementAccepted) {
      _deferredImportUrl = url;
      return;
    }
    _importSubscription(url);
  }

  void _importSubscription(String url) {
    ref.read(pendingSubscriptionImportProvider.notifier).set(url);
    _router.go(Routes.subscriptions);
  }

  Future<void> _maybeReportDbHealth() async {
    if (_dbHealthReported || !mounted || !_agreementAccepted) return;
    _dbHealthReported = true;
    final health = await ref.read(dbWriteHealthProvider.notifier).refresh();
    if (!mounted || health.healthy) return;
    _showNotice(
      currentL10n.dbWriteUnhealthy(health.droppedRows, health.openFailures),
      level: BannerLevel.warning,
    );
  }

  @override
  void dispose() {
    _autoUpdateDelayTimer?.cancel();
    _autoUpdateDueTimer?.cancel();
    _autoBackupDelayTimer?.cancel();
    _autoBackupDueTimer?.cancel();
    _deferredStartupTimer?.cancel();
    _updateSubscription?.close();
    _autoBackupSettingsSub?.close();
    _autoBackupInfoSub?.close();
    _autoBackupHistorySub?.close();
    _davSub?.close();
    _lifecycle?.dispose();
    super.dispose();
  }

  Future<void> _maybeReportCrashRecovery() async {
    if (_crashRecoveryReported || !mounted || !_agreementAccepted) return;
    final notice = await ref
        .read(autoBackupBridgeProvider)
        .consumeCrashRecoveryNotice();
    if (!mounted || notice == null) return;
    _crashRecoveryReported = true;
    _showNotice(
      currentL10n.crashRecoveryExported(notice.path),
      level: BannerLevel.warning,
      duration: const Duration(seconds: 10),
    );
  }

  void _maybeRunAutoBackup() {
    if (_autoBackupChecking || !mounted || !_agreementAccepted) return;
    _autoBackupChecking = true;
    _autoBackupDelayTimer?.cancel();
    _autoBackupDelayTimer = Timer(_autoBackupDelay, _runAutoBackup);
  }

  Future<void> _runAutoBackup() async {
    _autoBackupDelayTimer = null;
    try {
      if (!mounted || !_agreementAccepted) return;
      final run = await ref.read(autoBackupRunnerProvider).runIfDue();
      if (!mounted) return;
      final retry =
          run.skip == AutoBackupSkip.busy || run.skip == AutoBackupSkip.failed;
      _armAutoBackupDue(
        retry
            ? DateTime.now().add(_autoBackupRetry).millisecondsSinceEpoch
            : run.dueAt,
      );
    } finally {
      _autoBackupChecking = false;
    }
  }

  void _armAutoBackupDue(int? dueAt) {
    _autoBackupDueTimer?.cancel();
    _autoBackupDueTimer = null;
    if (dueAt == null || !mounted) return;
    final state = WidgetsBinding.instance.lifecycleState;
    if (state != null && state != AppLifecycleState.resumed) return;
    final wait = dueAt - DateTime.now().millisecondsSinceEpoch;
    _autoBackupDueTimer = Timer(
      wait <= 0 ? _autoBackupRetry : Duration(milliseconds: wait + 1000),
      _maybeRunAutoBackup,
    );
  }

  void _maybeRunAutoUpdate() {
    if (_autoUpdateChecking || !mounted || !_agreementAccepted) {
      return;
    }
    _autoUpdateChecking = true;
    _autoUpdateDelayTimer = Timer(_autoUpdateDelay, _runAutoUpdate);
  }

  Future<void> _runAutoUpdate() async {
    _autoUpdateDelayTimer = null;
    try {
      if (!mounted || !_agreementAccepted) return;
      final run = await ref.read(autoUpdateRunnerProvider).runIfDue();
      if (!mounted) {
        return;
      }
      if (run.didRun) {
        ref.read(autoUpdateLastRunProvider.notifier).record(run);
      }
      _armAutoUpdateDue(
        run.skip == AutoUpdateSkip.busy
            ? DateTime.now().add(_autoUpdateBusyRetry).millisecondsSinceEpoch
            : run.dueAt,
      );
    } finally {
      _autoUpdateChecking = false;
    }
  }

  void _cancelAutoUpdateDue() {
    _autoUpdateDueTimer?.cancel();
    _autoUpdateDueTimer = null;
  }

  void _armAutoUpdateDue(int? dueAt) {
    _cancelAutoUpdateDue();
    if (dueAt == null || !mounted) return;
    final state = WidgetsBinding.instance.lifecycleState;
    if (state != null && state != AppLifecycleState.resumed) return;
    final wait = dueAt - DateTime.now().millisecondsSinceEpoch;
    _autoUpdateDueTimer = Timer(
      wait <= 0 ? _autoUpdateBusyRetry : Duration(milliseconds: wait + 1000),
      _maybeRunAutoUpdate,
    );
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(initialAgreementProvider, (_, accepted) {
      if (accepted) {
        _router.refresh();
        _maybeRunAutoBackup();
        _maybeCheckStartupUpdate();
        _maybeReportCrashRecovery();
        final deferred = _deferredImportUrl;
        if (deferred != null) {
          _deferredImportUrl = null;
          _importSubscription(deferred);
        }
      }
    });
    ref.listen(
      autoUpdateSettingsProvider.select(
        (s) =>
            (s.enabled, s.intervalHours, s.schedule, s.timeMinutes, s.sinceMs),
      ),
      (_, _) => _maybeRunAutoUpdate(),
    );
    ref.listen(
      autoBackupSettingsProvider.select(
        (s) => (s.enabled, s.intervalHours, s.retentionDays),
      ),
      (_, _) => _maybeRunAutoBackup(),
    );
    final mode = ref.watch(themeModeProvider);
    final seedColor = ref.watch(themeSeedProvider);
    final pureBlack = ref.watch(pureBlackProvider);
    final textScale = ref.watch(textScaleProvider);
    final haptic = ref.watch(hapticProvider);
    final fontFamily = ref.watch(selectedFontFamilyProvider);
    final showBackground = ref.watch(
      wallpaperPropsProvider.select(
        (props) =>
            props.enabled && props.file != null && props.file!.isNotEmpty,
      ),
    );
    final pair = AppThemePair(
      seedColor: seedColor,
      pureBlack: pureBlack,
      transparentPage: showBackground,
      fontFamily: fontFamily,
    );

    return MaterialApp.router(
      onGenerateTitle: (context) => context.l10n.appTitle,
      debugShowCheckedModeBanner: false,
      scaffoldMessengerKey: _messengerKey,
      routerConfig: _router,
      themeMode: switch (mode) {
        AppThemeMode.system => ThemeMode.system,
        AppThemeMode.light => ThemeMode.light,
        AppThemeMode.dark => ThemeMode.dark,
      },
      theme: _themes.of(pair.lightSpec),
      darkTheme: _themes.of(pair.darkSpec),
      localizationsDelegates: const [
        AppUiLocalizations.delegate,
        AppL10n.delegate,
        ...GlobalMaterialLocalizations.delegates,
      ],
      supportedLocales: AppL10n.supportedLocales,
      locale: ref.watch(appLocaleProvider),
      builder: (context, child) {
        setCurrentL10n(AppL10n.of(context));
        final glass = ref.watch(liquidGlassModeProvider);
        final content = BannerHost(
          stacked: false,
          topInset: 0,
          child: ScrollActivityScope(child: child ?? const SizedBox.shrink()),
        );
        return ThemeCrossFade(
          child: AppSystemUi(
            child: AppScopes(
              textScale: textScale,
              child: HapticFeedbackScope(
                enabled: haptic,
                child: AppHapticTapFeedback(
                  child: LiquidGlassScope(
                    enabled: glass.enabled,
                    quality: glass.quality,
                    child: LiquidGlassHost(
                      enabled: glass.enabled,
                      child: InitialAgreementGate(
                        child: WallpaperHost(
                          child: showBackground
                              ? WallpaperBackdrop(child: content)
                              : content,
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        );
      },
    );
  }
}
