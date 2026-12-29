import 'dart:io';

import 'package:diting_android/data/db/database_file_recovery.dart';
import 'package:diting_android/data/db/database_schema.dart';
import 'package:diting_android/data/db/storage_contract.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:path/path.dart' as p;
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  late Directory directory;

  setUpAll(() {
    sqfliteFfiInit();
    databaseFactory = databaseFactoryFfi;
  });

  setUp(() async {
    directory = await Directory.systemTemp.createTemp('diting-db-recovery-');
  });

  tearDown(() async {
    if (await directory.exists()) await directory.delete(recursive: true);
  });

  Future<File> snapshot(String name, String marker) async {
    final file = File(
      p.join(
        directory.path,
        'database-backups',
        StorageContract.normalLogsDatabase,
        name,
      ),
    );
    await file.parent.create(recursive: true);
    final db = await databaseFactory.openDatabase(file.path);
    await db.execute(
      'CREATE TABLE dns_log (id INTEGER PRIMARY KEY, marker TEXT)',
    );
    await db.insert('dns_log', {'id': 1, 'marker': marker});
    await db.execute(
      'PRAGMA application_id = ${DatabaseKind.normalLogs.applicationId}',
    );
    await db.close();
    return file;
  }

  Future<String> restoredMarker() async {
    final db = await openDatabase(
      p.join(directory.path, StorageContract.normalLogsDatabase),
      readOnly: true,
      singleInstance: false,
    );
    final rows = await db.query('dns_log');
    await db.close();
    return rows.single['marker']! as String;
  }

  test('主库损坏时恢复最近有效快照且保留现场', () async {
    await snapshot('current.sqlite', 'latest');
    final file = File(
      p.join(directory.path, StorageContract.normalLogsDatabase),
    );
    await file.writeAsBytes(List.filled(512, 0x42));

    expect(
      await const DatabaseFileRecovery().check(
        file.path,
        DatabaseKind.normalLogs,
      ),
      'restored',
    );
    expect(await restoredMarker(), 'latest');
    expect(
      await Directory(p.join(directory.path, 'recovery')).list().length,
      1,
    );
  });

  test('快照轮换更新 previous 时间戳后仍优先恢复 current', () async {
    await snapshot('current.sqlite', 'latest');
    final previous = await snapshot('previous.sqlite', 'older');
    await previous.setLastModified(
      DateTime.now().add(const Duration(minutes: 1)),
    );
    final file = File(
      p.join(directory.path, StorageContract.normalLogsDatabase),
    );
    await file.writeAsBytes(List.filled(512, 0x42));

    expect(
      await const DatabaseFileRecovery().check(
        file.path,
        DatabaseKind.normalLogs,
      ),
      'restored',
    );
    expect(await restoredMarker(), 'latest');
  });

  test('最新快照损坏时回退上一份有效快照', () async {
    final previous = await snapshot('previous.sqlite', 'previous');
    await previous.setLastModified(
      DateTime.now().subtract(const Duration(minutes: 1)),
    );
    final current = await snapshot('current.sqlite', 'invalid');
    await current.writeAsBytes(List.filled(512, 0x42));
    final file = File(
      p.join(directory.path, StorageContract.normalLogsDatabase),
    );
    await file.writeAsBytes(List.filled(512, 0x42));

    expect(
      await const DatabaseFileRecovery().check(
        file.path,
        DatabaseKind.normalLogs,
      ),
      'restored',
    );
    expect(await restoredMarker(), 'previous');
  });

  test('没有快照时隔离损坏主库，不遗留伪数据库', () async {
    final file = File(
      p.join(directory.path, StorageContract.normalLogsDatabase),
    );
    await file.writeAsBytes(List.filled(512, 0x42));

    expect(
      await const DatabaseFileRecovery().check(
        file.path,
        DatabaseKind.normalLogs,
      ),
      'rebuilt',
    );
    expect(await file.exists(), isFalse);
    expect(
      await Directory(p.join(directory.path, 'recovery')).list().length,
      1,
    );
  });

  test('应用标识不匹配的快照不会覆盖其他模式数据', () async {
    final wrong = File(
      p.join(
        directory.path,
        'database-backups',
        StorageContract.normalLogsDatabase,
        'current.sqlite',
      ),
    );
    await wrong.parent.create(recursive: true);
    final db = await databaseFactory.openDatabase(wrong.path);
    await db.execute(
      'PRAGMA application_id = ${DatabaseKind.expressLogs.applicationId}',
    );
    await db.close();
    final file = File(
      p.join(directory.path, StorageContract.normalLogsDatabase),
    );
    await file.writeAsBytes(List.filled(512, 0x42));

    expect(
      await const DatabaseFileRecovery().check(
        file.path,
        DatabaseKind.normalLogs,
      ),
      'rebuilt',
    );
  });

  test('隔离保留损坏 WAL、SHM 和 journal 的完整字节', () async {
    final file = File(
      p.join(directory.path, StorageContract.normalLogsDatabase),
    );
    await file.writeAsBytes(List.filled(512, 0x42));
    for (final suffix in const ['-wal', '-shm', '-journal']) {
      await File('${file.path}$suffix').writeAsString('damaged$suffix');
    }
    expect(
      await const DatabaseFileRecovery().check(
        file.path,
        DatabaseKind.normalLogs,
      ),
      'rebuilt',
    );
    final archive = (await Directory(
      p.join(directory.path, 'recovery'),
    ).list().toList()).single;
    for (final suffix in const ['-wal', '-shm', '-journal']) {
      expect(
        await File(
          p.join(archive.path, '${StorageContract.normalLogsDatabase}$suffix'),
        ).readAsString(),
        'damaged$suffix',
      );
      expect(await File('${file.path}$suffix').exists(), isFalse);
    }
  });

  test('替换失败回滚主库及 sidecar，并保留隔离原件', () async {
    await snapshot('current.sqlite', 'valid');
    final file = File(
      p.join(directory.path, StorageContract.normalLogsDatabase),
    );
    final bytes = List.filled(512, 0x42);
    await file.writeAsBytes(bytes);
    await File('${file.path}-wal').writeAsString('damaged-wal');
    final recovery = DatabaseFileRecovery(
      install: (source, target) async {
        throw const FileSystemException('injected replacement failure');
      },
    );
    expect(await recovery.check(file.path, DatabaseKind.normalLogs), 'failed');
    expect(await file.readAsBytes(), bytes);
    expect(await File('${file.path}-wal').readAsString(), 'damaged-wal');
    expect(
      await Directory(p.join(directory.path, 'recovery')).list().length,
      1,
    );
  });

  test('未来 schema 的快照不算有效候选', () async {
    final future = await snapshot('current.sqlite', 'future');
    final db = await openDatabase(future.path, singleInstance: false);
    await db.setVersion(StorageContract.schemaVersion + 1);
    await db.close();
    final file = File(
      p.join(directory.path, StorageContract.normalLogsDatabase),
    );
    await file.writeAsBytes(List.filled(512, 0x42));
    expect(
      await const DatabaseFileRecovery().check(
        file.path,
        DatabaseKind.normalLogs,
      ),
      'rebuilt',
    );
  });

  test('应用标识不符的完整主库保留原样，不触发恢复', () async {
    final file = File(
      p.join(directory.path, StorageContract.normalLogsDatabase),
    );
    final db = await openDatabase(file.path);
    await db.execute('CREATE TABLE marker (value TEXT)');
    await db.insert('marker', {'value': 'foreign'});
    await db.execute(
      'PRAGMA application_id = ${DatabaseKind.expressLogs.applicationId}',
    );
    await db.close();
    final bytes = await file.readAsBytes();
    expect(
      await const DatabaseFileRecovery().check(
        file.path,
        DatabaseKind.normalLogs,
      ),
      'unavailable',
    );
    expect(await file.readAsBytes(), bytes);
    expect(
      await Directory(p.join(directory.path, 'recovery')).exists(),
      isFalse,
    );
  });

  test('一致性快照包含尚未检查点的已提交 WAL 数据', () async {
    final file = File(
      p.join(directory.path, StorageContract.normalLogsDatabase),
    );
    final writer = await openDatabase(file.path, singleInstance: false);
    await writer.rawQuery('PRAGMA journal_mode = WAL');
    await writer.rawQuery('PRAGMA wal_autocheckpoint = 0');
    await writer.execute(
      'CREATE TABLE dns_log (id INTEGER PRIMARY KEY, marker TEXT)',
    );
    await writer.execute(
      'PRAGMA application_id = ${DatabaseKind.normalLogs.applicationId}',
    );
    await writer.insert('dns_log', {'id': 1, 'marker': 'initial'});
    final reader = await openDatabase(
      file.path,
      readOnly: true,
      singleInstance: false,
    );
    try {
      await reader.execute('BEGIN');
      await reader.query('dns_log');
      await writer.update('dns_log', {'marker': 'wal-committed'});
      expect(
        await const DatabaseFileRecovery().backup(
          file.path,
          DatabaseKind.normalLogs,
        ),
        isTrue,
      );
      final current = File(
        p.join(
          directory.path,
          'database-backups',
          StorageContract.normalLogsDatabase,
          'current.sqlite',
        ),
      );
      final copy = await openDatabase(
        current.path,
        readOnly: true,
        singleInstance: false,
      );
      expect((await copy.query('dns_log')).single['marker'], 'wal-committed');
      await copy.close();
      await reader.execute('ROLLBACK');
    } finally {
      await reader.close();
      await writer.close();
    }
  });

  test('定时快照在间隔内跳过，过期后刷新', () async {
    final file = File(
      p.join(directory.path, StorageContract.normalLogsDatabase),
    );
    final writer = await openDatabase(file.path, singleInstance: false);
    await writer.rawQuery('PRAGMA journal_mode = WAL');
    await writer.execute(
      'CREATE TABLE dns_log (id INTEGER PRIMARY KEY, marker TEXT)',
    );
    await writer.execute(
      'PRAGMA application_id = ${DatabaseKind.normalLogs.applicationId}',
    );
    await writer.insert('dns_log', {'id': 1, 'marker': 'initial'});
    try {
      expect(
        await const DatabaseFileRecovery().backupIfDue(
          file.path,
          DatabaseKind.normalLogs,
        ),
        isTrue,
      );
      final current = File(
        p.join(
          directory.path,
          'database-backups',
          StorageContract.normalLogsDatabase,
          'current.sqlite',
        ),
      );
      final base = await current.lastModified();
      await writer.update('dns_log', {'marker': 'newer'});
      expect(
        await const DatabaseFileRecovery().backupIfDue(
          file.path,
          DatabaseKind.normalLogs,
          now: base.add(const Duration(seconds: 1)),
        ),
        isTrue,
      );
      final skipped = await openDatabase(
        current.path,
        readOnly: true,
        singleInstance: false,
      );
      expect((await skipped.query('dns_log')).single['marker'], 'initial');
      await skipped.close();
      expect(
        await const DatabaseFileRecovery().backupIfDue(
          file.path,
          DatabaseKind.normalLogs,
          now: base.add(const Duration(hours: 24, seconds: 1)),
        ),
        isTrue,
      );
      final refreshed = await openDatabase(
        current.path,
        readOnly: true,
        singleInstance: false,
      );
      expect((await refreshed.query('dns_log')).single['marker'], 'newer');
      await refreshed.close();
    } finally {
      await writer.close();
    }
  });

  test('完整 schema 可在恢复后正常打开', () async {
    final db = await databaseFactory.openDatabase(inMemoryDatabasePath);
    for (final sql in DatabaseSchema.statementsFor(DatabaseKind.normalLogs)) {
      await db.execute(sql);
    }
    await db.close();
  });
}
