library;

import 'dart:convert';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/backup/backup_importer.dart';
import 'package:diting_android/data/backup/backup_models.dart';
import 'package:diting_android/data/native/troubleshooting_log_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/auto_backup_providers.dart';
import 'package:diting_android/state/backup_providers.dart';
import 'package:diting_android/state/system_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

String _minuteText(DateTime time) {
  String two(int value) => value.toString().padLeft(2, '0');
  return '${time.year}-${two(time.month)}-${two(time.day)} '
      '${two(time.hour)}:${two(time.minute)}';
}

String _autoBackupStatus(AppL10n l10n, AutoBackupInfo? info) {
  final latest = info?.latestAt;
  if (latest == null) return l10n.transferAutoBackupNever;
  return l10n.transferAutoBackupLastAt(
    _minuteText(latest),
    info!.count,
    formatLogSize(info.totalBytes),
  );
}

/// 当前自动备份设置、信息、历史记录与 WebDAV 状态，供原生界面实时刷新。
Map<String, Object?> configTransferStatePayload(
  ProviderContainer container,
  AppL10n l10n,
) {
  final auto = container.read(autoBackupSettingsProvider);
  final info = container.read(autoBackupInfoProvider).value;
  final latest = info?.latestAt;
  final historyAsync = container.read(autoBackupHistoryProvider);
  final entries = historyAsync.value ?? const <AutoBackupEntry>[];
  final dav = container.read(davProvider);
  final historyStatus = historyAsync.hasError && !historyAsync.hasValue
      ? 'error'
      : historyAsync.isLoading && !historyAsync.hasValue
      ? 'loading'
      : 'ready';
  return <String, Object?>{
    'autoEnabled': auto.enabled,
    'autoIntervalHours': auto.intervalHours,
    'autoRetentionDays': auto.retentionDays,
    'intervalMin': LegacyBackupSettings.minAutoBackupIntervalHours,
    'intervalMax': LegacyBackupSettings.maxAutoBackupIntervalHours,
    'retentionMin': LegacyBackupSettings.minAutoBackupRetentionDays,
    'retentionMax': LegacyBackupSettings.maxAutoBackupRetentionDays,
    'autoIntervalText': l10n.transferAutoBackupIntervalValue(auto.intervalHours),
    'autoRetentionText': l10n.transferAutoBackupRetentionValue(
      auto.retentionDays,
    ),
    'autoStatusText': _autoBackupStatus(l10n, info),
    'autoRestoreSubtitle': latest == null
        ? l10n.transferAutoBackupRestoreNoBackup
        : l10n.transferAutoBackupRestoreLastAt(_minuteText(latest)),
    'autoLatestTime': latest == null ? '' : _minuteText(latest),
    'mainAutoSubtitle': auto.enabled
        ? l10n.transferAutoBackupIntervalValue(auto.intervalHours)
        : l10n.transferAutoDisabled,
    'mainHistorySubtitle': latest == null
        ? l10n.transferHistoryEmpty
        : l10n.transferEntryHistoryCount(info!.count, _minuteText(latest)),
    'historyStatus': historyStatus,
    'historyError': historyAsync.error?.toString() ?? '',
    'historyJson': jsonEncode([
      for (final entry in entries)
        <String, Object?>{
          'name': entry.name,
          'title': formatLogTimestamp(entry.modifiedAt),
          'subtitle': l10n.transferHistoryItemSubtitle(
            formatLogSize(entry.sizeBytes),
          ),
        },
    ]),
    'davServer': dav.server,
    'davUsername': dav.username,
    'davPassword': dav.password,
    'davPath': dav.path,
    'davStatus': dav.status.name,
    'davMessage': dav.message ?? '',
  };
}

String _outcomeText(AppL10n l10n, BackupGroupOutcome outcome) {
  final parts = <String>[];
  if (outcome.added > 0) parts.add(l10n.transferOutcomeAdded(outcome.added));
  if (outcome.updated > 0) {
    parts.add(l10n.transferOutcomeUpdated(outcome.updated));
  }
  if (outcome.skipped > 0) {
    parts.add(l10n.transferOutcomeSkipped(outcome.skipped));
  }
  return parts.isEmpty
      ? l10n.transferNoChange
      : parts.join(l10n.transferOutcomeSeparator);
}

Map<String, Object?> _dialogPayload({
  required String title,
  required String statusLabel,
  required bool failed,
  required String fatalError,
  required List<Map<String, String>> lines,
  required String doneLabel,
}) => <String, Object?>{
  'title': title,
  'statusLabel': statusLabel,
  'failed': failed,
  'fatalError': fatalError,
  'linesJson': jsonEncode(lines),
  'doneLabel': doneLabel,
};

