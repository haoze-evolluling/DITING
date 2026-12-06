import 'dart:async';
import 'dart:io';

import 'package:diting_android/data/db/database_schema.dart';
import 'package:diting_android/data/db/rule_list_cache.dart';
import 'package:diting_android/data/db/rule_providers.dart';
import 'package:diting_android/data/db/rule_repository.dart';
import 'package:diting_android/data/db/storage_contract.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:path/path.dart' as p;
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  setUpAll(() {
    sqfliteFfiInit();
    databaseFactory = databaseFactoryFfi;
  });

  group('缓存读写', _cacheRoundTrip);
  group('缓存失效', _cacheInvalidation);
  group('加载器', _loader);
}

class _CountingRepository extends RuleRepository {
  _CountingRepository(super.db, {super.sourceFile});

  int pageLoads = 0;

  bool delayFirstPage = false;

  final Completer<void> firstPage = Completer<void>();

  var _delayed = false;

  @override
  Future<List<MockRule>> loadKindPage(
    RuleKind kind, {
    int? beforeId,
    int limit = RuleRepository.loadPageSize,
    Map<int, String>? subscriptionNames,
  }) async {
    pageLoads++;
    if (delayFirstPage && !_delayed) {
      _delayed = true;
      if (!firstPage.isCompleted) firstPage.complete();
      await Future<void>.delayed(const Duration(milliseconds: 80));
    }
    return super.loadKindPage(
      kind,
      beforeId: beforeId,
      limit: limit,
      subscriptionNames: subscriptionNames,
    );
  }
}

Future<({Directory dir, Database db, _CountingRepository repo})>
_openRepo() async {
  final dir = await Directory.systemTemp.createTemp('diting_rule_cache_test');
  final db = await databaseFactory.openDatabase(p.join(dir.path, 'rules.db'));
  for (final statement in DatabaseSchema.statementsFor(
    DatabaseKind.normalRules,
  )) {
    await db.execute(statement);
  }
  await db.insert('subscription', {
    'url': 'https://example.test/list.txt',
    'name': '订阅甲',
    'sourceType': 'remote',
    'kind': 'domain',
    'enabled': 1,
    'ruleCount': 0,
    'lastUpdated': 1,
    'addedAt': 1,
    'importState': 'ready',
    'lastAttemptAt': 1,
    'consecutiveFailureCount': 0,
    'mirrorFallback': 0,
  });
  final repo = _CountingRepository(db, sourceFile: 'rules.db');
  return (dir: dir, db: db, repo: repo);
}

Future<void> _closeRepo(
  ({Directory dir, Database db, _CountingRepository repo}) context,
) async {
  await RuleListCache(context.repo).deleteAll();
  await context.db.close();
  await context.dir.delete(recursive: true);
}

Future<int> _insertBlock(
  Database db,
  String pattern, {
  String source = 'useradd',
  String? group,
  bool enabled = true,
}) async {
  final id = await db.insert('block_rule', {
    'pattern': pattern,
    'rawLine': pattern,
    'addedAt': 1,
    'enabled': enabled ? 1 : 0,
    'important': 0,
    'appScope': null,
    'appInverted': 0,
    'isWildcard': 0,
    'isRegex': 0,
    'groupName': group,
  });
  await db.insert('block_rule_source', {
    'ruleId': id,
    'source': source,
    'enabled': 1,
  });
  return id;
}

MockRule _rule(
  String id,
  String pattern, {
  RuleKind kind = RuleKind.block,
  RuleSource source = RuleSource.user,
  String? subscriptionName,
  String? group,
  String? target,
  bool enabled = true,
  bool important = false,
}) => MockRule(
  id: id,
  pattern: pattern,
  kind: kind,
  source: source,
  enabled: enabled,
  important: important,
  group: group,
  subscriptionName: subscriptionName,
  target: target,
);

