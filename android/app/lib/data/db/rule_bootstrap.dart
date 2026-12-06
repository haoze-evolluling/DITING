import 'dart:async';

import 'package:diting_android/data/backup/backup_importer.dart';
import 'package:diting_android/data/db/datasets.dart';
import 'package:diting_android/data/db/app_database.dart';
import 'package:diting_android/data/db/rule_backup_restore.dart';
import 'package:diting_android/data/db/rule_database_recovery.dart';
import 'package:diting_android/data/db/rule_list_cache.dart';
import 'package:diting_android/data/db/preset_whitelist.dart';
import 'package:diting_android/data/db/rule_repository.dart';
import 'package:diting_android/data/db/subscription_repository.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/data/native/runtime_events.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:sqflite/sqflite.dart';

typedef RuleBootstrap = ({RuleRepository? repository});

const _openBudget = Duration(seconds: 12);

Future<RuleBootstrap> bootstrapRules(
  DataSet dataSet,
  DatasetSettings settings, {
  required int versionCode,
  LegacyPrefsStore? store,
}) async {
  final databaseFile = dataSet.ruleDatabase;
  final opened = await _openRuleDatabase(databaseFile);
  final db = opened.database;
  if (db == null) {
    return (repository: null);
  }

  final subscriptions = SubscriptionRepository(db);
  await subscriptions.resetInterruptedImports();
  await subscriptions.reconcileRuleCounts();

  final repository = RuleRepository(db, sourceFile: databaseFile);
  RuleDatabaseRecovery? restored;
  if (store != null) {
    restored = await RuleBackupRestorer().restore(
      database: databaseFile,
      store: store,
      prefsContainer: dataSet.prefsContainer,
      db: db,
      importer: const BackupImporter(),
    );
    if (restored != null) RuleDatabaseRecovery.record(restored);
  }
  final recovery = RuleDatabaseRecovery.lastResult(databaseFile);
  final rebuilt =
      recovery?.status == 'rebuilt' || recovery?.detail == 'json_backup';
  if (restored != null || opened.recovered || rebuilt) {
    await RuleListCache(repository).deleteAll();
  }
  if (!opened.recovered || rebuilt) {
    await seedPresetWhitelistIfNeeded(
      repository,
      settings,
      versionCode: versionCode,
      force: rebuilt,
    );
  }
  unawaited(RuleDatabaseRecovery.backup(databaseFile));
  return (repository: repository);
}

Future<({Database? database, bool recovered})> _openRuleDatabase(
  String fileName,
) async {
  try {
    final db = await AppDatabase.open(fileName).timeout(_openBudget);
    return (
      database: db,
      recovered: RuleDatabaseRecovery.lastResult(fileName)?.recovered == true,
    );
  } on TimeoutException {
    debugPrint('rule database open timed out: $fileName; retrying fresh');
    RuntimeEvents.error('db', 'rule.open_timeout file=$fileName');
  }
  try {
    final db = await AppDatabase.open(
      fileName,
      singleInstance: false,
    ).timeout(_openBudget);
    return (database: db, recovered: true);
  } on TimeoutException {
    debugPrint('rule database fresh open timed out: $fileName');
    RuntimeEvents.error('db', 'rule.open_timeout_fresh file=$fileName');
    return (database: null, recovered: true);
  }
}

Future<void> loadInitialRulesPaged(
  RuleRepository? repository,
  void Function(RuleKind kind, List<MockRule> page) onPage, {
  int pageSize = RuleRepository.loadPageSize,
  Future<void> Function()? beforePage,
}) async {
  if (repository == null) return;
  try {
    await repository.loadAllPaged(
      onPage,
      pageSize: pageSize,
      beforePage: beforePage,
    );
  } on DatabaseException catch (error) {
    debugPrint('rule load failed: $error');
  }
}

Future<void> seedPresetWhitelistIfNeeded(
  RuleRepository repository,
  DatasetSettings settings, {
  required int versionCode,
  bool force = false,
}) async {
  final target = versionCode * 1000 + 2;
  if (!force &&
      settings.defaultWhitelistInitialized &&
      settings.defaultWhitelistSeededVersion == target) {
    return;
  }
  try {
    final content = await rootBundle.loadString('assets/https_passthrough.txt');
    final entries = parsePresetWhitelist(content);
    if (entries.isEmpty) {
      debugPrint('preset whitelist asset produced no entries');
      return;
    }
    await repository.resetPresetWhitelist(entries);
    settings.markDefaultWhitelistSeeded(versionCode);
  } on FlutterError catch (error) {
    debugPrint('preset whitelist asset missing: $error');
  } on DatabaseException catch (error) {
    debugPrint('preset whitelist seed failed: $error');
  }
}
