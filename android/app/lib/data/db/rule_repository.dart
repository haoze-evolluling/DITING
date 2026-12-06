library;

import 'package:diting_android/data/rust/rust_rule_store_core.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/ui/scroll_activity.dart';
import 'package:sqflite/sqflite.dart';

part 'rule_repository_app_scope.dart';

class RuleRepository {
  RuleRepository(this._db, {this.sourceFile});

  final Database _db;

  final String? sourceFile;

  String get databasePath => _db.path;

  static final ({
    Map<RuleKind, ({String table, String sourceTable})> tables,
    List<String> userSources,
  })
  _core = _coreTables();

  static final Map<RuleKind, ({String table, String sourceTable})> _tables =
      _core.tables;

  static final List<String> userSources = _core.userSources;

  static const loadPageSize = 800;

  static ({
    Map<RuleKind, ({String table, String sourceTable})> tables,
    List<String> userSources,
  })
  _coreTables() {
    final answer = RustRuleStoreCore.instance.plan({'op': 'tables'});
    ({String table, String sourceTable}) pair(String key) {
      final record = (answer[key] as Map?) ?? const {};
      return (
        table: '${record['table']}',
        sourceTable: '${record['sourceTable']}',
      );
    }

    final sources = [
      for (final source in answer['userSources'] as List? ?? const [])
        '$source',
    ];
    return (
      tables: {
        RuleKind.block: pair('block'),
        RuleKind.allow: pair('allow'),
        RuleKind.rewrite: pair('rewrite'),
      },
      userSources: sources,
    );
  }

  static String _kindKey(RuleKind kind) => switch (kind) {
    RuleKind.block => 'block',
    RuleKind.allow => 'allow',
    RuleKind.rewrite => 'rewrite',
  };

  Future<Map<RuleKind, List<MockRule>>> loadAll() async {
    final subscriptions = await _subscriptionNames();
    return {
      for (final kind in RuleKind.values)
        kind: await _loadKindPage(kind, subscriptions),
    };
  }

  Future<List<MockRule>> loadKind(RuleKind kind) async =>
      _loadKindPage(kind, await _subscriptionNames());

  Future<Map<int, String>> subscriptionNames() => _subscriptionNames();

  Future<({int instance, bool dirty})?> readRuleListState() async {
    try {
      final stateRows = await _db.query(
        'rule_list_cache_state',
        columns: ['instance'],
        where: 'id = 1',
        limit: 1,
      );
      if (stateRows.isEmpty) return null;
      final dirtyRows = await _db.query(
        'rule_list_cache_dirty',
        columns: ['id'],
        where: 'id = 1',
        limit: 1,
      );
      return (
        instance: (stateRows.first['instance'] as num).toInt(),
        dirty: dirtyRows.isNotEmpty,
      );
    } on DatabaseException {
      return null;
    }
  }

  Future<bool> readRuleListDirty() async {
    try {
      final rows = await _db.query(
        'rule_list_cache_dirty',
        columns: ['id'],
        where: 'id = 1',
        limit: 1,
      );
      return rows.isNotEmpty;
    } on DatabaseException {
      return false;
    }
  }

  Future<void> clearRuleListDirty() async {
    try {
      await _db.delete('rule_list_cache_dirty', where: 'id = 1');
    } on DatabaseException {
      return;
    }
  }

  Future<List<MockRule>> loadKindPage(
    RuleKind kind, {
    int? beforeId,
    int limit = loadPageSize,
    Map<int, String>? subscriptionNames,
  }) async {
    final names = subscriptionNames ?? await _subscriptionNames();
    return _loadKindPage(kind, names, beforeId: beforeId, limit: limit);
  }

  Future<void> loadAllPaged(
    void Function(RuleKind kind, List<MockRule> page) onPage, {
    int pageSize = loadPageSize,
    Future<void> Function()? beforePage,
  }) async {
    final subscriptions = await _subscriptionNames();
    for (final kind in RuleKind.values) {
      int? beforeId;
      while (true) {
        await ScrollActivityGate.whenIdleAsync();
        if (beforePage != null) await beforePage();
        final page = await _loadKindPage(
          kind,
          subscriptions,
          beforeId: beforeId,
          limit: pageSize,
        );
        if (page.isEmpty) break;
        onPage(kind, page);
        if (page.length < pageSize) break;
        beforeId = int.parse(page.last.id);
      }
    }
  }