void _cacheRoundTrip() {
  late ({Directory dir, Database db, _CountingRepository repo}) context;

  setUp(() async => context = await _openRepo());
  tearDown(() async => _closeRepo(context));

  test('按页写回后能还原全部字段', () async {
    final instance = (await context.repo.readRuleListState())!.instance;
    final cache = RuleListCache(context.repo);
    final path = cache.pathFor(RuleKind.block);
    final first = [
      _rule('10', '例子.example', group: '组一'),
      _rule(
        '9',
        'sub.example',
        source: RuleSource.subscription,
        subscriptionName: '订阅甲',
      ),
      _rule('8', 'preset.example', source: RuleSource.preset, enabled: false),
    ];
    final second = [
      _rule(
        '7',
        'rewrite.example',
        kind: RuleKind.rewrite,
        target: 'https://target.test',
        important: true,
      ),
    ];

    final writer = await cache.openWriter(
      RuleKind.block,
      instance: instance,
      pageSize: RuleRepository.loadPageSize,
      truncateAt: 0,
      subscriptionIds: const {'订阅甲': 1},
    );
    expect(writer, isNotNull);
    await writer!.addPage(rules: first, lastId: 10, more: true);
    await writer.addPage(rules: second, lastId: 7, more: false);
    await writer.finish();
    await writer.close();

    final reader = await cache.openReader(
      RuleKind.block,
      instance: instance,
      pageSize: RuleRepository.loadPageSize,
      subscriptions: await context.repo.subscriptionNames(),
    );
    expect(reader, isNotNull);
    final page1 = await reader!.nextPage();
    expect(page1!.lastId, 10);
    expect(page1.more, isTrue);
    expect(page1.rules, hasLength(3));
    expect(page1.rules[0].pattern, '例子.example');
    expect(page1.rules[0].group, '组一');
    expect(page1.rules[0].kind, RuleKind.block);
    expect(page1.rules[0].id, '10');
    expect(page1.rules[1].source, RuleSource.subscription);
    expect(page1.rules[1].subscriptionName, '订阅甲');
    expect(page1.rules[2].source, RuleSource.preset);
    expect(page1.rules[2].enabled, isFalse);

    final page2 = await reader.nextPage();
    expect(page2!.lastId, 7);
    expect(page2.more, isFalse);
    expect(page2.rules.single.kind, RuleKind.block);
    expect(page2.rules.single.target, 'https://target.test');
    expect(page2.rules.single.important, isTrue);
    expect(reader.complete, isTrue);
    expect(await reader.nextPage(), isNull);
    final length = await File(path).length();
    expect(reader.validEnd, length - 16);
    await reader.close();
  });
}

