library;

import 'dart:io';

import 'package:diting_android/data/db/database_file_recovery.dart';
import 'package:diting_android/data/db/storage_contract.dart';
import 'package:diting_android/data/native/db_health_bridge.dart';
import 'package:diting_android/data/native/runtime_events.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:path/path.dart' as p;
import 'package:sqflite/sqflite.dart';

/// 所有数据库打开前的非破坏性检查。失败时不能继续交给默认删库处理器。
class RuleDatabaseRecovery {
  const RuleDatabaseRecovery({
    required this.database,
    this.recovered = false,
    this.backupPath,
    this.detail,
    this.status = 'ok',
  });

  final String database;
  final bool recovered;
  final String? backupPath;
  final String? detail;
  final String status;

  bool get canOpen =>
      const {'ok', 'absent', 'restored', 'rebuilt'}.contains(status);

  static RuleDatabaseRecovery? lastResult(String database) =>
      _checked[database];
  static final Map<String, RuleDatabaseRecovery> _checked = {};
  static final Map<String, Future<RuleDatabaseRecovery>> _checking = {};
  static final List<RuleDatabaseRecovery> _notices = [];
  static List<RuleDatabaseRecovery> get notices => List.unmodifiable(_notices);

  @visibleForTesting
  static void resetForTesting() {
    _checked.clear();
    _checking.clear();
    _notices.clear();
  }

  static Future<RuleDatabaseRecovery> ensureChecked(String database) async {
    final cached = _checked[database];
    if (cached != null) return cached;
    final pending = _checking[database];
    if (pending != null) return pending;
    final future = _check(database);
    _checking[database] = future;
    try {
      final result = await future;
      if (result.canOpen) record(result);
      return result;
    } finally {
      _checking.remove(database);
    }
  }

  static void record(RuleDatabaseRecovery result) {
    if (result.canOpen) _checked[result.database] = result;
    if (result.recovered) {
      _notices.removeWhere((item) => item.database == result.database);
      _notices.add(result);
    }
  }

  static Future<void> backup(String database) async {
    final kind = DatabaseKind.fromFileName(database);
    if (kind == null) return;
    try {
      final ok = Platform.isAndroid
          ? (await DbHealthBridge().backup(database))['status'] == 'ok'
          : await const DatabaseFileRecovery().backup(
              p.join(await getDatabasesPath(), database),
              kind,
            );
      if (!ok) RuntimeEvents.error('db', 'database snapshot failed: $database');
    } catch (error) {
      debugPrint('database snapshot failed: $database ($error)');
    }
  }

  static Future<RuleDatabaseRecovery> _check(String database) async {
    final kind = DatabaseKind.fromFileName(database);
    if (kind == null) {
      return RuleDatabaseRecovery(database: database, status: 'failed');
    }
    try {
      final Map<String, Object?> raw;
      if (Platform.isAndroid) {
        raw = await DbHealthBridge().preflight(database);
      } else {
        final status = await const DatabaseFileRecovery().check(
          p.join(await getDatabasesPath(), database),
          kind,
        );
        raw = {'status': status};
      }
      final status = raw['status'] as String? ?? 'unavailable';
      final recovered = status == 'restored' || status == 'rebuilt';
      if (recovered || status == 'failed' || status == 'unavailable') {
        RuntimeEvents.error(
          'db',
          'database preflight: $database $status (${raw['detail']})',
        );
      }
      return RuleDatabaseRecovery(
        database: database,
        status: status,
        recovered: recovered,
        backupPath: raw['backup'] as String?,
        detail: raw['detail'] as String?,
      );
    } catch (error) {
      debugPrint('database preflight failed for $database: $error');
      return RuleDatabaseRecovery(
        database: database,
        status: 'unavailable',
        detail: '$error',
      );
    }
  }
}

final ruleDatabaseRecoveryProvider = Provider<List<RuleDatabaseRecovery>>(
  (ref) => const [],
);
