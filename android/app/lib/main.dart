import 'dart:async';
import 'dart:ui' show PlatformDispatcher;

import 'package:diting_android/app/app.dart';
import 'package:diting_android/app/debug_probe.dart';
import 'package:diting_android/data/errors/error_journal.dart';
import 'package:diting_android/data/native/auto_backup_bridge.dart';
import 'package:diting_android/data/native/runtime_events.dart';
import 'package:diting_android/data/db/app_database.dart';
import 'package:diting_android/data/db/datasets.dart';
import 'package:diting_android/data/db/rule_bootstrap.dart';
import 'package:diting_android/data/db/rule_database_recovery.dart';
import 'package:diting_android/data/db/storage_contract.dart';
import 'package:diting_android/data/db/rule_providers.dart';
import 'package:diting_android/data/fonts/font_repository.dart';
import 'package:diting_android/data/native/app_version.dart';
import 'package:diting_android/data/native/apps_bridge.dart';
import 'package:diting_android/data/native/automation_bridge.dart';
import 'package:diting_android/data/native/ca_bridge.dart';
import 'package:diting_android/data/native/diagnostics_bridge.dart';
import 'package:diting_android/data/native/dns_latency_bridge.dart';
import 'package:diting_android/data/native/launcher_icon_bridge.dart';
import 'package:diting_android/data/native/mitm_inspection_bridge.dart';
import 'package:diting_android/data/native/outbound_proxy_bridge.dart';
import 'package:diting_android/data/native/theme_color_bridge.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/data/server/server_legacy_migration.dart';
import 'package:diting_android/overlay/floating_log_main.dart';
import 'package:diting_android/state/appearance_providers.dart';
import 'package:diting_android/state/system_providers.dart';
import 'package:diting_android/state/ca_inspection_providers.dart';
import 'package:diting_android/state/diagnostics_providers.dart';
import 'package:diting_android/state/installed_apps_providers.dart';
import 'package:diting_android/state/launcher_icon_providers.dart';
import 'package:diting_android/state/mitm_inspection_providers.dart';
import 'package:diting_android/state/network_tools_providers.dart';
import 'package:diting_android/state/outbound_proxy_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

const _startupTrace = bool.fromEnvironment('DITING_STARTUP_TRACE');

final _startupWatch = Stopwatch()..start();
int _lastStageMs = 0;

void _stage(String label) {
  final now = _startupWatch.elapsedMilliseconds;
  RuntimeEvents.startup(label, now - _lastStageMs);
  _lastStageMs = now;
  if (_startupTrace) debugPrint('startup $label +${now}ms');
}

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  installDebugProbe();
  _installErrorHandlers();
  _capImageCache();
  RuntimeEvents.startup('begin', 0);

  final storeTask = loadLegacyPrefsStore();
  final versionTask = loadAppVersion();
  final systemColorTask = ThemeColorBridge().systemColor();
  final store = await storeTask;
  _stage('prefs');
  final settings = LegacySettings(store);
  unawaited(
    reconcileLauncherIcon(LauncherIconBridge(), settings.launcherIconStyleRaw),
  );
  final version = await versionTask;
  final systemColor = await systemColorTask;
  _stage('version');
  await _startApp(
    store,
    version,
    systemColor == null ? null : Color(systemColor),
  );
}

Future<void> _startApp(
  LegacyPrefsStore store,
  AppVersion version,
  Color? initialSystemColor,
) async {
  final settings = LegacySettings(store);
  final dataSet = DataSet.fromWorkModeValue(settings.workModeRaw);
  if (dataSet == DataSet.server) {
    await migrateLegacyServerData(store);
  }
  await AppDatabase.open(StorageContract.globalDatabase);
  _stage('open_global');
  final rules = await bootstrapRules(
    dataSet,
    DatasetSettings(store, dataSet.prefsContainer),
    versionCode: version.code,
    store: store,
  );
  _stage('rules');
  unawaited(AutomationBridge().reschedule());
  await FontRepository(settings: settings).registerAll();
  _stage('fonts');
  final container = ProviderContainer(
    overrides: [
      legacyPrefsStoreProvider.overrideWithValue(store),
      appVersionProvider.overrideWithValue(version),
      ruleDatabaseRecoveryProvider.overrideWithValue(
        RuleDatabaseRecovery.notices,
      ),
      startupRuleRepositoryProvider.overrideWithValue(rules.repository),
      installedAppsSourceProvider.overrideWithValue(
        MethodChannelInstalledAppsSource(),
      ),
      outboundProxyStoreProvider.overrideWithValue(
        MethodChannelOutboundProxyStore(),
      ),
      caCertificateServiceProvider.overrideWithValue(
        MethodChannelCaCertificateService(),
      ),
      mitmInspectionServiceProvider.overrideWithValue(
        MethodChannelMitmInspectionService(),
      ),
      diagnosticsRunnerProvider.overrideWithValue(
        GuardedDiagnosticsRunner(MethodChannelDiagnosticsRunner()),
      ),
      dnsLatencyRunnerProvider.overrideWithValue(
        MethodChannelDnsLatencyRunner(),
      ),
      systemColorProvider.overrideWith(
        () => SystemColorNotifier(initial: initialSystemColor),
      ),
    ],
  );
  WidgetsBinding.instance.addPostFrameCallback((_) {
    RuntimeEvents.startup('first_frame', _startupWatch.elapsedMilliseconds);
    AutoBackupBridge().markStartupHealthy();
    unawaited(AppDatabase.open(dataSet.logsDatabase));
  });
  runApp(
    UncontrolledProviderScope(container: container, child: const DitingApp()),
  );
  _stage('runApp');
}

void _installErrorHandlers() {
  final previousFlutterError = FlutterError.onError;
  FlutterError.onError = (details) {
    RuntimeEvents.error('flutter', details.exceptionAsString());
    appErrorJournal.capture(
      details.exception,
      domain: 'UI',
      source: 'flutter',
      stackTrace: details.stack,
    );
    if (previousFlutterError != null) {
      previousFlutterError(details);
    } else {
      FlutterError.presentError(details);
    }
  };
  PlatformDispatcher.instance.onError = (error, stack) {
    RuntimeEvents.error('dart', error, stack: stack);
    appErrorJournal.capture(
      error,
      domain: 'UI',
      source: 'dart',
      stackTrace: stack,
    );
    return false;
  };
}

void _capImageCache() {
  PaintingBinding.instance.imageCache
    ..maximumSize = 120
    ..maximumSizeBytes = 32 << 20;
}

@pragma('vm:entry-point')
Future<void> floatingLogMain() => runFloatingLog();
