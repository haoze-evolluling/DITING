library;

import 'dart:async';

import 'package:diting_android/data/db/database_recovery_policy.dart';
import 'package:diting_android/data/db/database_schema.dart';
import 'package:diting_android/data/db/rule_database_recovery.dart';
import 'package:diting_android/data/db/storage_contract.dart';
import 'package:flutter/foundation.dart';
import 'package:path/path.dart' as p;
import 'package:sqflite/sqflite.dart';

class AppDatabase {
  AppDatabase._();

  static Future<Database?> open(
    String fileName, {
    bool create = true,
    bool singleInstance = true,
  }) async {
    final kind = DatabaseKind.fromFileName(fileName);
    if (kind == null) {
      throw ArgumentError.value(fileName, 'fileName', 'unknown database');
    }
    // 所有库均先由原生侧做非破坏性检查；有效快照恢复后再交给 sqflite 打开。
    final recovery = await RuleDatabaseRecovery.ensureChecked(fileName);
    if (!recovery.canOpen) return null;
    final String path;
    try {
      path = p.join(await getDatabasesPath(), fileName);
    } on StateError {
      return null;
    }
    final exists = await databaseExists(path);
    if (!exists && !create) return null;
    final statements = DatabaseSchema.statementsFor(kind);
    Database? opened;
    var ready = false;
    try {
      final db = await openDatabase(
        path,
        version: StorageContract.schemaVersion,
        singleInstance: singleInstance,
        onConfigure: _configure,
        onCreate: (db, version) async {
          for (final statement in statements) {
            await db.execute(statement);
          }
          await db.execute('PRAGMA application_id = ${kind.applicationId}');
        },
        onUpgrade: (db, from, to) async {
          // 先补表，再迁移数据，最后建立索引；v6 重复 URL 不能先建唯一索引。
          await _createIfMissing(
            db,
            statements.where((sql) => sql.startsWith('CREATE TABLE ')).toList(),
          );
          await _migrate(db, kind, from);
          await _createIfMissing(db, statements);
        },
      );
      opened = db;
      if (await _applicationId(db) != kind.applicationId) {
        debugPrint('database application id mismatch: $fileName; file kept');
        return null;
      }
      await _repairSchema(db, kind);
      ready = true;
      // 规则库的快照由 bootstrap 在 JSON 恢复/预设初始化完成之后创建。
      if (!kind.isRules) unawaited(_scheduleBackup(fileName));
      return db;
    } on StateError catch (error) {
      debugPrint('database schema invalid: $fileName ($error); file kept');
      return null;
    } on DatabaseException catch (error) {
      debugPrint('database open failed: $fileName ($error); file kept');
      return null;
    } finally {
      if (!ready) await opened?.close();
    }
  }

  static Future<void> _configure(Database db) async {
    await db.execute('PRAGMA foreign_keys = ON');
    await db.execute('PRAGMA busy_timeout = 5000');
    await db.rawQuery('PRAGMA journal_mode = WAL');
    await db.execute('PRAGMA synchronous = NORMAL');
  }

  static Future<void> _scheduleBackup(String fileName) async {
    // 备份桥在原生侧获取写锁并检查点 WAL；这里无需关闭正在使用的仓库连接。
    // 快照失败只记录健康事件，不能影响已成功打开的数据库。
    await RuleDatabaseRecovery.backup(fileName);
  }

  static Future<void> _repairSchema(Database db, DatabaseKind kind) async {
    await db.transaction((txn) async {
      await _createIfMissing(txn, DatabaseSchema.statementsFor(kind));
    });
    final missing = <String>[];
    for (final table in DatabaseSchema.tableNamesFor(kind)) {
      final rows = await db.query(
        'sqlite_master',
        columns: ['name'],
        where: 'type = ? AND name = ?',
        whereArgs: ['table', table],
        limit: 1,
      );
      if (rows.isEmpty) missing.add(table);
    }
    if (missing.isNotEmpty) {
      throw StateError('${kind.fileName} missing tables: ${missing.join(',')}');
    }
  }

  static Future<int> _applicationId(Database db) async {
    final rows = await db.rawQuery('PRAGMA application_id');
    return (rows.firstOrNull?.values.firstOrNull as num?)?.toInt() ?? 0;
  }

  /// 逐版本迁移。`CREATE INDEX IF NOT EXISTS` 不会覆盖同名旧索引，
  /// 因此索引定义变化必须显式 drop 后由 [DatabaseSchema] 重建。
  static Future<void> _migrate(Database db, DatabaseKind kind, int from) async {
    if (kind == DatabaseKind.normalLogs ||
        kind == DatabaseKind.expressLogs ||
        kind == DatabaseKind.serverLogs) {
      if (from < 4) {
        for (final column in const [
          "clientIp TEXT NOT NULL DEFAULT ''",
          "clientName TEXT NOT NULL DEFAULT ''",
          "protocol TEXT NOT NULL DEFAULT ''",
          "upstreamProvider TEXT NOT NULL DEFAULT ''",
          "rcode TEXT NOT NULL DEFAULT ''",
          "cacheHit TEXT NOT NULL DEFAULT ''",
          'durationMs INTEGER NOT NULL DEFAULT 0',
          'ttl INTEGER',
        ]) {
          try {
            await db.execute('ALTER TABLE dns_log ADD COLUMN $column');
          } on DatabaseException catch (error) {
            if (!isRecoverableSchemaError(error)) rethrow;
            debugPrint('dns_log migration skipped existing column $column');
          }
        }
      }
    }
    if (from < 7 && kind.isRules) {
      await _mergeSubscriptionKinds(db);
    }
    if (from >= 3) return;
    if (kind == DatabaseKind.normalRules ||
        kind == DatabaseKind.expressRules ||
        kind == DatabaseKind.serverRules) {
      for (final name in const [
        'index_block_rule_pattern_important_appScope_appInverted_dnsType_isRegex',
        'index_allow_rule_pattern_important_appScope_appInverted_dnsType_isRegex',
      ]) {
        try {
          await db.execute('DROP INDEX IF EXISTS `$name`');
        } on DatabaseException catch (error) {
          if (!isRecoverableSchemaError(error)) rethrow;
          debugPrint('schema migration skipped missing index $name');
        }
      }
    }
  }

