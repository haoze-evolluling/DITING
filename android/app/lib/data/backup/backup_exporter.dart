library;

import 'dart:convert';
import 'dart:io';

import 'package:diting_android/app/l10n/l10n.dart';

import 'package:diting_android/data/backup/backup_models.dart';
import 'package:diting_android/data/backup/rust_backup_core.dart';
import 'package:diting_android/data/db/rule_repository.dart';
import 'package:diting_android/data/db/subscription_models.dart';
import 'package:diting_android/data/db/subscription_repository.dart';
import 'package:diting_android/data/prefs/legacy_settings.dart';
import 'package:diting_android/data/vpn/cache_presets.dart';
import 'package:diting_android/data/wallpaper/wallpaper_models.dart';
import 'package:diting_android/data/vpn/dns_config_builder.dart';
import 'package:diting_android/data/vpn/provider_store.dart';
import 'package:sqflite/sqflite.dart';

part 'backup_export_snapshot.dart';

class BackupExportSource {
  const BackupExportSource({
    required this.settings,
    required this.database,
    this.onSkip,
  });

  final LegacySettings settings;

  final Database? database;

  final void Function(String message)? onSkip;
}

class BackupExportResult {
  const BackupExportResult({
    required this.content,
    required this.fileName,
    required this.included,
    required this.counts,
    this.skipped = const [],
  });

  final String content;
  final String fileName;
  final List<BackupGroup> included;

  final Map<BackupGroup, int> counts;

  final List<String> skipped;

  int get totalItems => counts.values.fold(0, (sum, value) => sum + value);

  bool get isEmpty => totalItems == 0;

  BackupExportResult withContent(String content) => BackupExportResult(
    content: content,
    fileName: fileName,
    included: included,
    counts: counts,
    skipped: skipped,
  );
}

typedef BackupChunkSink = Future<void> Function(String chunk);

class BackupFileExport {
  BackupFileExport({
    required this.file,
    required this.directory,
    required this.result,
  });

  final File file;
  final Directory directory;
  final BackupExportResult result;

  Future<void> dispose() async {
    try {
      if (await directory.exists()) {
        await directory.delete(recursive: true);
      }
    } catch (_) {}
  }
}

class BackupExporter {
  const BackupExporter();

  Future<BackupExportResult> export(
    BackupExportSource source, {
    Set<BackupGroup>? groups,
  }) async {
    final fileExport = await exportFile(source, groups: groups);
    try {
      final content = await fileExport.file.readAsString();
      return fileExport.result.withContent(content);
    } finally {
      await fileExport.dispose();
    }
  }

  Future<BackupFileExport> exportFile(
    BackupExportSource source, {
    Set<BackupGroup>? groups,
  }) async {
    final selected = groups ?? BackupGroup.values.toSet();
    final fields = await _snapshot(source, selected);
    final now = DateTime.now();
    final directory = await Directory.systemTemp.createTemp('diting-backup-');
    final file = File('${directory.path}${Platform.pathSeparator}backup.json');
    try {
      final answer = RustBackupCore.instance.exportDocument({
        'nowMs': now.millisecondsSinceEpoch,
        'groups': [
          for (final group in BackupGroup.values)
            if (selected.contains(group)) group.key,
        ],
        'fields': fields,
        'outputPath': file.path,
      });
      final error = answer['error'];
      if (error != null) {
        final detail = answer['detail'];
        throw StateError(
          'backup export failed: $error${detail == null ? '' : ' ($detail)'}',
        );
      }
      final content = answer['content'];
      if (content is String) {
        await file.writeAsString(content, flush: true);
      }

      final included = <BackupGroup>[
        for (final key in answer['included'] as List? ?? const [])
          ?BackupGroup.fromKey('$key'),
      ];
      final rawCounts = answer['counts'] as Map? ?? const {};
      final counts = <BackupGroup, int>{
        for (final group in included) group: rawCounts[group.key] as int? ?? 0,
      };
      final skipped = <String>[
        for (final entry in answer['skipped'] as List? ?? const [])
          _skipMessage(entry),
      ];
      for (final message in skipped) {
        source.onSkip?.call(message);
      }

      return BackupFileExport(
        file: file,
        directory: directory,
        result: BackupExportResult(
          content: '',
          fileName:
              '${BackupFormat.fileNamePrefix}-${BackupFormat.stampOf(now)}.json',
          included: included,
          counts: counts,
          skipped: skipped,
        ),
      );
    } catch (_) {
      try {
        await directory.delete(recursive: true);
      } catch (_) {}
      rethrow;
    }
  }

  Future<BackupExportResult> exportTo(
    BackupChunkSink sink,
    BackupExportSource source, {
    Set<BackupGroup>? groups,
  }) async {
    final fileExport = await exportFile(source, groups: groups);
    try {
      await for (final chunk in fileExport.file.openRead().transform(
        utf8.decoder,
      )) {
        if (chunk.isNotEmpty) await sink(chunk);
      }
      return fileExport.result;
    } finally {
      await fileExport.dispose();
    }
  }

  static String _skipMessage(Object? entry) {
    final key = entry is Map ? entry['group'] : null;
    final reason = entry is Map ? entry['reason'] : null;
    final group = BackupGroup.fromKey(key is String ? key : null);
    final title = group?.title(currentL10n) ?? '$key';
    return currentL10n.backupSkipMessage(title, _reasonMessage('$reason'));
  }

  static String _reasonMessage(String reason) => switch (reason) {
    'providersInvalidJson' => currentL10n.backupErrProvidersInvalidJson,
    'bootstrapInvalidJson' => currentL10n.backupErrBootstrapInvalidJson,
    _ => reason,
  };
}
