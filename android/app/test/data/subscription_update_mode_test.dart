import 'dart:async';
import 'dart:io';

import 'package:diting_android/data/db/database_schema.dart';
import 'package:diting_android/data/db/datasets.dart';
import 'package:diting_android/data/db/storage_contract.dart';
import 'package:diting_android/data/db/subscription_models.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/data/rules/rule_importer.dart';
import 'package:diting_android/data/subscriptions/subscription_fetcher.dart';
import 'package:diting_android/state/subscription_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  setUpAll(() {
    sqfliteFfiInit();
    databaseFactory = databaseFactoryFfi;
  });

  late Directory directory;
  late Database normal;
  late Database express;
  late MemoryLegacyPrefsStore store;
  late _HeldFetcher fetcher;
  late ProviderContainer container;

  Future<Database> open(String name) async {
    final db = await databaseFactory.openDatabase('${directory.path}/$name.db');
    for (final sql in DatabaseSchema.statementsFor(DatabaseKind.normalRules)) {
      await db.execute(sql);
    }
    await db.insert('subscription', {
      'id': 1,
      'url': 'https://example.test/$name.txt',
      'name': name,
      'sourceType': 'remote',
      'kind': 'domain',
      'enabled': 1,
      'ruleCount': 0,
      'lastUpdated': 0,
      'addedAt': 1,
      'importState': 'ready',
      'lastAttemptAt': 0,
      'consecutiveFailureCount': 0,
      'mirrorFallback': 1,
    });
    return db;
  }

  void switchMode() {
    LegacySettings(store).setWorkModeRaw('express');
    container.read(legacySettingsRevisionProvider.notifier).bump();
    expect(container.read(activeDataSetProvider), DataSet.express);
  }

  setUp(() async {
    directory = await Directory.systemTemp.createTemp('subscription-mode-');
    normal = await open('normal');
    express = await open('express');
    store = MemoryLegacyPrefsStore();
    fetcher = _HeldFetcher();
    container = ProviderContainer(
      overrides: [
        legacyPrefsStoreProvider.overrideWithValue(store),
        subscriptionDatabaseProvider.overrideWith((ref) async {
          return ref.watch(activeDataSetProvider) == DataSet.normal
              ? normal
              : express;
        }),
        subscriptionFetcherProvider.overrideWithValue(fetcher),
      ],
    );
  });

  tearDown(() async {
    container.dispose();
    await normal.close();
    await express.close();
    await directory.delete(recursive: true);
  });

  Future<void> expectUntouched(Database db) async {
    final row = (await db.query('subscription')).single;
    expect(row['importState'], 'ready');
    expect(row['ruleCount'], 0);
    expect(row['lastAttemptAt'], 0);
    expect(row['consecutiveFailureCount'], 0);
    expect(await db.query('block_rule'), isEmpty);
  }

  test('下载过程中切换模式不会把规则或状态写入另一模式', () async {
    final pending = container
        .read(subscriptionUpdateProvider.notifier)
        .updateOne(1);
    await fetcher.started.future;
    switchMode();
    fetcher.release.complete();
    expect((await pending)?.isSkipped, isTrue);
    await expectUntouched(normal);
    await expectUntouched(express);
    expect(container.read(subscriptionUpdateProvider).isBusy, isFalse);
  });

  test('切换模式后下载抛错仍恢复原模式状态且不污染新模式', () async {
    fetcher.throwAfterRelease = true;
    final pending = container
        .read(subscriptionUpdateProvider.notifier)
        .updateOne(1);
    await fetcher.started.future;
    switchMode();
    fetcher.release.complete();
    expect((await pending)?.isSkipped, isTrue);
    await expectUntouched(normal);
    await expectUntouched(express);
  });

  test('取消更新时保留订阅原来的失败原因', () async {
    await normal.update('subscription', {
      'importState': 'failed',
      'importError': 'Previous failure',
      'consecutiveFailureCount': 2,
    });
    final pending = container
        .read(subscriptionUpdateProvider.notifier)
        .updateOne(1);
    await fetcher.started.future;
    switchMode();
    fetcher.release.complete();
    expect((await pending)?.isSkipped, isTrue);
    final original = (await normal.query('subscription')).single;
    expect(original['importState'], 'failed');
    expect(original['importError'], 'Previous failure');
    expect(original['consecutiveFailureCount'], 2);
    await expectUntouched(express);
  });

  test('切换模式会取消批量更新余下条目和排队的旧模式 ID', () async {
    final repository = await container.read(
      subscriptionRepositoryProvider.future,
    );
    final entry = SubscriptionEntry(record: (await repository!.all()).single);
    final updater = container.read(subscriptionUpdateProvider.notifier);
    final batch = updater.updateAll([entry, entry]);
    await fetcher.started.future;
    final queued = updater.updateIds([1]);
    switchMode();
    fetcher.release.complete();
    await batch;
    await queued;
    expect(fetcher.calls, 1);
    await expectUntouched(normal);
    await expectUntouched(express);
  });

  test('导入已开始时切换模式，规则、版本和计数仍写入原数据库', () async {
    final importer = _HeldImporter(normal);
    container.dispose();
    container = ProviderContainer(
      overrides: [
        legacyPrefsStoreProvider.overrideWithValue(store),
        subscriptionDatabaseProvider.overrideWith((ref) async {
          return ref.watch(activeDataSetProvider) == DataSet.normal
              ? normal
              : express;
        }),
        subscriptionFetcherProvider.overrideWithValue(fetcher),
        ruleImporterProvider.overrideWith((ref) async => importer),
      ],
    );
    final pending = container
        .read(subscriptionUpdateProvider.notifier)
        .updateOne(1);
    await fetcher.started.future;
    fetcher.release.complete();
    await importer.started.future;
    switchMode();
    importer.release.complete();
    expect((await pending)?.isSuccess, isTrue);
    final row = (await normal.query('subscription')).single;
    expect(row['ruleCount'], 1);
    expect(row['importState'], 'ready');
    expect(await normal.query('block_rule'), hasLength(1));
    expect(await normal.query('rule_version'), hasLength(1));
    await expectUntouched(express);
    expect(await express.query('rule_version'), isEmpty);
  });

  test('容器销毁后下载完成可释放进度并恢复原始导入状态', () async {
    final updater = container.read(subscriptionUpdateProvider.notifier);
    final pending = updater.updateOne(1);
    await fetcher.started.future;
    container.dispose();
    updater.reportDownloadProgress(50, 100);
    fetcher.release.complete();
    expect((await pending)?.isSkipped, isTrue);
    await expectUntouched(normal);
    await expectUntouched(express);
  });

  test('导入开始后切换模式并失败，只标记原数据库的订阅失败', () async {
    final importer = _HeldImporter(normal)..throwAfterRelease = true;
    container.dispose();
    container = ProviderContainer(
      overrides: [
        legacyPrefsStoreProvider.overrideWithValue(store),
        subscriptionDatabaseProvider.overrideWith((ref) async {
          return ref.watch(activeDataSetProvider) == DataSet.normal
              ? normal
              : express;
        }),
        subscriptionFetcherProvider.overrideWithValue(fetcher),
        ruleImporterProvider.overrideWith((ref) async => importer),
      ],
    );
    final pending = container
        .read(subscriptionUpdateProvider.notifier)
        .updateOne(1);
    await fetcher.started.future;
    fetcher.release.complete();
    await importer.started.future;
    switchMode();
    importer.release.complete();
    expect((await pending)?.isFailure, isTrue);
    final original = (await normal.query('subscription')).single;
    expect(original['importState'], 'failed');
    expect(original['consecutiveFailureCount'], 1);
    await expectUntouched(express);
  });
}

