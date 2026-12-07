import 'dart:async';

import 'package:diting_android/data/db/subscription_models.dart';
import 'package:diting_android/data/db/subscription_repository.dart';
import 'package:diting_android/data/subscriptions/subscription_fetcher.dart';
import 'package:diting_android/state/subscription_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  setUpAll(() {
    sqfliteFfiInit();
    databaseFactory = databaseFactoryFfi;
  });

  late Database db;

  setUp(() async {
    db = await databaseFactory.openDatabase(inMemoryDatabasePath);
    await db.execute(
      'CREATE TABLE subscription ('
      'id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, '
      'url TEXT NOT NULL, '
      'name TEXT NOT NULL, '
      'sourceType TEXT NOT NULL, '
      'kind TEXT NOT NULL, '
      'enabled INTEGER NOT NULL, '
      'ruleCount INTEGER NOT NULL, '
      'lastUpdated INTEGER NOT NULL, '
      'addedAt INTEGER NOT NULL, '
      'importState TEXT NOT NULL, '
      'importError TEXT, '
      'httpEtag TEXT, '
      'httpLastModified TEXT, '
      'ruleSetHash TEXT, '
      'lastAttemptAt INTEGER NOT NULL, '
      'consecutiveFailureCount INTEGER NOT NULL, '
      'mirrorTemplate TEXT, '
      'mirrorFallback INTEGER NOT NULL, '
      'groupId INTEGER)',
    );
    await db.execute(
      'CREATE TABLE subscription_group ('
      'id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, '
      'name TEXT NOT NULL, '
      'autoUpdateEnabled INTEGER NOT NULL, '
      'addedAt INTEGER NOT NULL)',
    );
  });

  tearDown(() => db.close());

  Future<int> insertRemote(ProviderContainer container) async {
    final repository = await container.read(
      subscriptionRepositoryProvider.future,
    );
    return repository!.insert(
      SubscriptionRecord(
        id: 0,
        url: 'https://example.com/rules.txt',
        name: '示例订阅',
        sourceType: SubscriptionSourceType.remote,
        enabled: true,
        ruleCount: 0,
        lastUpdated: 0,
        addedAt: 1,
        importState: SubscriptionImportState.ready,
        lastAttemptAt: 0,
        consecutiveFailureCount: 0,
        mirrorFallback: true,
      ),
    );
  }

  test('下载抛异常时更新结束，忙碌标记复位并记下失败', () async {
    final container = ProviderContainer(
      overrides: [
        subscriptionDatabaseProvider.overrideWith((ref) async => db),
        subscriptionFetcherProvider.overrideWithValue(_ThrowingFetcher()),
      ],
    );
    addTearDown(container.dispose);
    final id = await insertRemote(container);

    final result = await container
        .read(subscriptionUpdateProvider.notifier)
        .updateOne(id);

    final state = container.read(subscriptionUpdateProvider);
    expect(result?.isFailure, isTrue);
    expect(state.isBusy, isFalse);
    expect(state.updatingIds, isEmpty);
    expect(state.lastMessage, isNotNull);
  });

  test('更新结束后列表重新读库，不依赖仓储的写回调', () async {
    final container = ProviderContainer(
      overrides: [
        subscriptionDatabaseProvider.overrideWith((ref) async => db),
        subscriptionRepositoryProvider.overrideWith(
          (ref) async => SubscriptionRepository(db),
        ),
        subscriptionFetcherProvider.overrideWithValue(_NotModifiedFetcher()),
      ],
    );
    addTearDown(container.dispose);
    final id = await insertRemote(container);
    final before = await container.read(subscriptionEntriesProvider.future);
    expect(before.single.lastAttemptAt, 0);

    await container.read(subscriptionUpdateProvider.notifier).updateOne(id);

    final after = await container.read(subscriptionEntriesProvider.future);
    expect(after.single.lastAttemptAt, greaterThan(0));
    expect(container.read(subscriptionUpdateProvider).isBusy, isFalse);
  });

  test('单条更新结束后卡片进度补满并保持可见', () async {
    final container = ProviderContainer(
      overrides: [
        subscriptionDatabaseProvider.overrideWith((ref) async => db),
        subscriptionFetcherProvider.overrideWithValue(_NotModifiedFetcher()),
      ],
    );
    addTearDown(container.dispose);
    final id = await insertRemote(container);

    await container.read(subscriptionUpdateProvider.notifier).updateOne(id);

    final state = container.read(subscriptionUpdateProvider);
    expect(state.cardProgressId, id);
    expect(state.cardProgress, 1);
    expect(state.cardProgressVisible, isTrue);
    expect(state.updatingIds, isEmpty);
    expect(state.isBusy, isFalse);
  });

  test('超大订阅在确认框拒绝后跳过导入，不写规则也不标记失败', () async {
    final container = ProviderContainer(
      overrides: [
        subscriptionDatabaseProvider.overrideWith((ref) async => db),
        subscriptionFetcherProvider.overrideWithValue(_LargeContentFetcher()),
      ],
    );
    addTearDown(container.dispose);
    final id = await insertRemote(container);

    var asked = 0;
    final result = await container
        .read(subscriptionUpdateProvider.notifier)
        .updateOne(
          id,
          confirmLarge: (entry, byteLength) async {
            asked++;
            expect(byteLength, greaterThan(maxSubscriptionBytes));
            return false;
          },
        );

    expect(asked, 1);
    expect(result?.isSkipped, isTrue);
    expect(result?.isFailure, isFalse);
    expect(container.read(subscriptionUpdateProvider).isBusy, isFalse);
    final rows = await db.query(
      'subscription',
      where: 'id = ?',
      whereArgs: [id],
    );
    expect(rows.single['importState'], 'ready');
    expect(rows.single['ruleCount'], 0);
  });

  test('同时加载同一订阅的两次更新只发起一次下载', () async {
    final repository = _HeldReadRepository(db);
    final fetcher = _CountingFetcher();
    final container = ProviderContainer(
      overrides: [
        subscriptionRepositoryProvider.overrideWith((ref) async => repository),
        subscriptionFetcherProvider.overrideWithValue(fetcher),
      ],
    );
    addTearDown(container.dispose);
    final id = await insertRemote(container);
    final notifier = container.read(subscriptionUpdateProvider.notifier);
    final first = notifier.updateOne(id);
    final second = notifier.updateOne(id);
    await repository.started.future;
    repository.release.complete();
    await fetcher.started.future;
    fetcher.release.complete();
    final results = await Future.wait([first, second]);
    expect(fetcher.calls, 1);
    expect(results.where((result) => result != null), hasLength(1));
    expect(container.read(subscriptionUpdateProvider).isBusy, isFalse);
  });

  test('订阅读取完成前销毁容器不会启动下载或写入已销毁状态', () async {
    final repository = _HeldReadRepository(db);
    final fetcher = _CountingFetcher();
    final container = ProviderContainer(
      overrides: [
        subscriptionRepositoryProvider.overrideWith((ref) async => repository),
        subscriptionFetcherProvider.overrideWithValue(fetcher),
      ],
    );
    final id = await insertRemote(container);
    final pending = container
        .read(subscriptionUpdateProvider.notifier)
        .updateOne(id);
    await repository.started.future;
    container.dispose();
    repository.release.complete();
    expect(await pending, isNull);
    expect(fetcher.calls, 0);
  });

  test('等待单条订阅读取时开始批量更新不会被单条更新覆盖', () async {
    final repository = _HeldReadRepository(db);
    final fetcher = _CountingFetcher();
    final container = ProviderContainer(
      overrides: [
        subscriptionRepositoryProvider.overrideWith((ref) async => repository),
        subscriptionFetcherProvider.overrideWithValue(fetcher),
      ],
    );
    addTearDown(container.dispose);
    final id = await insertRemote(container);
    final entry = SubscriptionEntry(record: (await repository.all()).single);
    final notifier = container.read(subscriptionUpdateProvider.notifier);
    final single = notifier.updateOne(id);
    await repository.started.future;
    final batch = notifier.updateAll([entry]);
    await fetcher.started.future;
    repository.release.complete();
    try {
      expect(await single.timeout(const Duration(seconds: 2)), isNull);
    } finally {
      fetcher.release.complete();
      await batch;
    }
    expect(fetcher.calls, 1);
    expect(container.read(subscriptionUpdateProvider).isBusy, isFalse);
  });

  test('等待其他更新结束时销毁容器可安全结束排队任务', () async {
    final fetcher = _CountingFetcher();
    final container = ProviderContainer(
      overrides: [
        subscriptionRepositoryProvider.overrideWith(
          (ref) async => SubscriptionRepository(db),
        ),
        subscriptionFetcherProvider.overrideWithValue(fetcher),
      ],
    );
    final id = await insertRemote(container);
    final notifier = container.read(subscriptionUpdateProvider.notifier);
    final active = notifier.updateOne(id);
    await fetcher.started.future;
    final queued = notifier.updateIds([id]);
    container.dispose();
    fetcher.release.complete();
    await active;
    await queued;
    expect(fetcher.calls, 1);
  });
}