  Future<Map<int, String>> _subscriptionNames() async {
    final rows = await _db.query('subscription', columns: ['id', 'name']);
    return {for (final row in rows) row['id'] as int: row['name'] as String};
  }

  Future<List<MockRule>> _loadKindPage(
    RuleKind kind,
    Map<int, String> subscriptionNames, {
    int? beforeId,
    int? limit,
  }) async {
    final query = RustRuleStoreCore.instance.plan({
      'op': 'pageQuery',
      'kind': _kindKey(kind),
      'beforeId': ?beforeId,
      'limit': ?limit,
    });
    final rows = await _db.rawQuery('${query['sql']}', sqlArgs(query['args']));
    return _rowsToRules(kind, rows, subscriptionNames);
  }

  List<MockRule> _rowsToRules(
    RuleKind kind,
    List<Map<String, Object?>> rows,
    Map<int, String> subscriptionNames,
  ) {
    final mapped = RustRuleStoreCore.instance.rows(
      kind: _kindKey(kind),
      subscriptions: subscriptionNames,
      joined: rows,
    );
    return [for (final rule in mapped) _toRule(kind, rule)];
  }

  static MockRule _toRule(RuleKind kind, Map<String, Object?> rule) => MockRule(
    id: '${rule['id']}',
    pattern: '${rule['pattern']}',
    kind: kind,
    source: switch ('${rule['source']}') {
      'preset' => RuleSource.preset,
      'subscription' => RuleSource.subscription,
      _ => RuleSource.user,
    },
    enabled: rule['enabled'] == true,
    important: rule['important'] == true,
    group: rule['group'] as String?,
    subscriptionName: rule['subscriptionName'] as String?,
    target: rule['target'] as String?,
    appScope: rule['appScope'] as String?,
    appInverted: rule['appInverted'] == true,
  );

  static Map<String, Object?> _identity(
    RuleKind kind, {
    String flavor = 'global',
    Map<String, Object?> rule = const {},
    String? package,
    required int now,
  }) => RustRuleStoreCore.instance.plan({
    'op': 'identity',
    'kind': _kindKey(kind),
    'flavor': flavor,
    'rule': rule,
    'nowMs': now,
    'package': ?package,
  });

  static String _where(Map<String, Object?> identity) => '${identity['where']}';

  static List<Object?> _args(Map<String, Object?> identity) =>
      sqlArgs(identity['args']);

  static Map<String, Object?> _row(Map<String, Object?> identity) =>
      ((identity['row'] as Map?) ?? const {}).cast<String, Object?>();

  static Future<void> _ensureUserAdd(
    DatabaseExecutor txn,
    String sourceTable,
    int ruleId,
  ) => txn.insert(sourceTable, {
    'ruleId': ruleId,
    'source': 'useradd',
    'enabled': 1,
  }, conflictAlgorithm: ConflictAlgorithm.ignore);

  Future<MockRule> add(RuleKind kind, String pattern, {String? target}) async {
    final tables = _tables[kind]!;
    final identity = _identity(
      kind,
      rule: {'pattern': pattern, 'target': target},
      now: DateTime.now().millisecondsSinceEpoch,
    );
    final row = _row(identity);
    final id = await _db.transaction<int>((txn) async {
      final existing = await txn.query(
        tables.table,
        columns: ['id'],
        where: _where(identity),
        whereArgs: _args(identity),
        limit: 1,
      );
      final ruleId = existing.isEmpty
          ? await txn.insert(tables.table, row)
          : existing.first['id'] as int;
      await _ensureUserAdd(txn, tables.sourceTable, ruleId);
      return ruleId;
    });
    return MockRule(
      id: '$id',
      pattern: pattern,
      kind: kind,
      source: RuleSource.user,
      target: target,
    );
  }

  Future<void> setEnabled(RuleKind kind, int id, bool enabled) => _db.update(
    _tables[kind]!.table,
    {'enabled': enabled ? 1 : 0},
    where: 'id = ?',
    whereArgs: [id],
  );