/// 与 `BackupImportResultDialog` 一致的导入/恢复结果对话框数据。
Map<String, Object?> backupImportDialogPayload(
  AppL10n l10n, {
  required String title,
  required BackupImportResult result,
  String? doneLabel,
  String? failedLabel,
  String? summaryLabel,
}) {
  final lines = <Map<String, String>>[];
  if (result.failed) {
    lines.add({'style': 'errorSupporting', 'text': result.fatalError ?? ''});
  } else {
    lines.add({
      'style': 'title',
      'text':
          summaryLabel ??
          l10n.transferImportSummary(
            result.added,
            result.updated,
            result.skipped,
          ),
    });
    final sourceName = result.sourceName;
    if (sourceName != null) {
      lines.add({
        'style': 'supporting',
        'text': l10n.transferSourceFile(sourceName),
      });
    }
    final occurredAt = result.occurredAt;
    if (occurredAt != null) {
      lines.add({
        'style': 'supporting',
        'text': l10n.transferExportedAt(_minuteText(occurredAt)),
      });
    }
    for (final outcome in result.changed) {
      lines.add({
        'style': 'body',
        'text': l10n.transferOutcomeRow(
          outcome.group.title(l10n),
          _outcomeText(l10n, outcome),
        ),
      });
    }
    for (final outcome in result.failedGroups) {
      lines.add({
        'style': 'errorSupporting',
        'text': l10n.transferFailedGroupRow(
          outcome.group.title(l10n),
          outcome.error ?? '',
        ),
      });
    }
    if (result.changed.isEmpty && result.failedGroups.isEmpty) {
      lines.add({'style': 'body', 'text': l10n.transferNothingChanged});
    }
    if (result.subscriptionCount > 0) {
      lines.add({
        'style': 'body',
        'text': l10n.transferSubscriptionsNote(result.subscriptionCount),
      });
    }
  }
  return _dialogPayload(
    title: title,
    statusLabel: result.failed
        ? (failedLabel ?? l10n.transferImportFailedChip)
        : (doneLabel ?? l10n.transferImportDoneChip),
    failed: result.failed,
    fatalError: result.fatalError ?? '',
    lines: lines,
    doneLabel: l10n.transferDone,
  );
}

/// 与 `_DavImportDialog` 一致：来自云端的恢复结果对话框数据。
Map<String, Object?> _webdavDialogPayload(
  AppL10n l10n,
  BackupImportResult result,
) {
  final lines = <Map<String, String>>[];
  if (result.failed) {
    lines.add({'style': 'errorSupporting', 'text': result.fatalError ?? ''});
  } else {
    lines.add({
      'style': 'title',
      'text': l10n.webdavRestoreSummary(
        result.added,
        result.updated,
        result.skipped,
      ),
    });
    for (final outcome in result.changed) {
      lines.add({
        'style': 'body',
        'text': l10n.webdavOutcomeRow(
          outcome.group.title(l10n),
          outcome.added,
          outcome.skipped,
        ),
      });
    }
    for (final outcome in result.failedGroups) {
      lines.add({
        'style': 'errorSupporting',
        'text': l10n.transferFailedGroupRow(
          outcome.group.title(l10n),
          outcome.error ?? '',
        ),
      });
    }
    if (result.changed.isEmpty && result.failedGroups.isEmpty) {
      lines.add({'style': 'body', 'text': l10n.webdavNothingChanged});
    }
  }
  return _dialogPayload(
    title: l10n.webdavRestoreTitle,
    statusLabel: result.failed
        ? l10n.webdavRestoreFailed
        : l10n.webdavRestoreDone,
    failed: result.failed,
    fatalError: result.fatalError ?? '',
    lines: lines,
    doneLabel: l10n.transferDone,
  );
}

Map<String, Object?> _restoreResultReply(
  AppL10n l10n,
  BackupImportResult result,
) => <String, Object?>{
  'dialog': backupImportDialogPayload(
    l10n,
    title: l10n.transferRestoreResultTitle,
    result: result,
    doneLabel: l10n.transferRestoreDoneChip,
    failedLabel: l10n.transferRestoreFailedChip,
    summaryLabel: l10n.transferRestoreSummary(
      result.added,
      result.updated,
      result.skipped,
    ),
  ),
};

Set<BackupGroup> _groupsFromArgs(Object? raw) {
  if (raw is! List) return <BackupGroup>{};
  return <BackupGroup>{
    for (final key in raw) ?BackupGroup.fromKey(key is String ? key : null),
  };
}