void _cacheInvalidation() {
  late ({Directory dir, Database db, _CountingRepository repo}) context;

  setUp(() async => context = await _openRepo());
  tearDown(() async => _closeRepo(context));

  test('规则表写入会标记缓存过期，实例不同则拒绝缓存', () async {
    final initial = (await context.repo.readRuleListState())!;
    expect(initial.dirty, isFalse);

    Future<void> expectDirty(Future<void> Function() action) async {
      await action();
      expect((await context.repo.readRuleListState())!.dirty, isTrue);
      await context.repo.clearRuleListDirty();
      expect((await context.repo.readRuleListState())!.dirty, isFalse);
    }

    final id = await _insertBlock(context.db, 'changed.example');
    await expectDirty(() async {});
    await expectDirty(() => context.repo.setEnabled(RuleKind.block, id, false));
    await expectDirty(
      () => context.db.update(
        'block_rule_source',
        {'enabled': 0},
        where: 'ruleId = ?',
        whereArgs: [id],
      ),
    );

    final cache = RuleListCache(context.repo);
    final writer = await cache.openWriter(
      RuleKind.block,
      instance: initial.instance,
      pageSize: RuleRepository.loadPageSize,
      truncateAt: 0,
      subscriptionIds: const {},
    );
    await writer!.addPage(
      rules: [_rule('$id', 'changed.example')],
      lastId: id,
      more: false,
    );
    await writer.finish();
    await writer.close();

    final reader = await cache.openReader(
      RuleKind.block,
      instance: initial.instance,
      pageSize: RuleRepository.loadPageSize,
      subscriptions: const {},
    );
    expect(reader, isNotNull);
    await reader!.close();

    final staleReader = await cache.openReader(
      RuleKind.block,
      instance: initial.instance ^ 1,
      pageSize: RuleRepository.loadPageSize,
      subscriptions: const {},
    );
    await staleReader?.close();
    expect(staleReader, isNull);

    await expectDirty(
      () => context.db.delete('block_rule', where: 'id = ?', whereArgs: [id]),
    );
  });

  test('截断的缓存只回放完整页，可从断点续写', () async {
    final instance = (await context.repo.readRuleListState())!.instance;
    final cache = RuleListCache(context.repo);
    final path = cache.pathFor(RuleKind.block);
    final writer = await cache.openWriter(
      RuleKind.block,
      instance: instance,
      pageSize: RuleRepository.loadPageSize,
      truncateAt: 0,
      subscriptionIds: const {},
    );
    await writer!.addPage(
      rules: [_rule('3', 'a.example'), _rule('2', 'b.example')],
      lastId: 3,
      more: true,
    );
    await writer.addPage(
      rules: [_rule('1', 'c.example')],
      lastId: 1,
      more: true,
    );
    await writer.close();

    final handle = await File(path).open(mode: FileMode.append);
    await handle.truncate(await handle.length() - 5);
    await handle.close();

    final reader = await cache.openReader(
      RuleKind.block,
      instance: instance,
      pageSize: RuleRepository.loadPageSize,
      subscriptions: const {},
    );
    expect(reader, isNotNull);
    final first = await reader!.nextPage();
    expect(first!.rules.map((rule) => rule.pattern), [
      'a.example',
      'b.example',
    ]);
    expect(await reader.nextPage(), isNull);
    expect(reader.complete, isFalse);
    expect(reader.lastId, 3);
    final resumeAt = reader.validEnd;
    expect(resumeAt, lessThan(await File(path).length()));
    await reader.close();

    final resumed = await cache.openWriter(
      RuleKind.block,
      instance: instance,
      pageSize: RuleRepository.loadPageSize,
      truncateAt: resumeAt,
      subscriptionIds: const {},
    );
    await resumed!.addPage(
      rules: [_rule('1', 'c.example')],
      lastId: 1,
      more: false,
    );
    await resumed.finish();
    await resumed.close();

    final reopened = await cache.openReader(
      RuleKind.block,
      instance: instance,
      pageSize: RuleRepository.loadPageSize,
      subscriptions: const {},
    );
    final pages = <RuleListCachePage>[];
    while (true) {
      final page = await reopened!.nextPage();
      if (page == null) break;
      pages.add(page);
    }
    expect(pages, hasLength(2));
    expect(pages.last.rules.single.pattern, 'c.example');
    expect(reopened.complete, isTrue);
    await reopened.close();
  });
}