  /// v7：订阅不再区分「黑白名单 / hosts」收录类型。
  ///
  /// 旧版本允许同一条地址各建一条两种类型的订阅。这里按 URL 合并为一条
  /// （优先保留黑白名单订阅），删除重复订阅及其规则来源，并把保留下来的
  /// 旧 hosts 订阅标记为待重新导入，使其下一次更新时按全类型重新解析。
  static Future<void> _mergeSubscriptionKinds(Database db) async {
    const sourceTables = [
      'block_rule_source',
      'allow_rule_source',
      'rewrite_rule_source',
      'go_url_rule_source',
      'cosmetic_rule_source',
      'scriptlet_rule_source',
      'remove_param_rule_source',
      'ip_rule_source',
    ];
    const ruleFamilies = [
      ('block_rule', 'block_rule_source'),
      ('allow_rule', 'allow_rule_source'),
      ('rewrite_rule', 'rewrite_rule_source'),
      ('go_url_rule', 'go_url_rule_source'),
      ('cosmetic_rule', 'cosmetic_rule_source'),
      ('scriptlet_rule', 'scriptlet_rule_source'),
      ('remove_param_rule', 'remove_param_rule_source'),
      ('ip_rule', 'ip_rule_source'),
    ];

    final rows = await db.query(
      'subscription',
      columns: ['id', 'url', 'kind', 'ruleCount', 'lastUpdated'],
      orderBy: 'id ASC',
    );
    final byUrl = <String, List<Map<String, Object?>>>{};
    for (final row in rows) {
      byUrl.putIfAbsent('${row['url']}', () => []).add(row);
    }

    final victims = <int>[];
    final reimport = <int>[];
    for (final group in byUrl.values) {
      if (group.length == 1) {
        final row = group.single;
        if (row['kind'] != 'domain') {
          reimport.add(row['id']! as int);
        }
        continue;
      }
      final keeper = group.reduce((best, row) {
        final bestScore = _subscriptionKeepScore(best);
        final rowScore = _subscriptionKeepScore(row);
        for (var i = 0; i < rowScore.length; i++) {
          if (rowScore[i] != bestScore[i]) {
            return rowScore[i] > bestScore[i] ? row : best;
          }
        }
        return best;
      });
      for (final row in group) {
        final id = row['id']! as int;
        if (identical(row, keeper)) continue;
        victims.add(id);
      }
      if (keeper['kind'] != 'domain') {
        reimport.add(keeper['id']! as int);
      }
    }

    for (final id in victims) {
      final tags = ['sub_$id', 'staging_sub_$id'];
      for (final table in sourceTables) {
        await db.delete(
          table,
          where: 'source = ? OR source = ?',
          whereArgs: tags,
        );
      }
      await db.delete(
        'rule_version',
        where: 'group_id = ?',
        whereArgs: ['sub_$id'],
      );
      await db.delete('subscription', where: 'id = ?', whereArgs: [id]);
    }
    if (victims.isNotEmpty) {
      // 失去全部来源关联的规则不会再参与匹配，连同记录一起清掉。
      for (final (ruleTable, sourceTable) in ruleFamilies) {
        await db.execute(
          'DELETE FROM `$ruleTable` WHERE id NOT IN '
          '(SELECT ruleId FROM `$sourceTable`)',
        );
      }
    }
    if (reimport.isNotEmpty) {
      final placeholders = List.filled(reimport.length, '?').join(',');
      await db.update(
        'subscription',
        {'ruleSetHash': null},
        where: 'id IN ($placeholders)',
        whereArgs: reimport,
      );
    }
    await db.update('subscription', {'kind': 'domain'});
    await db.execute('DROP INDEX IF EXISTS `index_subscription_url_kind`');
  }

  /// 合并重复订阅时的保留优先级：黑白名单订阅优先，其次规则更多、
  /// 最近更新的那条；最终由 id 升序兜底，保证结果稳定。
  static List<int> _subscriptionKeepScore(Map<String, Object?> row) => [
    row['kind'] == 'domain' ? 1 : 0,
    (row['ruleCount'] as num?)?.toInt() ?? 0,
    (row['lastUpdated'] as num?)?.toInt() ?? 0,
  ];

  static Future<void> _createIfMissing(
    DatabaseExecutor db,
    List<String> statements,
  ) async {
    for (final statement in statements) {
      try {
        await db.execute(_withIfNotExists(statement));
      } on DatabaseException catch (error) {
        if (!isRecoverableSchemaError(error)) rethrow;
        debugPrint('schema patch skipped existing object: $error');
      }
    }
  }

  static String _withIfNotExists(String statement) {
    if (statement.startsWith('CREATE UNIQUE INDEX ')) {
      return statement.replaceFirst(
        'CREATE UNIQUE INDEX ',
        'CREATE UNIQUE INDEX IF NOT EXISTS ',
      );
    }
    if (statement.startsWith('CREATE INDEX ')) {
      return statement.replaceFirst(
        'CREATE INDEX ',
        'CREATE INDEX IF NOT EXISTS ',
      );
    }
    return statement.replaceFirst(
      'CREATE TABLE ',
      'CREATE TABLE IF NOT EXISTS ',
    );
  }
}
