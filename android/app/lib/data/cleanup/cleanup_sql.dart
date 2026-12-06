library;

import 'package:diting_android/data/db/datasets.dart';
import 'package:diting_android/data/db/storage_contract.dart';
import 'package:diting_android/data/db/preset_whitelist.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:sqflite/sqflite.dart';

typedef CleanupRuleDatabase = ({DataSet dataSet, Database db});

extension CleanupRuleDatabaseMain on CleanupRuleDatabase {
  /// 普通数据集即历史“主库”，预设白名单只在主库落种子。
  bool get isMain => dataSet == DataSet.normal;
}

class CleanupDatabases {
  CleanupDatabases(this._open);

  final Future<Database?> Function(String fileName) _open;
  final Map<String, Database?> _cache = {};

  Future<Database?> of(String fileName) async => _cache.containsKey(fileName)
      ? _cache[fileName]
      : (_cache[fileName] = await _open(fileName));

  String get normalLogsFile => DataSet.normal.logsDatabase;

  Future<Database?> get main => of(normalLogsFile);

  Future<Database?> get app => of(StorageContract.globalDatabase);

  /// 规则库按数据集标注返回，调用方无需靠路径或缓存反推主库。
  Future<List<CleanupRuleDatabase>> ruleDatabases() async {
    final databases = <CleanupRuleDatabase>[];
    for (final dataSet in DataSet.values) {
      final db = await of(dataSet.ruleDatabase);
      if (db != null) databases.add((dataSet: dataSet, db: db));
    }
    return databases;
  }

  Future<List<Database>> runtimeDatabases() async {
    final databases = <Database>[];
    for (final dataSet in DataSet.values) {
      final db = await of(dataSet.logsDatabase);
      if (db != null) databases.add(db);
    }
    return databases;
  }
}

Future<int> deleteAllRows(DatabaseExecutor db, String table) async {
  if (!await _hasTable(db, table)) return 0;
  return db.delete(table);
}

Future<int> deleteRowsWhere(
  DatabaseExecutor db,
  String table,
  String where,
) async {
  if (!await _hasTable(db, table)) return 0;
  return db.delete(table, where: where);
}

Future<void> clearColumn(
  DatabaseExecutor db,
  String table,
  String column,
) async {
  if (await _hasTable(db, table)) await db.update(table, {column: null});
}

Future<bool> _hasTable(DatabaseExecutor db, String table) async {
  final rows = await db.query(
    'sqlite_master',
    columns: ['name'],
    where: 'type = ? AND name = ?',
    whereArgs: ['table', table],
    limit: 1,
  );
  return rows.isNotEmpty;
}

Future<int> deleteOrphanRows(
  DatabaseExecutor db,
  String ruleTable,
  String sourceTable,
) => deleteRowsWhere(
  db,
  ruleTable,
  'NOT EXISTS (SELECT 1 FROM $sourceTable s WHERE s.ruleId = $ruleTable.id)',
);

Future<void> resetSubscriptionImportState(
  DatabaseExecutor db, {
  required String table,
  required Map<String, Object?> values,
}) async {
  await db.update(table, values);
}

Future<void> deleteOrphanAutoUpdateItems(
  DatabaseExecutor db, {
  required String table,
  required String where,
}) async {
  if (await _hasTable(db, table)) await db.delete(table, where: where);
}

Future<List<({String domain, String group})>> loadPresetEntries({
  Future<String> Function()? load,
}) async {
  final asset =
      load ?? (() => rootBundle.loadString('assets/https_passthrough.txt'));
  try {
    return parsePresetWhitelist(await asset());
  } on FlutterError catch (error) {
    debugPrint('cleanup: preset whitelist asset unavailable ($error)');
    return const [];
  }
}