void _loader() {
  late ({Directory dir, Database db, _CountingRepository repo}) context;

  setUp(() async {
    context = await _openRepo();
    for (var index = 0; index < 3; index++) {
      await _insertBlock(context.db, 'block-$index.example');
    }
    for (var index = 0; index < 2; index++) {
      final id = await context.db.insert('allow_rule', {
        'pattern': 'allow-$index.example',
        'rawLine': 'allow-$index.example',
        'addedAt': 1,
        'enabled': 1,
        'important': 0,
        'appInverted': 0,
        'isWildcard': 0,
        'isRegex': 0,
      });
      await context.db.insert('allow_rule_source', {
        'ruleId': id,
        'source': 'useradd',
        'enabled': 1,
      });
    }
  });

  tearDown(() async => _closeRepo(context));

  test('只加载请求的类型，第二次从缓存命中', () async {
    ProviderContainer container() => ProviderContainer(
      overrides: [ruleRepositoryProvider.overrideWithValue(context.repo)],
    );

    final first = container();
    final firstNotifier = first.read(initialRulesProvider.notifier);
    firstNotifier.requestKind(RuleKind.block);
    await firstNotifier.ensureKind(RuleKind.block);
    final firstRules = first.read(initialRulesProvider);
    expect(firstRules[RuleKind.block], hasLength(3));
    expect(firstRules[RuleKind.allow], isEmpty);
    expect(context.repo.pageLoads, greaterThan(0));
    first.dispose();

    context.repo.pageLoads = 0;
    final second = container();
    final secondNotifier = second.read(initialRulesProvider.notifier);
    secondNotifier.requestKind(RuleKind.block);
    await secondNotifier.ensureKind(RuleKind.block);
    expect(second.read(initialRulesProvider)[RuleKind.block], hasLength(3));
    expect(context.repo.pageLoads, 0);
    second.dispose();

    await _insertBlock(context.db, 'new.example');
    context.repo.pageLoads = 0;
    final third = container();
    final thirdNotifier = third.read(initialRulesProvider.notifier);
    thirdNotifier.requestKind(RuleKind.block);
    await thirdNotifier.ensureKind(RuleKind.block);
    final thirdRules = third.read(initialRulesProvider)[RuleKind.block];
    expect(thirdRules, hasLength(4));
    expect(context.repo.pageLoads, greaterThan(0));
    third.dispose();
  });

  test('可见页面优先加载自己的类型', () async {
    final container = ProviderContainer(
      overrides: [ruleRepositoryProvider.overrideWithValue(context.repo)],
    );
    final notifier = container.read(initialRulesProvider.notifier);
    notifier.setActiveKind(RuleKind.allow);
    notifier.requestKinds(const [RuleKind.block, RuleKind.allow]);
    await notifier.ensureKind(RuleKind.allow);
    final afterAllow = container.read(initialRulesProvider);
    expect(afterAllow[RuleKind.allow], hasLength(2));
    expect(afterAllow[RuleKind.block], isEmpty);

    notifier.setActiveKind(RuleKind.block);
    await notifier.ensureKind(RuleKind.block);
    expect(container.read(initialRulesProvider)[RuleKind.block], hasLength(3));
    container.dispose();
  });

  test('加载中切换页面后从断点续读且不重复', () async {
    final batch = context.db.batch();
    for (var index = 0; index < 900; index++) {
      batch.insert('block_rule', {
        'pattern': 'bulk-$index.example',
        'rawLine': 'bulk-$index.example',
        'addedAt': 1,
        'enabled': 1,
        'important': 0,
        'appInverted': 0,
        'isWildcard': 0,
        'isRegex': 0,
      }, conflictAlgorithm: ConflictAlgorithm.ignore);
    }
    await batch.commit(noResult: true);
    context.repo
      ..delayFirstPage = true
      ..pageLoads = 0;

    final container = ProviderContainer(
      overrides: [ruleRepositoryProvider.overrideWithValue(context.repo)],
    );
    final notifier = container.read(initialRulesProvider.notifier);
    notifier.setActiveKind(RuleKind.block);
    final blockLoad = notifier.ensureKind(RuleKind.block);
    await context.repo.firstPage.future;
    notifier.setActiveKind(RuleKind.allow);
    await notifier.ensureKind(RuleKind.allow);
    expect(container.read(initialRulesProvider)[RuleKind.allow], hasLength(2));

    notifier.setActiveKind(RuleKind.block);
    await blockLoad;
    final blockRules = container.read(initialRulesProvider)[RuleKind.block]!;
    expect(blockRules, hasLength(903));
    expect(blockRules.map((rule) => rule.id).toSet(), hasLength(903));
    container.dispose();
  });
}