/// 处理原生侧发起的请求，复用 Flutter 侧既有实现。
///
/// 返回值为原生侧可解析的 `Map<String, Object?>`：`message` 走提示条/对话框，
/// `dialog` 为导入/恢复结果对话框数据。
Future<Map<String, Object?>> handleConfigTransferRequest(
  ProviderContainer container,
  String method,
  Map<String, Object?> args, {
  AppL10n? localization,
}) async {
  final l10n = localization ?? currentL10n;
  switch (method) {
    case 'export':
      final outcome = await container
          .read(backupActionsProvider)
          .exportToDocument(_groupsFromArgs(args['groups']));
      if (outcome.cancelled) {
        return {'message': l10n.transferExportCancelled};
      }
      if (outcome.error != null) return {'message': outcome.error!};
      final export = outcome.result;
      if (export == null) return {'message': l10n.transferExportEmpty};
      final skipped = export.skipped.isEmpty
          ? ''
          : l10n.transferExportSkipped(export.skipped.length);
      return {
        'message':
            '${l10n.transferExportDone(export.included.length, export.totalItems)}$skipped',
      };
    case 'import':
      final result = await container
          .read(backupActionsProvider)
          .importFromDocument();
      if (result.cancelled) return {'cancelled': true};
      return {
        'dialog': backupImportDialogPayload(
          l10n,
          title: l10n.transferImportTitle,
          result: result,
        ),
      };
    case 'setAutoEnabled':
      final value = args['value'];
      if (value is bool) {
        container.read(autoBackupActionsProvider).setEnabled(value);
      }
      return const {};
    case 'setAutoInterval':
      final value = args['value'];
      if (value is int &&
          container.read(autoBackupSettingsProvider).enabled) {
        container.read(autoBackupActionsProvider).setIntervalHours(value);
      }
      return const {};
    case 'setAutoRetention':
      final value = args['value'];
      if (value is int &&
          container.read(autoBackupSettingsProvider).enabled) {
        container.read(autoBackupActionsProvider).setRetentionDays(value);
      }
      return const {};
    case 'backupNow':
      final run = await container.read(autoBackupRunnerProvider).backupNow();
      if (run.didRun) {
        return {'message': l10n.transferAutoBackupDone(run.itemCount)};
      }
      if (run.error != null) return {'message': run.error!};
      if (run.skip == AutoBackupSkip.empty) {
        return {'message': l10n.transferAutoBackupEmpty};
      }
      return const {'message': ''};
    case 'restoreLatest':
      final result = await container
          .read(autoBackupRunnerProvider)
          .restoreLatest();
      return _restoreResultReply(l10n, result);
    case 'restoreHistory':
      final name = args['name'];
      final entries = await container.read(autoBackupBridgeProvider).list();
      AutoBackupEntry? entry;
      for (final item in entries) {
        if (item.name == name) {
          entry = item;
          break;
        }
      }
      if (entry == null) {
        return _restoreResultReply(
          l10n,
          BackupImportResult.failed(l10n.transferHistoryRestoreFailed),
        );
      }
      final result = await container
          .read(autoBackupRunnerProvider)
          .restore(entry);
      return _restoreResultReply(l10n, result);
    case 'davUpdate':
      final field = args['field'];
      final value = args['value'];
      if (field is String && value is String) {
        final notifier = container.read(davProvider.notifier);
        notifier.update((state) {
          return switch (field) {
            'server' => state.copyWith(
              server: value,
              status: DavStatus.idle,
            ),
            'username' => state.copyWith(
              username: value,
              status: DavStatus.idle,
            ),
            'password' => state.copyWith(password: value),
            _ => state.copyWith(path: value),
          };
        });
      }
      return const {};
    case 'davTest':
      await container.read(davProvider.notifier).test();
      return const {};
    case 'davReset':
      container.read(davProvider.notifier).reset();
      return const {};
    case 'davUpload':
      final actions = container.read(backupActionsProvider);
      final export = await actions.export(BackupGroup.values.toSet());
      if (export.isEmpty) return {'message': l10n.webdavNoConfig};
      final result = await container
          .read(davProvider.notifier)
          .upload(export.content);
      return {
        'message': result.succeeded
            ? l10n.webdavUploadedCount(
                export.included.length,
                export.totalItems,
              )
            : (result.error ?? l10n.webdavUploadFailed),
      };
    case 'davDownload':
      final text = await container.read(davProvider.notifier).download();
      if (text == null) {
        return {
          'message':
              container.read(davProvider).message ?? l10n.webdavNoCloudBackup,
        };
      }
      final result = await container
          .read(backupActionsProvider)
          .importText(text, sourceName: DavNotifier.remoteFileName);
      return {'dialog': _webdavDialogPayload(l10n, result)};
  }
  return const {};
}
