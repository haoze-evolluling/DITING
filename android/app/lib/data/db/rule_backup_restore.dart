library;

import 'dart:convert';

import 'package:diting_android/data/backup/backup_importer.dart';
import 'package:diting_android/data/db/rule_database_recovery.dart';
import 'package:diting_android/data/db/storage_contract.dart';
import 'package:diting_android/data/native/auto_backup_bridge.dart';
import 'package:diting_android/data/native/db_health_bridge.dart';
import 'package:diting_android/data/native/runtime_events.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:flutter/foundation.dart';
import 'package:sqflite/sqflite.dart';

typedef AutoBackupReader = Future<AutoBackupRead> Function(String name);
typedef DatabasePreflight = Future<Map<String, Object?>> Function(String name);

class RuleBackupRestorer {
  RuleBackupRestorer({
    Future<List<AutoBackupEntry>> Function()? listBackups,
    AutoBackupReader? readBackup,
    DatabasePreflight? preflight,
    Future<Map<String, Object?>> Function(String name)? backup,
    AutoBackupBridge? backups,
    DbHealthBridge? health,
  }) : _listBackups =
           listBackups ?? (() => (backups ?? AutoBackupBridge()).list()),
       _readBackup =
           readBackup ?? ((name) => (backups ?? AutoBackupBridge()).read(name)),
       _preflight =
           preflight ??
           ((name) => (health ?? DbHealthBridge()).preflight(name)),
       _backup =
           backup ?? ((name) => (health ?? DbHealthBridge()).backup(name));

  final Future<List<AutoBackupEntry>> Function() _listBackups;
  final AutoBackupReader _readBackup;
  final DatabasePreflight _preflight;
  final Future<Map<String, Object?>> Function(String name) _backup;

  Future<RuleDatabaseRecovery?> restore({
    required String database,
    required LegacyPrefsStore store,
    required String prefsContainer,
    required Database db,
    required BackupImporter importer,
  }) async {
    if (DatabaseKind.fromFileName(database)?.isRules != true) return null;
    final cached = RuleDatabaseRecovery.lastResult(database);
    final status = cached?.status ?? (await _preflight(database))['status'];
    if (status != 'rebuilt') return null;
    final entries = [...await _listBackups()]
      ..sort((a, b) => b.modifiedAt.compareTo(a.modifiedAt));
    for (final entry in entries) {
      try {
        final read = await _readBackup(entry.name);
        if (!read.isOk) continue;
        final content = _databaseOnly(read.content!);
        if (content == null) continue;
        final result = await importer.import(
          content,
          BackupImportTarget(
            store: store,
            database: db,
            dnsContainer: prefsContainer,
          ),
          sourceName: entry.name,
          requireComplete: true,
        );
        if (result.failed || result.failedGroups.isNotEmpty) continue;
        // 导入已提交之后，快照失败不能再次导入更旧的备份。
        try {
          final snapshot = await _backup(database);
          if (snapshot['status'] != 'ok') {
            RuntimeEvents.error(
              'db',
              'restored rule snapshot failed: $database',
            );
          }
        } catch (error) {
          debugPrint('restored rule snapshot failed: $error');
        }
        return RuleDatabaseRecovery(
          database: database,
          recovered: true,
          status: 'restored',
          backupPath: entry.name,
          detail: 'json_backup',
        );
      } catch (error) {
        debugPrint('automatic rule backup ${entry.name} rejected: $error');
      }
    }
    return RuleDatabaseRecovery(
      database: database,
      recovered: true,
      status: 'rebuilt',
      detail: 'no_valid_backup',
    );
  }

  // JSON 兜底只恢复数据库。DNS/代理/外观/系统设置属于当前配置，不能回退。
  static String? _databaseOnly(String content) {
    final root = jsonDecode(content);
    if (root is! Map || root['format'] != 'diting-backup') return null;
    final data = root['data'];
    if (data is! Map) return null;
    const groups = {
      'subscriptions',
      'domainRules',
      'rewriteDomain',
      'rewriteCname',
      'addressRules',
    };
    final filtered = <String, Object?>{
      for (final key in groups)
        if (data.containsKey(key)) key: data[key],
    };
    if (filtered.isEmpty) return null;
    return jsonEncode({
      ...root,
      'data': filtered,
      'selection': filtered.keys.toList(),
    });
  }
}