class _HeldReadRepository extends SubscriptionRepository {
  _HeldReadRepository(super.db);

  final started = Completer<void>();
  final release = Completer<void>();

  @override
  Future<SubscriptionRecord?> byId(int id) async {
    if (!started.isCompleted) started.complete();
    await release.future;
    return super.byId(id);
  }
}

class _CountingFetcher implements SubscriptionFetcher {
  int calls = 0;
  final started = Completer<void>();
  final release = Completer<void>();

  @override
  Future<SubscriptionFetchResult> fetch(
    SubscriptionRecord record, {
    bool useValidators = true,
  }) async {
    calls++;
    if (!started.isCompleted) started.complete();
    await release.future;
    return const SubscriptionFetchResult.notModified();
  }
}

class _ThrowingFetcher implements SubscriptionFetcher {
  @override
  Future<SubscriptionFetchResult> fetch(
    SubscriptionRecord record, {
    bool useValidators = true,
  }) async {
    throw StateError('boom');
  }
}

class _NotModifiedFetcher implements SubscriptionFetcher {
  @override
  Future<SubscriptionFetchResult> fetch(
    SubscriptionRecord record, {
    bool useValidators = true,
  }) async => const SubscriptionFetchResult.notModified();
}

class _LargeContentFetcher implements SubscriptionFetcher {
  @override
  Future<SubscriptionFetchResult> fetch(
    SubscriptionRecord record, {
    bool useValidators = true,
  }) async => SubscriptionFetchResult(
    outcome: SubscriptionFetchOutcome.content,
    content: 'example.com\n',
    byteLength: maxSubscriptionBytes + 1,
    requestedUrl: record.url,
  );
}
