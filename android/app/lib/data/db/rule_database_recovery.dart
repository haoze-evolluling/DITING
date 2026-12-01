library;

import 'dart:io';

import 'package:diting_android/data/db/storage_contract.dart';
import 'package:diting_android/data/native/db_health_bridge.dart';
import 'package:diting_android/data/native/runtime_events.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 启动前对规则库做一次自检；损坏时由原生侧备份整组文件后再让 App 重建。
///
/// 之所以要在任何连接打开之前做：Android 默认的 SQLite 错误处理在检测到
/// 损坏时会直接删除数据库文件（用户只看到规则突然消失），而且主进程里
/// sqflite / 引擎 / 导入进程共用同一个文件，必须先确认它可读。
class RuleDatabaseRecovery {
  const RuleDatabaseRecovery({
    required this.database,
    this.recovered = false,
    this.backupPath,
    this.detail,
  });

  final String database;

  final bool recovered;

  final String? backupPath;

  final String? detail;

  static final Map<String, RuleDatabaseRecovery> _checked = {};

  static final List<RuleDatabaseRecovery> _notices = [];

  /// 本进程内检测到并已恢复的库。
  static List<RuleDatabaseRecovery> get notices => List.unmodifiable(_notices);

  /// 同一进程内每个库只检查一次。Android 之外（单元测试/桌面）直接跳过。
  static Future<RuleDatabaseRecovery> ensureChecked(String database) async {
    final cached = _checked[database];
    if (cached != null) return cached;
    final result = await _check(database);
    _checked[database] = result;
    if (result.recovered) {
      _notices.add(result);
    }
    return result;
  }

  static Future<RuleDatabaseRecovery> _check(String database) async {
    final kind = DatabaseKind.fromFileName(database);
    if (!Platform.isAndroid || kind == null || !kind.isRules) {
      return RuleDatabaseRecovery(database: database);
    }
    try {
      final raw = await DbHealthBridge().preflight(database);
      final status = raw['status'] as String? ?? '';
      if (status != 'recovered') {
        if (status == 'failed') {
          RuntimeEvents.error(
            'db',
            'rule database recovery failed: $database (${raw['detail']})',
          );
        }
        return RuleDatabaseRecovery(database: database);
      }
      final backup = raw['backup'] as String?;
      final detail = raw['detail'] as String?;
      RuntimeEvents.error(
        'db',
        'rule database recovered: $database backup=$backup problem=$detail',
      );
      return RuleDatabaseRecovery(
        database: database,
        recovered: true,
        backupPath: backup,
        detail: detail,
      );
    } catch (error, stack) {
      debugPrint('rule database preflight failed for $database: $error\n$stack');
      RuntimeEvents.error('db', 'rule database preflight failed: $error');
      return RuleDatabaseRecovery(database: database);
    }
  }
}

/// 启动时发生过的规则库恢复；[main] 用它覆盖默认值，App 首帧后提示用户。
final ruleDatabaseRecoveryProvider = Provider<List<RuleDatabaseRecovery>>(
  (ref) => const [],
);
