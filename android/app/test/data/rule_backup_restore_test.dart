import 'dart:convert';

import 'package:diting_android/data/backup/backup_importer.dart';
import 'package:diting_android/data/db/database_schema.dart';
import 'package:diting_android/data/db/rule_backup_restore.dart';
import 'package:diting_android/data/db/rule_database_recovery.dart';
import 'package:diting_android/data/db/storage_contract.dart';
import 'package:diting_android/data/native/auto_backup_bridge.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  late Database db;
  late MemoryLegacyPrefsStore store;
  const database = StorageContract.normalRulesDatabase;

  setUpAll(() {
    sqfliteFfiInit();
    databaseFactory = databaseFactoryFfi;
  });

  setUp(() async {
    RuleDatabaseRecovery.resetForTesting();
    db = await openDatabase(inMemoryDatabasePath);
    for (final sql in DatabaseSchema.statementsFor(DatabaseKind.normalRules)) {
      await db.execute(sql);
    }
    store = MemoryLegacyPrefsStore({
      LegacySettings.uiContainer: {
        'app_theme_mode': 'dark',
        'outbound_proxy_host': 'current.proxy',
      },
    });
  });

  tearDown(() async {
    await db.close();
    RuleDatabaseRecovery.resetForTesting();
  });

  String document(Map<String, Object?> data) => jsonEncode({
    'format': 'diting-backup',
    'version': 3,
    'exportedAt': 1000,
    'data': data,
  });

  Map<String, Object?> rules(String pattern) => {
    'domainRules': [
      {'pattern': pattern, 'kind': 'block', 'rawLine': pattern},
    ],
    'subscriptions': {
      'groups': [
        {'name': 'Group', 'autoUpdateEnabled': false},
      ],
      'items': [
        {
          'url': 'https://rules.test/list',
          'name': 'List',
          'groupName': 'Group',
        },
      ],
      'mirrorTemplates': [
        {'name': 'Mirror', 'template': 'https://mirror.test/{url}'},
      ],
    },
    'appearance': {'themeMode': 'light'},
    'outbound': {'host': 'old.proxy'},
    'system': {'workMode': 'express'},
  };

  Future<RuleDatabaseRecovery?> restore(
    Map<String, String> documents, {
    String status = 'rebuilt',
    bool snapshotFails = false,
    List<String>? reads,
  }) =>
      RuleBackupRestorer(
        preflight: (_) async => {'status': status},
        listBackups: () async => [
          for (final name in documents.keys)
            AutoBackupEntry(
              name: name,
              sizeBytes: 1,
              modifiedAt: DateTime.fromMillisecondsSinceEpoch(int.parse(name)),
            ),
        ],
        readBackup: (name) async {
          reads?.add(name);
          return AutoBackupRead(content: documents[name]);
        },
        backup: (_) async {
          if (snapshotFails) throw StateError('snapshot unavailable');
          return {'status': 'ok'};
        },
      ).restore(
        database: database,
        store: store,
        prefsContainer: LegacySettings.uiContainer,
        db: db,
        importer: const BackupImporter(),
      );

  test('仅重建状态自动导入，正常库与 SQLite 恢复不导入 JSON', () async {
    for (final status in [
      'ok',
      'absent',
      'restored',
      'failed',
      'unavailable',
    ]) {
      expect(
        await restore({'1': document(rules('rule.test'))}, status: status),
        isNull,
      );
    }
    expect(await db.query('block_rule'), isEmpty);
  });

  test('仅恢复规则订阅镜像，不回退其他设置', () async {
    final before = store.readAll(LegacySettings.uiContainer);
    final result = await restore({'1': document(rules('restored.test'))});
    expect(result?.status, 'restored');
    expect(result?.detail, 'json_backup');
    expect((await db.query('block_rule')).single['pattern'], 'restored.test');
    expect(await db.query('subscription'), hasLength(1));
    expect(
      (await db.query('subscription_group')).single['autoUpdateEnabled'],
      0,
    );
    expect(await db.query('mirror_template'), hasLength(1));
    expect(store.readAll(LegacySettings.uiContainer), before);
  });

  test('按时间降序拒绝无规则备份及分组错误，然后恢复旧有效候选', () async {
    final reads = <String>[];
    final result = await restore({
      '1': document(rules('older.test')),
      '2': document({'domainRules': [], 'subscriptions': 'invalid'}),
      '3': document({
        'appearance': {'themeMode': 'light'},
      }),
    }, reads: reads);
    expect(reads, ['3', '2', '1']);
    expect(result?.backupPath, '1');
    expect((await db.query('block_rule')).single['pattern'], 'older.test');
  });

  test('数据库导入失败回滚全部规则，允许尝试下一份备份', () async {
    await db.execute(
      "CREATE TRIGGER reject_bad_rule BEFORE INSERT ON block_rule "
      "WHEN NEW.pattern = 'bad.test' BEGIN SELECT RAISE(ABORT, 'injected failure'); END",
    );
    final result = await restore({
      '1': document({
        'domainRules': [
          {'pattern': 'fallback.test'},
        ],
      }),
      '2': document({
        'domainRules': [
          {'pattern': 'partial.test'},
          {'pattern': 'bad.test'},
        ],
      }),
    });
    expect(result?.backupPath, '1');
    expect((await db.query('block_rule')).single['pattern'], 'fallback.test');
    expect(await db.query('block_rule_source'), hasLength(1));
  });

  test('JSON 导入成功后快照失败不会继续导入更旧候选', () async {
    final reads = <String>[];
    final result = await restore(
      {'1': document(rules('older.test')), '2': document(rules('latest.test'))},
      snapshotFails: true,
      reads: reads,
    );
    expect(result?.backupPath, '2');
    expect(reads, ['2']);
    expect((await db.query('block_rule')).single['pattern'], 'latest.test');
  });

  test('使用缓存的 rebuilt 状态，并更新恢复通知而非重复追加', () async {
    RuleDatabaseRecovery.record(
      const RuleDatabaseRecovery(
        database: database,
        recovered: true,
        status: 'rebuilt',
      ),
    );
    final result = await restore({
      '1': document(rules('cached.test')),
    }, status: 'ok');
    expect(result?.status, 'restored');
    RuleDatabaseRecovery.record(result!);
    expect(RuleDatabaseRecovery.notices, hasLength(1));
    expect(RuleDatabaseRecovery.lastResult(database)?.detail, 'json_backup');
  });

  test('没有有效备份保持 rebuilt，不宣称 JSON 恢复成功', () async {
    final result = await restore({'1': 'invalid-json'});
    expect(result?.status, 'rebuilt');
    expect(result?.detail, 'no_valid_backup');
    expect(await db.query('block_rule'), isEmpty);
  });
}
