import 'dart:async';

import 'package:diting_android/data/backup/backup_importer.dart';
import 'package:diting_android/data/backup/backup_models.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/auto_backup_providers.dart';
import 'package:diting_android/state/backup_providers.dart';
import 'package:diting_android/state/subscription_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:sqflite/sqflite.dart';

const _document =
    '{"format":"diting-backup","version":2,"data":'
    '{"cache":{"enabled":false,"preset":"standard","ttlScalePercent":75}}}';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  late MemoryLegacyPrefsStore store;
  late _HeldImporter importer;
  late _HeldHistoryBridge history;
  late ProviderContainer container;

  ProviderContainer create({Completer<Database?>? database}) =>
      ProviderContainer(
        overrides: [
          legacyPrefsStoreProvider.overrideWithValue(store),
          subscriptionDatabaseProvider.overrideWith((ref) async {
            return database == null ? null : await database.future;
          }),
          backupImporterProvider.overrideWithValue(importer),
          autoBackupBridgeProvider.overrideWithValue(history),
        ],
      );

  void switchMode() {
    LegacySettings(store).setWorkModeRaw('express');
    container.read(legacySettingsRevisionProvider.notifier).bump();
  }

  setUp(() {
    store = MemoryLegacyPrefsStore();
    importer = _HeldImporter();
    history = _HeldHistoryBridge();
    container = create();
  });
  tearDown(() => container.dispose());

  test('等待数据库时切换模式会取消恢复，避免混用数据库和偏好容器', () async {
    container.dispose();
    final database = Completer<Database?>();
    container = create(database: database);
    final pending = container.read(backupActionsProvider).importText(_document);
    switchMode();
    database.complete(null);
    expect((await pending).cancelled, isTrue);
    expect(importer.calls, 0);
  });

  test('已开始的恢复在切换模式后仍写入原模式的偏好容器', () async {
    final pending = container.read(backupActionsProvider).importText(_document);
    await importer.started.future;
    switchMode();
    importer.release.complete();
    final result = await pending;
    expect(result.failed, isFalse, reason: result.fatalError);
    expect(result.failedGroups, isEmpty);
    final normal = LegacySettings(
      store,
      dnsContainer: LegacySettings.uiContainer,
    );
    final express = LegacySettings(
      store,
      dnsContainer: LegacySettings.expressContainer,
    );
    expect(normal.dataset.cacheEnabled, isFalse);
    expect(express.dataset.cacheEnabled, isTrue);
  });

  test('已开始的恢复在容器销毁后完成不会访问已销毁 Ref', () async {
    final pending = container.read(backupActionsProvider).importText(_document);
    await importer.started.future;
    container.dispose();
    importer.release.complete();
    final result = await pending;
    expect(result.failed, isFalse, reason: result.fatalError);
    expect(LegacySettings(store).dataset.cacheEnabled, isFalse);
  });

  test('读取历史备份期间切换模式会取消恢复', () async {
    final pending = container
        .read(autoBackupRunnerProvider)
        .restore(history.entry);
    await history.readStarted.future;
    switchMode();
    history.readRelease.complete();
    expect((await pending).cancelled, isTrue);
    expect(importer.calls, 0);
  });

  test('列出最新备份期间切换模式不会读取或恢复到新模式', () async {
    final pending = container.read(autoBackupRunnerProvider).restoreLatest();
    await history.listStarted.future;
    switchMode();
    history.listRelease.complete();
    expect((await pending).cancelled, isTrue);
    expect(history.readCalls, 0);
    expect(importer.calls, 0);
  });

  test('历史备份读取完成前销毁容器可以安全取消恢复', () async {
    final pending = container
        .read(autoBackupRunnerProvider)
        .restore(history.entry);
    await history.readStarted.future;
    container.dispose();
    history.readRelease.complete();
    expect((await pending).cancelled, isTrue);
    expect(importer.calls, 0);
  });

  test('自动备份保存完成前销毁容器不会写入已销毁状态', () async {
    final exported = Completer<AutoBackupWriteOutcome>();
    container.dispose();
    container = ProviderContainer(
      overrides: [
        legacyPrefsStoreProvider.overrideWithValue(store),
        backupActionsProvider.overrideWith(
          (ref) => _HeldBackupActions(ref, exported.future),
        ),
      ],
    );
    final pending = container.read(autoBackupRunnerProvider).backupNow();
    container.dispose();
    exported.complete(const AutoBackupWriteOutcome.saved(1, 'backup.json'));
    final result = await pending;
    expect(result.didRun, isTrue);
    expect(result.fileName, 'backup.json');
  });
}

class _HeldImporter extends BackupImporter {
  int calls = 0;
  final started = Completer<void>();
  final release = Completer<void>();

  @override
  Future<BackupImportResult> import(
    String content,
    BackupImportTarget target, {
    String? sourceName,
    bool requireComplete = false,
  }) async {
    calls++;
    started.complete();
    await release.future;
    return super.import(
      content,
      target,
      sourceName: sourceName,
      requireComplete: requireComplete,
    );
  }
}

class _HeldHistoryBridge extends AutoBackupBridge {
  final readStarted = Completer<void>();
  final readRelease = Completer<void>();
  final listStarted = Completer<void>();
  final listRelease = Completer<void>();
  int readCalls = 0;
  final entry = AutoBackupEntry(
    name: 'backup.json',
    sizeBytes: _document.length,
    modifiedAt: DateTime(2026, 12, 7),
  );

  @override
  Future<AutoBackupRead> read(String name) async {
    readCalls++;
    readStarted.complete();
    await readRelease.future;
    return const AutoBackupRead(content: _document);
  }

  @override
  Future<List<AutoBackupEntry>> list() async {
    listStarted.complete();
    await listRelease.future;
    return [entry];
  }
}

class _HeldBackupActions extends BackupActions {
  _HeldBackupActions(super.ref, this.outcome);

  final Future<AutoBackupWriteOutcome> outcome;

  @override
  Future<AutoBackupWriteOutcome> exportToAutoBackup(Set<BackupGroup> groups) =>
      outcome;
}
