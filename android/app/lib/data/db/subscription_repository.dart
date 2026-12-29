library;

import 'package:diting_android/data/db/subscription_models.dart';
import 'package:flutter/foundation.dart';
import 'package:sqflite/sqflite.dart';

typedef SubscriptionWriteHook = void Function();

class SubscriptionRepository {
  SubscriptionRepository(this._db, {this.onChanged});

  static const _ruleSourceTables = [
    'block_rule_source',
    'allow_rule_source',
    'rewrite_rule_source',
    'go_url_rule_source',
    'cosmetic_rule_source',
    'scriptlet_rule_source',
    'remove_param_rule_source',
    'ip_rule_source',
  ];

  final Database _db;

  final SubscriptionWriteHook? onChanged;

  void _changed() => onChanged?.call();

  Future<List<SubscriptionRecord>> all() async =>
      _records(await _db.query('subscription', orderBy: 'addedAt DESC'));

  Future<List<SubscriptionRecord>> allRemote() async => _records(
    await _db.query(
      'subscription',
      where: "sourceType = 'remote'",
      orderBy: 'addedAt DESC',
    ),
  );

  Future<List<SubscriptionRecord>> allAutoUpdatableRemote() async => _records(
    await _db.rawQuery(
      'SELECT sub.* FROM subscription sub '
      'LEFT JOIN subscription_group grp ON grp.id = sub.groupId '
      "WHERE sub.sourceType = 'remote' AND sub.enabled = 1 "
      'AND (sub.groupId IS NULL OR grp.autoUpdateEnabled = 1) '
      'ORDER BY sub.addedAt DESC',
    ),
  );

  Future<SubscriptionRecord?> byId(int id) async =>
      _first(await _db.query('subscription', where: 'id = ?', whereArgs: [id]));

  Future<SubscriptionRecord?> byUrl(String url) async => _first(
    await _db.query(
      'subscription',
      where: 'url = ?',
      whereArgs: [url],
      limit: 1,
    ),
  );

  Future<List<SubscriptionRecord>> byGroupId(int groupId) async => _records(
    await _db.query(
      'subscription',
      where: 'groupId = ?',
      whereArgs: [groupId],
      orderBy: 'addedAt DESC',
    ),
  );

  Future<List<SubscriptionGroupRecord>> groups() async {
    final rows = await _db.query(
      'subscription_group',
      orderBy: 'addedAt ASC, name COLLATE NOCASE ASC',
    );
    return SubscriptionGroupRecord.parseAll(rows);
  }

  Future<SubscriptionGroupRecord?> groupByName(String name) async =>
      _firstGroup(
        await _db.query(
          'subscription_group',
          where: 'name = ? COLLATE NOCASE',
          whereArgs: [name],
          limit: 1,
        ),
      );

  Future<List<SubscriptionAutoUpdateItemRecord>> autoUpdateItems(
    String batchId,
  ) async {
    final rows = await _db.query(
      'subscription_auto_update_item',
      where: 'batchId = ?',
      whereArgs: [batchId],
    );
    return SubscriptionAutoUpdateItemRecord.parseAll(rows);
  }

  Future<int> insert(SubscriptionRecord record) async {
    final existing = await byUrl(record.url);
    if (existing != null) {
      return existing.id;
    }
    final id = await _db.insert('subscription', {
      'url': record.url,
      'name': record.name,
      'sourceType': record.sourceType.storageValue,
      'kind': subscriptionRuleKind,
      'enabled': record.enabled ? 1 : 0,
      'ruleCount': record.ruleCount,
      'lastUpdated': record.lastUpdated,
      'addedAt': record.addedAt,
      'importState': record.importState.storageValue,
      'importError': record.importError,
      'httpEtag': record.httpEtag,
      'httpLastModified': record.httpLastModified,
      'ruleSetHash': record.ruleSetHash,
      'lastAttemptAt': record.lastAttemptAt,
      'consecutiveFailureCount': record.consecutiveFailureCount,
      'mirrorTemplate': record.mirrorTemplate,
      'mirrorFallback': record.mirrorFallback ? 1 : 0,
      'groupId': record.groupId,
    });
    _changed();
    return id;
  }

  Future<void> setEnabled(int id, bool enabled) async {
    await _db.update(
      'subscription',
      {'enabled': enabled ? 1 : 0},
      where: 'id = ?',
      whereArgs: [id],
    );
    _changed();
  }

