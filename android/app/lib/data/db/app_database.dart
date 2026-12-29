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
    await RuleDatabaseRecovery.backup(fileName);
  }

  static Future<void> _repairSchema(Database db, DatabaseKind kind) async {
    final statements = DatabaseSchema.statementsFor(kind);
    final requiredTables = DatabaseSchema.tableNamesFor(kind);
    final expected = <String>{
      ...requiredTables,
      for (final statement in statements)
        ?DatabaseSchema.objectNameFor(statement),
    };
    final existing = await _schemaObjects(db);
    if (expected.every(existing.contains)) return;
    await db.transaction((txn) async {
      await _createIfMissing(txn, statements);
    });
    final after = await _schemaObjects(db);
    final missing = requiredTables.where((table) => !after.contains(table));
    if (missing.isNotEmpty) {
      throw StateError('${kind.fileName} missing tables: ${missing.join(',')}');
    }
  }

  static Future<Set<String>> _schemaObjects(Database db) async {
    final rows = await db.query(
      'sqlite_master',
      columns: ['name'],
      where: "type IN ('table', 'index', 'trigger')",
    );
    return {
      for (final row in rows)
        if (row['name'] case final String name) name,
    };
  }

  static Future<int> _applicationId(Database db) async {
    final rows = await db.rawQuery('PRAGMA application_id');
    return (rows.firstOrNull?.values.firstOrNull as num?)?.toInt() ?? 0;
  }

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
      await db.delete(
        'subscription_auto_update_item',
        where: 'subscriptionId = ?',
        whereArgs: [id],
      );
      await db.delete('subscription', where: 'id = ?', whereArgs: [id]);
    }
    if (victims.isNotEmpty) {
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
