library;

import 'dart:async';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/backup/backup_importer.dart';
import 'package:diting_android/data/backup/backup_models.dart';
import 'package:diting_android/data/native/auto_backup_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/backup_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

export 'package:diting_android/data/native/auto_backup_bridge.dart';

class AutoBackupSettings {
  const AutoBackupSettings({
    required this.enabled,
    required this.intervalHours,
    required this.retentionDays,
    required this.lastRunMs,
  });

  final bool enabled;
  final int intervalHours;
  final int retentionDays;
  final int lastRunMs;

  static const _hourMs = 60 * 60 * 1000;

  int get intervalMs => intervalHours * _hourMs;

  int? get nextDueMs => lastRunMs <= 0 ? null : lastRunMs + intervalMs;

  bool isDueAt(int nowMs) => lastRunMs <= 0 || nowMs >= lastRunMs + intervalMs;
}

final autoBackupSettingsProvider = Provider<AutoBackupSettings>((ref) {
  final settings = ref.watch(legacySettingsProvider);
  return AutoBackupSettings(
    enabled: settings.autoBackupEnabled,
    intervalHours: settings.autoBackupIntervalHours,
    retentionDays: settings.autoBackupRetentionDays,
    lastRunMs: settings.autoBackupLastRunMs,
  );
});

enum AutoBackupSkip { disabled, notDue, empty, busy, failed }

class AutoBackupRun {
  const AutoBackupRun({
    this.skip,
    this.itemCount = 0,
    this.fileName,
    this.error,
    this.dueAt,
  });

  final AutoBackupSkip? skip;
  final int itemCount;
  final String? fileName;
  final String? error;
  final int? dueAt;

  bool get didRun => skip == null;
}

class AutoBackupActions {
  AutoBackupActions(this._ref);

  final Ref _ref;

  void _bump() => _ref.read(legacySettingsRevisionProvider.notifier).bump();

  void setEnabled(bool enabled) {
    _ref.read(legacySettingsProvider).setAutoBackupEnabled(enabled);
    _bump();
  }

  void setIntervalHours(int hours) {
    _ref.read(legacySettingsProvider).setAutoBackupIntervalHours(hours);
    _bump();
  }

  void setRetentionDays(int days) {
    _ref.read(legacySettingsProvider).setAutoBackupRetentionDays(days);
    unawaited(_ref.read(autoBackupBridgeProvider).purge());
    _bump();
  }

  void markRun(int nowMs) {
    _ref.read(legacySettingsProvider).setAutoBackupLastRunMs(nowMs);
    _bump();
  }
}

final autoBackupActionsProvider = Provider<AutoBackupActions>(
  AutoBackupActions.new,
);

class AutoBackupRunner {
  AutoBackupRunner(this._ref);

  final Ref _ref;

  bool _running = false;

  Future<AutoBackupRun> runIfDue() async {
    final settings = _ref.read(autoBackupSettingsProvider);
    if (!settings.enabled) {
      return const AutoBackupRun(skip: AutoBackupSkip.disabled);
    }
    final now = DateTime.now().millisecondsSinceEpoch;
    if (!settings.isDueAt(now)) {
      return AutoBackupRun(
        skip: AutoBackupSkip.notDue,
        dueAt: settings.nextDueMs,
      );
    }
    return backupNow();
  }

  Future<BackupImportResult> restore(AutoBackupEntry entry) async {
    final dataset = _ref.read(activeDataSetProvider);
    final actions = _ref.read(backupActionsProvider);
    final read = await _ref.read(autoBackupBridgeProvider).read(entry.name);
    if (!_ref.mounted || _ref.read(activeDataSetProvider) != dataset) {
      return const BackupImportResult.cancelled();
    }
    if (!read.isOk) {
      return BackupImportResult.failed(
        read.error ?? currentL10n.transferHistoryRestoreFailed,
      );
    }
    return actions.importText(read.content!, sourceName: entry.name);
  }

  Future<BackupImportResult> restoreLatest() async {
    final dataset = _ref.read(activeDataSetProvider);
    final entries = await _ref.read(autoBackupBridgeProvider).list();
    if (!_ref.mounted || _ref.read(activeDataSetProvider) != dataset) {
      return const BackupImportResult.cancelled();
    }
    if (entries.isEmpty) {
      return BackupImportResult.failed(
        currentL10n.transferAutoBackupRestoreNoBackup,
      );
    }
    return restore(entries.first);
  }

  Future<AutoBackupRun> backupNow() async {
    if (_running) return const AutoBackupRun(skip: AutoBackupSkip.busy);
    _running = true;
    final now = DateTime.now().millisecondsSinceEpoch;
    try {
      final intervalMs = _ref.read(autoBackupSettingsProvider).intervalMs;
      final actions = _ref.read(autoBackupActionsProvider);
      final outcome = await _ref
          .read(backupActionsProvider)
          .exportToAutoBackup(BackupGroup.values.toSet());
      if (outcome.empty) {
        return const AutoBackupRun(skip: AutoBackupSkip.empty);
      }
      if (!outcome.saved) {
        return AutoBackupRun(skip: AutoBackupSkip.failed, error: outcome.error);
      }
      if (_ref.mounted) actions.markRun(now);
      return AutoBackupRun(
        itemCount: outcome.itemCount,
        fileName: outcome.fileName,
        dueAt: now + intervalMs,
      );
    } finally {
      _running = false;
    }
  }
}

final autoBackupRunnerProvider = Provider<AutoBackupRunner>(
  AutoBackupRunner.new,
);

final autoBackupBridgeProvider = Provider<AutoBackupBridge>(
  (ref) => AutoBackupBridge(),
);

final autoBackupInfoProvider = FutureProvider<AutoBackupInfo>((ref) {
  ref.watch(legacySettingsRevisionProvider);
  return ref.watch(autoBackupBridgeProvider).info();
});

final autoBackupHistoryProvider = FutureProvider<List<AutoBackupEntry>>((ref) {
  ref.watch(legacySettingsRevisionProvider);
  return ref.watch(autoBackupBridgeProvider).list();
});