  Future<void> setName(int id, String name) async {
    await _db.update(
      'subscription',
      {'name': name},
      where: 'id = ?',
      whereArgs: [id],
    );
    _changed();
  }

  Future<void> updateConfig(
    int id, {
    required String name,
    required String url,
    required int? groupId,
    required String? mirrorTemplate,
    required bool mirrorFallback,
    required bool resetValidators,
  }) async {
    await _db.update(
      'subscription',
      {
        'name': name,
        'url': url,
        'kind': subscriptionRuleKind,
        'groupId': groupId,
        'mirrorTemplate': mirrorTemplate,
        'mirrorFallback': mirrorFallback ? 1 : 0,
        if (resetValidators) ...{
          'httpEtag': null,
          'httpLastModified': null,
          'ruleSetHash': null,
        },
      },
      where: 'id = ?',
      whereArgs: [id],
    );
    _changed();
  }

  Future<void> clearGroup(int groupId) async {
    await _db.update(
      'subscription',
      {'groupId': null},
      where: 'groupId = ?',
      whereArgs: [groupId],
    );
    _changed();
  }

  Future<void> setImportState(
    int id,
    SubscriptionImportState state, {
    String? error,
  }) async {
    await _db.update(
      'subscription',
      {'importState': state.storageValue, 'importError': error},
      where: 'id = ?',
      whereArgs: [id],
    );
    _changed();
  }

  Future<void> markImported(
    int id, {
    required int ruleCount,
    required int lastUpdated,
    required String? etag,
    required String? lastModified,
    String? ruleSetHash,
  }) async {
    await _db.update(
      'subscription',
      {
        'ruleCount': ruleCount,
        'lastUpdated': lastUpdated,
        'importState': SubscriptionImportState.ready.storageValue,
        'importError': null,
        'httpEtag': etag,
        'httpLastModified': lastModified,
        'ruleSetHash': ruleSetHash,
        'lastAttemptAt': lastUpdated,
        'consecutiveFailureCount': 0,
      },
      where: 'id = ?',
      whereArgs: [id],
    );
    _changed();
  }

  Future<void> markNotModified(
    int id, {
    required int attemptedAt,
    String? etag,
    String? lastModified,
  }) async {
    await _db.update(
      'subscription',
      {
        'importState': SubscriptionImportState.ready.storageValue,
        'importError': null,
        'lastAttemptAt': attemptedAt,
        'consecutiveFailureCount': 0,
        'httpEtag': etag,
        'httpLastModified': lastModified,
      },
      where: 'id = ?',
      whereArgs: [id],
    );
    _changed();
  }

  Future<void> markUpdateFailed(
    int id, {
    required String error,
    required int attemptedAt,
  }) async {
    await _db.rawUpdate(
      'UPDATE subscription SET importState = ?, importError = ?, '
      'lastAttemptAt = ?, '
      'consecutiveFailureCount = consecutiveFailureCount + 1 WHERE id = ?',
      [SubscriptionImportState.failed.storageValue, error, attemptedAt, id],
    );
    _changed();
  }

  Future<void> resetAfterRuleCleanup() async {
    await _db.update('subscription', {
      'ruleCount': 0,
      'lastUpdated': 0,
      'httpEtag': null,
      'httpLastModified': null,
      'ruleSetHash': null,
    });
    _changed();
  }

  Future<void> deleteById(int id) async {
    await _db.transaction((txn) async {
      // The cascade is not guaranteed on every pooled sqflite connection, so
      // remove the auto-update items explicitly before the subscription row.
      await txn.delete(
        'subscription_auto_update_item',
        where: 'subscriptionId = ?',
        whereArgs: [id],
      );
      final versions = await txn.query(
        'sqlite_master',
        columns: ['name'],
        where: 'type = ? AND name = ?',
        whereArgs: ['table', 'rule_version'],
        limit: 1,
      );
      if (versions.isNotEmpty) {
        await txn.delete(
          'rule_version',
          where: 'group_id = ?',
          whereArgs: ['sub_$id'],
        );
      }
      await txn.delete('subscription', where: 'id = ?', whereArgs: [id]);
    });
    _changed();
  }

