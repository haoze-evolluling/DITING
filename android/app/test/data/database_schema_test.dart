import 'package:diting_android/data/db/app_database.dart';
import 'package:diting_android/data/db/database_schema.dart';
import 'package:diting_android/data/db/storage_contract.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  test('简洁模式日志库与普通模式一样具备 HTTP 记录与按应用流量表', () {
    final express = DatabaseSchema.tableNamesFor(DatabaseKind.expressLogs);
    final normal = DatabaseSchema.tableNamesFor(DatabaseKind.normalLogs);

    expect(normal.contains('http_request_log'), isTrue);
    expect(normal.contains('app_traffic_daily'), isTrue);
    expect(normal.contains('app_traffic_hourly'), isTrue);
    expect(express, contains('http_request_log'));
    expect(express, contains('app_traffic_daily'));
    expect(express, contains('app_traffic_hourly'));
    expect(express, normal, reason: '两种模式的日志库表集合应完全一致');
  });

  test('日志库保留 dns_log 所需字段与索引', () {
    final rules = DatabaseSchema.statementsFor(DatabaseKind.normalRules)
        .join('\n');
    expect(
      rules,
      contains(
        '(`pattern`, `important`, `appScope`, `appInverted`, `denyallow`, '
        '`dnsType`, `isRegex`)',
      ),
    );
    final logs = DatabaseSchema.statementsFor(DatabaseKind.normalLogs)
        .join('\n');
    for (final column in const [
      '`clientIp`',
      '`clientName`',
      '`protocol`',
      '`upstreamProvider`',
      '`rcode`',
      '`cacheHit`',
      '`durationMs`',
      '`ttl`',
    ]) {
      expect(logs, contains(column), reason: 'dns_log 缺少 $column');
    }
    expect(logs, contains('index_dns_log_clientIp_timestamp'));
    expect(logs, contains('index_dns_log_upstream_provider_timestamp'));
    expect(logs, contains('index_dns_cache_lastHitAt_createdAt'));
    expect(logs, contains('app_traffic_hourly'));
    expect(logs, contains('index_app_traffic_hourly_date'));
  });

  group('schema v4 迁移', () {
    setUpAll(() {
      sqfliteFfiInit();
      databaseFactory = databaseFactoryFfi;
    });

    test('v3 日志库升级后补齐 dns_log 新列并保留旧行', () async {
      final dir = await databaseFactory.getDatabasesPath();
      final path = '$dir/${StorageContract.normalLogsDatabase}';
      await databaseFactory.deleteDatabase(path);
      addTearDown(() => databaseFactory.deleteDatabase(path));

      final legacy = await databaseFactory.openDatabase(path);
      await legacy.execute(
        'CREATE TABLE dns_log ('
        'id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, '
        'timestamp INTEGER NOT NULL, '
        'queryName TEXT NOT NULL, '
        'queryType INTEGER NOT NULL, '
        'result TEXT NOT NULL, '
        'message TEXT, '
        'cached INTEGER NOT NULL, '
        'blockSubscriptionId INTEGER, '
        'packageName TEXT)',
      );
      await legacy.insert('dns_log', {
        'timestamp': 1,
        'queryName': 'legacy.example',
        'queryType': 1,
        'result': 'blocked',
        'cached': 0,
      });
      await legacy.execute(
        'PRAGMA application_id = ${DatabaseKind.normalLogs.applicationId}',
      );
      await legacy.execute('PRAGMA user_version = 3');
      await legacy.close();

      final upgraded = await AppDatabase.open(
        StorageContract.normalLogsDatabase,
      );
      expect(upgraded, isNotNull);

      final columns = await upgraded!.rawQuery('PRAGMA table_info(dns_log)');
      final names = {for (final row in columns) row['name'] as String};
      expect(
        names,
        containsAll(const [
          'clientIp',
          'clientName',
          'protocol',
          'upstreamProvider',
          'rcode',
          'cacheHit',
          'durationMs',
          'ttl',
        ]),
      );

      final row = (await upgraded.rawQuery(
        'SELECT * FROM dns_log WHERE queryName = ?',
        ['legacy.example'],
      )).single;
      expect(row['clientName'], '');
      expect(row['upstreamProvider'], '');
      expect(row['durationMs'], 0);
      expect(row['ttl'], isNull);

      final indexes = await upgraded.rawQuery('PRAGMA index_list(dns_log)');
      final indexNames = {for (final row in indexes) row['name'] as String};
      expect(indexNames, contains('index_dns_log_clientIp_timestamp'));
      expect(indexNames, contains('index_dns_log_upstream_provider_timestamp'));

      expect(await upgraded.getVersion(), StorageContract.schemaVersion);
      await upgraded.close();
    });
  });

  test('schema 语句对象名可解析', () {
    for (final kind in DatabaseKind.values) {
      for (final statement in DatabaseSchema.statementsFor(kind)) {
        if (statement.trimLeft().startsWith('INSERT')) continue;
        expect(
          DatabaseSchema.objectNameFor(statement),
          isNotNull,
          reason: statement,
        );
      }
    }
  });

  group('schema 修复合并校验', () {
    setUpAll(() {
      sqfliteFfiInit();
      databaseFactory = databaseFactoryFfi;
    });

    test('缺失索引或触发器时重新打开会自动补建', () async {
      final dir = await databaseFactory.getDatabasesPath();
      final path = '$dir/${StorageContract.normalRulesDatabase}';
      await databaseFactory.deleteDatabase(path);
      addTearDown(() => databaseFactory.deleteDatabase(path));

      final opened = await AppDatabase.open(
        StorageContract.normalRulesDatabase,
      );
      expect(opened, isNotNull);
      await opened!.execute('DROP INDEX `index_block_rule_special`');
      await opened.execute(
        'DROP TRIGGER `rule_snapshot_version_block_rule_insert`',
      );
      await opened.close();

      final reopened = await AppDatabase.open(
        StorageContract.normalRulesDatabase,
      );
      expect(reopened, isNotNull);
      final objects = await reopened!.rawQuery(
        "SELECT name FROM sqlite_master WHERE type IN ('table', 'index', 'trigger')",
      );
      final names = {for (final row in objects) row['name'] as String};
      expect(names, contains('index_block_rule_special'));
      expect(names, contains('rule_snapshot_version_block_rule_insert'));
      expect(names, contains('rule_snapshot_version'));
      await reopened.close();
    });

    test('规则快照版本触发器随规则写入递增', () async {
      final dir = await databaseFactory.getDatabasesPath();
      final path = '$dir/${StorageContract.normalRulesDatabase}';
      await databaseFactory.deleteDatabase(path);
      addTearDown(() => databaseFactory.deleteDatabase(path));

      final db = await AppDatabase.open(StorageContract.normalRulesDatabase);
      expect(db, isNotNull);
      Future<int> version() async {
        final rows = await db!.rawQuery(
          'SELECT version FROM rule_snapshot_version WHERE id = 1',
        );
        return (rows.single['version'] as num).toInt();
      }

      expect(await version(), 0);
      final id = await db!.insert('block_rule', {
        'pattern': 'example.com',
        'rawLine': '||example.com^',
        'addedAt': 0,
        'enabled': 1,
        'important': 0,
        'appInverted': 0,
        'isWildcard': 0,
        'isRegex': 0,
      });
      expect(await version(), 1);
      await db.insert('block_rule_source', {
        'ruleId': id,
        'source': 'sub_1',
        'enabled': 1,
      });
      expect(await version(), 2);
      await db.update(
        'block_rule',
        {'enabled': 0},
        where: 'id = ?',
        whereArgs: [id],
      );
      expect(await version(), 3);
      await db.delete(
        'block_rule_source',
        where: 'ruleId = ?',
        whereArgs: [id],
      );
      expect(await version(), 4);
      await db.close();
    });
  });

  group('schema v7 迁移', () {
    setUpAll(() {
      sqfliteFfiInit();
      databaseFactory = databaseFactoryFfi;
    });

    test('合并同 URL 的黑白名单 / hosts 订阅并改为全类型导入', () async {
      final dir = await databaseFactory.getDatabasesPath();
      final path = '$dir/${StorageContract.normalRulesDatabase}';
      await databaseFactory.deleteDatabase(path);
      addTearDown(() => databaseFactory.deleteDatabase(path));

      final legacy = await databaseFactory.openDatabase(path);
      for (final statement in DatabaseSchema.statementsFor(
        DatabaseKind.normalRules,
      )) {
        await legacy.execute(statement);
      }
      await legacy.execute('DROP INDEX `index_subscription_url`');
      await legacy.execute(
        'CREATE UNIQUE INDEX `index_subscription_url_kind` '
        'ON `subscription` (`url`, `kind`)',
      );
      String subRow(int id, String url, String kind, String hash) =>
          '''
INSERT INTO subscription (id, url, name, sourceType, kind, enabled,
  ruleCount, lastUpdated, addedAt, importState, lastAttemptAt,
  consecutiveFailureCount, mirrorFallback, ruleSetHash)
VALUES ($id, '$url', '$kind 订阅', 'remote', '$kind', 1, 1, 0, 0,
  'ready', 0, 0, 1, '$hash')''';
      await legacy.execute(subRow(1, 'https://dup.test/a.txt', 'domain', 'h1'));
      await legacy.execute(subRow(2, 'https://dup.test/a.txt', 'hosts', 'h2'));
      await legacy.execute(
        subRow(3, 'https://hosts.test/b.txt', 'hosts', 'h3'),
      );

      Future<void> rule(
        String table,
        String sourceTable,
        int id,
        String pattern,
        String source,
      ) async {
        await legacy.execute(
          'INSERT INTO $table (id, pattern, rawLine, addedAt, enabled, '
          'important, appInverted, isWildcard, isRegex) '
          "VALUES ($id, '$pattern', '$pattern', 0, 1, 0, 0, 0, 0)",
        );
        await legacy.execute(
          'INSERT INTO $sourceTable (ruleId, source, enabled) '
          "VALUES ($id, '$source', 1)",
        );
      }

      await rule('block_rule', 'block_rule_source', 1, 'keep.test', 'sub_1');
      await rule('block_rule', 'block_rule_source', 2, 'drop.test', 'sub_2');
      await rule('block_rule', 'block_rule_source', 3, 'hosts.test', 'sub_3');
      await legacy.execute(
        "INSERT INTO rule_version (group_id, hash, rule_count, created_at, "
        "rules_json) VALUES ('sub_2', 'h2', 1, 0, '[]')",
      );
      await legacy.execute(
        'PRAGMA application_id = ${DatabaseKind.normalRules.applicationId}',
      );
      await legacy.execute('PRAGMA user_version = 6');
      await legacy.close();

      final upgraded = await AppDatabase.open(
        StorageContract.normalRulesDatabase,
      );
      expect(upgraded, isNotNull);

      final subs = await upgraded!.query('subscription', orderBy: 'id');
      expect(subs, hasLength(2));
      expect(subs.first['name'], 'domain 订阅');
      expect(subs.every((row) => row['kind'] == 'domain'), isTrue);
      expect(
        subs.firstWhere((row) => row['id'] == 3)['ruleSetHash'],
        isNull,
        reason: '原 hosts 订阅需要按全类型重新导入',
      );

      final patterns = await upgraded.query('block_rule');
      expect(patterns.map((row) => row['pattern']), [
        'keep.test',
        'hosts.test',
      ]);
      expect(await upgraded.query('block_rule_source'), hasLength(2));
      expect(await upgraded.query('rule_version'), isEmpty);

      final indexes = await upgraded.rawQuery(
        'PRAGMA index_list(subscription)',
      );
      final names = {for (final row in indexes) row['name'] as String};
      expect(names, contains('index_subscription_url'));
      expect(names, isNot(contains('index_subscription_url_kind')));
      await upgraded.close();
    });
  });
}
