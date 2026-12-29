library;

import 'dart:convert';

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

class BackupExporter {
  const BackupExporter();

  static const _chunkCodeUnits = 64 * 1024;

  Future<BackupExportResult> export(
    BackupExportSource source, {
    Set<BackupGroup>? groups,
  }) async {
    final buffer = StringBuffer();
    final result = await exportTo(
      (chunk) async => buffer.write(chunk),
      source,
      groups: groups,
    );
    return result.withContent(buffer.toString());
  }

  Future<BackupExportResult> exportTo(
    BackupChunkSink sink,
    BackupExportSource source, {
    Set<BackupGroup>? groups,
  }) async {
    final selected = groups ?? BackupGroup.values.toSet();
    final fields = await _snapshot(source, selected);
    final now = DateTime.now();
    final answer = RustBackupCore.instance.exportDocument({
      'nowMs': now.millisecondsSinceEpoch,
      'groups': [
        for (final group in BackupGroup.values)
          if (selected.contains(group)) group.key,
      ],
      'fields': fields,
    });

    final content = answer['content'] as String? ?? '';
    for (final chunk in _chunks(content)) {
      await sink(chunk);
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

    return BackupExportResult(
      content: '',
      fileName:
          '${BackupFormat.fileNamePrefix}-${BackupFormat.stampOf(now)}.json',
      included: included,
      counts: counts,
      skipped: skipped,
    );
  }

  static Iterable<String> _chunks(String content) sync* {
    if (content.length <= _chunkCodeUnits) {
      yield content;
      return;
    }
    var start = 0;
    while (start < content.length) {
      var end = start + _chunkCodeUnits < content.length
          ? start + _chunkCodeUnits
          : content.length;
      if (end < content.length) {
        final last = content.codeUnitAt(end - 1);
        final next = content.codeUnitAt(end);
        if (last >= 0xD800 &&
            last <= 0xDBFF &&
            next >= 0xDC00 &&
            next <= 0xDFFF) {
          // Each sink encodes its chunk separately. Keep surrogate pairs in
          // one chunk so UTF-8 conversion preserves the original character.
          end--;
        }
      }
      yield content.substring(start, end);
      start = end;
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