  Future<int> insertGroup({
    required String name,
    bool autoUpdateEnabled = true,
    int? addedAt,
  }) async {
    final existing = await groupByName(name);
    if (existing != null) {
      return existing.id;
    }
    final id = await _db.insert('subscription_group', {
      'name': name,
      'autoUpdateEnabled': autoUpdateEnabled ? 1 : 0,
      'addedAt': addedAt ?? DateTime.now().millisecondsSinceEpoch,
    });
    _changed();
    return id;
  }

  Future<void> setGroupName(int id, String name) async {
    await _db.update(
      'subscription_group',
      {'name': name},
      where: 'id = ?',
      whereArgs: [id],
    );
    _changed();
  }

  Future<void> setGroupAutoUpdateEnabled(int id, bool enabled) async {
    await _db.update(
      'subscription_group',
      {'autoUpdateEnabled': enabled ? 1 : 0},
      where: 'id = ?',
      whereArgs: [id],
    );
    _changed();
  }

  Future<void> dissolveGroup(int id) async {
    await _db.transaction((txn) async {
      await txn.update(
        'subscription',
        {'groupId': null},
        where: 'groupId = ?',
        whereArgs: [id],
      );
      await txn.delete('subscription_group', where: 'id = ?', whereArgs: [id]);
    });
    _changed();
  }

  Future<void> deleteGroupById(int id) async {
    await _db.delete('subscription_group', where: 'id = ?', whereArgs: [id]);
    _changed();
  }

  Future<void> resetInterruptedImports() async {
    try {
      final changed = await _db.update(
        'subscription',
        {'importState': SubscriptionImportState.ready.storageValue},
        where: 'importState = ?',
        whereArgs: [SubscriptionImportState.importing.storageValue],
      );
      if (changed > 0) {
        debugPrint('reset $changed interrupted subscription import(s)');
        _changed();
      }
    } on DatabaseException catch (error) {
      debugPrint('reset interrupted subscription imports failed: $error');
    }
  }

  // The imported rules and the subscription row are written by different
  // connections (Rust in :ruleimport, sqflite in the main process). If the
  // process dies between the import commit and markImported - or a WAL write
  // is lost - the rules are present while ruleCount stays 0. Recount from the
  // source links so the stored rules are shown again instead of staying
  // invisible until the next update.
  Future<void> reconcileRuleCounts() async {
    try {
      final existing = <String>{};
      for (final table in _ruleSourceTables) {
        final rows = await _db.query(
          'sqlite_master',
          columns: ['name'],
          where: 'type = ? AND name = ?',
          whereArgs: ['table', table],
          limit: 1,
        );
        if (rows.isNotEmpty) existing.add(table);
      }
      if (existing.isEmpty) return;
      final changed = await _db.transaction<int>((txn) async {
        final rows = await txn.query(
          'subscription',
          columns: ['id'],
          where: 'ruleCount = 0',
        );
        var updated = 0;
        for (final row in rows) {
          final id = row['id'] as int;
          final source = 'sub_$id';
          var count = 0;
          for (final table in existing) {
            final result = await txn.rawQuery(
              'SELECT COUNT(*) AS n FROM `$table` WHERE source = ?',
              [source],
            );
            count += (result.firstOrNull?['n'] as num?)?.toInt() ?? 0;
          }
          if (count <= 0) continue;
          await txn.update(
            'subscription',
            {'ruleCount': count},
            where: 'id = ?',
            whereArgs: [id],
          );
          updated++;
        }
        return updated;
      });
      if (changed > 0) {
        debugPrint('reconciled rule counts for $changed subscription(s)');
        _changed();
      }
    } on DatabaseException catch (error) {
      debugPrint('reconcile subscription rule counts failed: $error');
    }
  }

  static List<SubscriptionRecord> _records(List<Map<String, Object?>> rows) =>
      SubscriptionRecord.parseAll(rows);

  static SubscriptionRecord? _first(List<Map<String, Object?>> rows) {
    final parsed = SubscriptionRecord.parseAll(rows);
    return parsed.isEmpty ? null : parsed.first;
  }

  static SubscriptionGroupRecord? _firstGroup(List<Map<String, Object?>> rows) {
    final parsed = SubscriptionGroupRecord.parseAll(rows);
    return parsed.isEmpty ? null : parsed.first;
  }
}