  Future<void> update(
    RuleKind kind,
    int id,
    String pattern, {
    String? target,
    bool promotePreset = false,
  }) async {
    final tables = _tables[kind]!;
    final row = _row(
      _identity(
        kind,
        rule: {'pattern': pattern, 'target': target},
        now: DateTime.now().millisecondsSinceEpoch,
      ),
    );
    await _db.transaction((txn) async {
      if (kind == RuleKind.rewrite) {
        await txn.update(
          tables.table,
          {
            'pattern': pattern,
            'targetType': row['targetType'],
            'targetValue': row['targetValue'],
            'rawLine': row['rawLine'],
          },
          where: 'id = ?',
          whereArgs: [id],
        );
      } else {
        await txn.update(
          tables.table,
          {'pattern': pattern, 'rawLine': row['rawLine']},
          where: 'id = ?',
          whereArgs: [id],
        );
      }
      if (promotePreset) {
        await txn.delete(
          tables.sourceTable,
          where: 'ruleId = ? AND source = ?',
          whereArgs: [id, 'preset'],
        );
        await _ensureUserAdd(txn, tables.sourceTable, id);
      }
    });
  }

  Future<void> delete(RuleKind kind, int id) async {
    final tables = _tables[kind]!;
    await _db.transaction((txn) async {
      // Not every source table declares the ruleId foreign key, and the
      // sqflite connection pool may serve this write on a connection where
      // foreign_keys is off. Delete the links explicitly so no orphan source
      // rows survive the rule.
      await txn.delete(
        tables.sourceTable,
        where: 'ruleId = ?',
        whereArgs: [id],
      );
      await txn.delete(tables.table, where: 'id = ?', whereArgs: [id]);
    });
  }

  Future<int> clearUser(RuleKind kind) async {
    final tables = _tables[kind]!;
    return _db.transaction<int>((txn) async {
      final placeholders = List.filled(userSources.length, '?').join(',');
      final affected = await txn.rawQuery(
        'SELECT DISTINCT ruleId FROM ${tables.sourceTable} '
        'WHERE source IN ($placeholders)',
        userSources,
      );
      await txn.delete(
        tables.sourceTable,
        where: 'source IN ($placeholders)',
        whereArgs: userSources,
      );
      await txn.delete(
        tables.table,
        where:
            'NOT EXISTS (SELECT 1 FROM ${tables.sourceTable} s '
            'WHERE s.ruleId = ${tables.table}.id)',
      );
      return affected.length;
    });
  }

  Future<int> countUser() async {
    final placeholders = List.filled(userSources.length, '?').join(',');
    var total = 0;
    for (final kind in RuleKind.values) {
      final tables = _tables[kind]!;
      final rows = await _db.rawQuery(
        'SELECT COUNT(DISTINCT r.id) AS n FROM ${tables.table} r '
        'JOIN ${tables.sourceTable} s ON s.ruleId = r.id '
        'WHERE s.source IN ($placeholders)',
        userSources,
      );
      total += (rows.first['n'] as num?)?.toInt() ?? 0;
    }
    return total;
  }

  Future<int> resetPresetWhitelist(
    List<({String domain, String group})> entries,
  ) {
    final tables = _tables[RuleKind.allow]!;
    return _db.transaction<int>((txn) async {
      await txn.delete(
        tables.sourceTable,
        where: 'source = ?',
        whereArgs: ['preset'],
      );
      await txn.delete(
        tables.table,
        where:
            'NOT EXISTS (SELECT 1 FROM ${tables.sourceTable} s '
            'WHERE s.ruleId = ${tables.table}.id)',
      );
      final now = DateTime.now().millisecondsSinceEpoch;
      for (final entry in entries) {
        final identity = _identity(
          RuleKind.allow,
          rule: {'pattern': entry.domain, 'group': entry.group},
          now: now,
        );
        final existing = await txn.query(
          tables.table,
          columns: ['id'],
          where: _where(identity),
          whereArgs: _args(identity),
          limit: 1,
        );
        final id = existing.isEmpty
            ? await txn.insert(tables.table, _row(identity))
            : existing.first['id'] as int;
        await txn.insert(tables.sourceTable, {
          'ruleId': id,
          'source': 'preset',
          'enabled': 1,
        }, conflictAlgorithm: ConflictAlgorithm.ignore);
      }
      return entries.length;
    });
  }
}
