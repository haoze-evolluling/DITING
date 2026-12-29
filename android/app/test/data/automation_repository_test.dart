import 'package:diting_android/data/db/automation_models.dart';
import 'package:diting_android/data/db/automation_repository.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:sqflite/sqflite.dart' show Sqflite;
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  group('自动化事件仓库', _events);
}

void _events() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUpAll(() {
    sqfliteFfiInit();
    databaseFactory = databaseFactoryFfi;
  });

  late Database db;
  late AutomationRepository repository;

  setUp(() async {
    db = await databaseFactory.openDatabase(inMemoryDatabasePath);
    await db.execute(
      'CREATE TABLE automation_event ('
      'id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, '
      'ts INTEGER NOT NULL, rule_id TEXT, event TEXT NOT NULL, '
      'outcome TEXT, detail_json TEXT)',
    );
    await db.execute(
      'CREATE INDEX index_automation_event_ts ON automation_event (ts)',
    );
    repository = AutomationRepository(db);
  });

  tearDown(() async {
    await db.close();
  });

  Future<void> seed(int count) async {
    for (var ts = 1; ts <= count; ts++) {
      await db.insert('automation_event', {
        'ts': ts,
        'rule_id': 'rule-1',
        'event': 'manual',
        'outcome': '',
        'detail_json': '{}',
      });
    }
  }

  test('写入事件后只保留最近的记录', () async {
    await seed(AutomationRepository.maxEventRows);

    await repository.logEvent(
      const AutomationEvent(ts: 1001, ruleId: 'rule-1', event: 'manual'),
    );

    final count = Sqflite.firstIntValue(
      await db.rawQuery('SELECT COUNT(*) FROM automation_event'),
    );
    expect(count, AutomationRepository.maxEventRows);
    final oldest = await db.query(
      'automation_event',
      orderBy: 'ts ASC',
      limit: 1,
    );
    expect(oldest.single['ts'], 2);
    final events = await repository.events();
    expect(events, hasLength(200));
    expect(events.first.ts, 1001);
  });

  test('记录数未超上限时不会删除旧事件', () async {
    await seed(5);

    await repository.logEvent(
      const AutomationEvent(ts: 6, ruleId: 'rule-1', event: 'manual'),
    );

    final count = Sqflite.firstIntValue(
      await db.rawQuery('SELECT COUNT(*) FROM automation_event'),
    );
    expect(count, 6);
  });
}