class _HeldFetcher implements SubscriptionFetcher {
  final started = Completer<void>();
  final release = Completer<void>();
  int calls = 0;
  bool throwAfterRelease = false;

  @override
  Future<SubscriptionFetchResult> fetch(
    SubscriptionRecord record, {
    bool useValidators = true,
  }) async {
    calls++;
    if (!started.isCompleted) started.complete();
    await release.future;
    if (throwAfterRelease) throw StateError('Connection reset');
    return SubscriptionFetchResult(
      outcome: SubscriptionFetchOutcome.content,
      content: '||mode-test.example^\n',
      byteLength: 21,
      requestedUrl: record.url,
    );
  }
}

class _HeldImporter extends RuleImporter {
  _HeldImporter(super.db);

  final started = Completer<void>();
  final release = Completer<void>();
  bool throwAfterRelease = false;

  @override
  Future<RuleDocumentImport> importDocument(
    String document, {
    required String source,
    required String staging,
    required bool enabled,
    required int subscriptionId,
    required String? knownHash,
    required int now,
    int maxVersionRules = 60000,
  }) async {
    started.complete();
    await release.future;
    if (throwAfterRelease) throw RuleImportException('Storage unavailable');
    return super.importDocument(
      document,
      source: source,
      staging: staging,
      enabled: enabled,
      subscriptionId: subscriptionId,
      knownHash: knownHash,
      now: now,
      maxVersionRules: maxVersionRules,
    );
  }
}
