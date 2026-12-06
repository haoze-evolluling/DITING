import 'dart:io';

import 'package:diting_android/data/db/app_database.dart';
import 'package:diting_android/data/db/database_schema.dart';
import 'package:diting_android/data/db/rule_database_recovery.dart';
import 'package:diting_android/data/db/storage_contract.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:path/path.dart' as p;
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  late Directory directory;
  late String path;
  const name = StorageContract.normalRulesDatabase;

  setUpAll(() {
    sqfliteFfiInit();
    databaseFactory = databaseFactoryFfi;
  });

  setUp(() async {
    directory = await Directory.systemTemp.createTemp('diting-open-recovery-');
    await databaseFactory.setDatabasesPath(directory.path);
    path = p.join(directory.path, name);
    RuleDatabaseRecovery.resetForTesting();
  });

  tearDown(() async {
    RuleDatabaseRecovery.resetForTesting();
    await directory.delete(recursive: true);
  });

  Future<void> create({int version = 7, int? applicationId}) async {
    final db = await openDatabase(path);
    for (final sql in DatabaseSchema.statementsFor(DatabaseKind.normalRules)) {
      await db.execute(sql);
    }
    await db.execute(
      'PRAGMA application_id = ${applicationId ?? DatabaseKind.normalRules.applicationId}',
    );
    await db.setVersion(version);
    await db.close();
  }

  test('错误应用标识阻止打开，保留完整数据库且不执行迁移', () async {
    await create(
      version: 6,
      applicationId: DatabaseKind.expressRules.applicationId,
    );
    final bytes = await File(path).readAsBytes();
    expect(await AppDatabase.open(name), isNull);
    expect(await File(path).readAsBytes(), bytes);
    expect(RuleDatabaseRecovery.lastResult(name), isNull);
  });

  test('未来 schema 失败不缓存，修复版本后可以重试打开', () async {
    await create(version: 8);
    expect(await AppDatabase.open(name), isNull);
    expect(RuleDatabaseRecovery.lastResult(name), isNull);
    final db = await openDatabase(path);
    expect(await db.getVersion(), 8);
    await db.setVersion(7);
    await db.close();
    final retried = await AppDatabase.open(name);
    expect(retried, isNotNull);
    await retried!.close();
  });

  test('当前版本缺失表与索引自动补齐且保留现有内容', () async {
    await create();
    final db = await openDatabase(path);
    await db.insert('mirror_template', {
      'name': 'Keep',
      'template': 'https://keep/{url}',
      'addedAt': 1,
    });
    await db.execute('DROP TABLE subscription_auto_update_item');
    await db.execute('DROP INDEX index_block_rule_appScope');
    await db.close();
    final repaired = await AppDatabase.open(name);
    expect(repaired, isNotNull);
    expect(await repaired!.query('mirror_template'), hasLength(1));
    final objects = await repaired.query('sqlite_master', columns: ['name']);
    expect(
      objects.map((row) => row['name']),
      containsAll([
        'subscription_auto_update_item',
        'index_block_rule_appScope',
      ]),
    );
    await repaired.close();
  });

  test('旧版本缺失表先补齐再迁移，不因缺表而遗留半完成版本', () async {
    await create(version: 6);
    final db = await openDatabase(path);
    await db.execute('DROP TABLE subscription');
    await db.close();
    final upgraded = await AppDatabase.open(name);
    expect(upgraded, isNotNull);
    expect(await upgraded!.getVersion(), 7);
    expect(await upgraded.query('subscription'), isEmpty);
    await upgraded.close();
  });

  test('损坏且无快照时可重建，但 create false 不擅自创建空库', () async {
    await File(path).writeAsBytes(List.filled(512, 0x42));
    expect(await AppDatabase.open(name, create: false), isNull);
    expect(await File(path).exists(), isFalse);
    expect(RuleDatabaseRecovery.lastResult(name)?.status, 'rebuilt');
    final rebuilt = await AppDatabase.open(name);
    expect(rebuilt, isNotNull);
    expect(await rebuilt!.getVersion(), 7);
    await rebuilt.close();
  });
}
