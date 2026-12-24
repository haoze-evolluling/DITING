library;

import 'dart:convert';
import 'dart:io';
import 'dart:math';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/cleanup/data_cleanup_service.dart';
import 'package:diting_android/data/db/app_database.dart';
import 'package:diting_android/data/db/storage_contract.dart';
import 'package:diting_android/data/errors/error_presenter.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/developer_settings_bridge.dart';
import 'package:diting_android/state/cleanup_providers.dart';
import 'package:diting_android/state/log_providers.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

const _stressRowCount = 1000;

enum _DeveloperAction {
  stressLogs(glyphName: 'logs'),
  reportError(glyphName: 'error'),
  clearAllData(glyphName: 'clearAll', destructive: true),
  vacuum(glyphName: 'memory');

  const _DeveloperAction({required this.glyphName, this.destructive = false});

  final String glyphName;
  final bool destructive;

  String title(AppL10n l10n) => switch (this) {
    stressLogs => l10n.devStressLogs,
    reportError => l10n.devErrorReport,
    clearAllData => l10n.devClearAll,
    vacuum => l10n.devVacuum,
  };

  String subtitle(AppL10n l10n) => switch (this) {
    stressLogs => l10n.devStressLogsBody(_stressRowCount),
    reportError => l10n.devErrorReportBody,
    clearAllData => l10n.devClearAllBody,
    vacuum => l10n.devVacuumBody,
  };
}

/// 「开发者选项」页已重构为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/developersettings/`。
///
/// Flutter 侧负责下发界面快照，并在原生请求实验动作时复用既有的清理/压测实现。
Map<String, Object?> developerPayload(
  BuildContext context,
  ProviderContainer container,
) {
  final l10n = context.l10n;
  final actions = <Map<String, Object?>>[
    for (final action in _DeveloperAction.values)
      <String, Object?>{
        'key': action.name,
        'glyph': action.glyphName,
        'destructive': action.destructive,
        'title': action.title(l10n),
        'subtitle': action.subtitle(l10n),
      },
  ];
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'showBack': true,
    'title': l10n.devOptions,
    'warningTitle': l10n.devWarningTitle,
    'unlocked': l10n.devUnlocked,
    'locked': l10n.devLocked,
    'warning': l10n.devWarning,
    'storageTitle': l10n.devStorageTitle,
    'storageFilesTemplate': l10n
        .devStorageFiles(StorageContract.allDatabases.length, -987654)
        .replaceAll('-987654', '{kb}'),
    'experimental': l10n.devExperimental,
    'running': l10n.devRunning,
    'footerWarning': l10n.devFooterWarning(_stressRowCount),
    'cancel': l10n.devCancel,
    'run': l10n.devRun,
    'confirmBodyTemplate': l10n.devConfirmBody('{action}'),
    'restartNeeded': l10n.devRestartNeeded,
    'later': l10n.devLater,
    'quitNow': l10n.devQuitNow,
    'clearAllDone': l10n.devClearAllDone,
    'noticeInfo': l10n.errorSeverityInfo,
    'noticeSuccess': l10n.commonSuccess,
    'noticeWarning': l10n.errorSeverityWarning,
    'noticeError': l10n.errorSeverityError,
    'gotIt': l10n.commonGotIt,
    'actions': jsonEncode(actions),
  };
}

/// 启动「开发者选项」Activity。
Future<void> openDeveloperSettings(BuildContext context) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(developerSettingsBridgeProvider)
      .open(developerPayload(context, container));
}

/// 执行原生「开发者选项」页请求的实验动作，返回本地化结果文案。
Future<String> runDeveloperAction(WidgetRef ref, String action) async {
  final l10n = currentL10n;
  try {
    return switch (action) {
      'stressLogs' => await _stressLogs(ref, l10n),
      'reportError' => _reportError(l10n),
      'clearAllData' => (await ref
              .read(cleanupRunnerProvider)
              .run(CleanupAction.allData))
          .message,
      'vacuum' => await _vacuum(l10n),
      _ => '',
    };
  } catch (error) {
    return presentAppError(error, domain: 'SY', source: 'developer');
  }
}

Future<String> _stressLogs(WidgetRef ref, AppL10n l10n) async {
  final fileName = ref.read(activeLogDatabaseFileProvider);
  final db = await AppDatabase.open(fileName);
  if (db == null) return l10n.devStressNoDb;
  final now = DateTime.now().millisecondsSinceEpoch;
  final random = Random();
  final batch = db.batch();
  for (var index = 0; index < _stressRowCount; index++) {
    batch.insert('dns_log', {
      'timestamp': now - index * 1000,
      'queryName': 'stress-${index.toString().padLeft(4, '0')}.example.com',
      'queryType': 1,
      'result': index.isEven ? 'PASSED' : 'BLOCKED',
      'message': 'developer stress test',
      'cached': random.nextBool() ? 1 : 0,
      'packageName': 'com.haoze.diting',
    });
  }
  final inserted = (await batch.commit(noResult: true)).length;
  ref.read(dnsLogRevisionProvider.notifier).bump();
  return l10n.devStressDone('$inserted', fileName);
}

String _reportError(AppL10n l10n) {
  FlutterError.reportError(
    FlutterErrorDetails(
      exception: StateError(l10n.devTestException),
      library: 'diting.developer',
      context: ErrorDescription(l10n.devErrorReport),
    ),
  );
  return l10n.devErrorReported;
}

Future<String> _vacuum(AppL10n l10n) async {
  var freed = 0;
  final touched = <String>[];
  for (final fileName in StorageContract.allDatabases) {
    final db = await AppDatabase.open(fileName, create: false);
    if (db == null) continue;
    final file = File(db.path);
    final before = await file.length();
    await db.execute('VACUUM');
    freed += before - await file.length();
    touched.add(fileName);
  }
  if (touched.isEmpty) return l10n.devVacuumNoDb;
  final kb = (freed / 1024).round();
  return l10n.devVacuumDone(touched.join('、'), kb < 0 ? 0 : kb);
}
