library;

import 'dart:io';
import 'dart:isolate';

import 'package:diting_android/data/rust/rust_rule_import_core.dart';
import 'package:diting_android/data/rust/rust_rule_store_core.dart';
import 'package:diting_android/data/db/subscription_models.dart';
import 'package:diting_android/data/rules/rule_import_client.dart';
import 'package:diting_android/data/rules/rule_import_exception.dart';
import 'package:diting_android/data/rules/rule_models.dart';
import 'package:diting_android/data/rules/rust_rule_core.dart';
import 'package:diting_android/ui/scroll_activity.dart';
import 'package:sqflite/sqflite.dart';

export 'package:diting_android/data/rules/rule_import_exception.dart';

class RuleImportSummary {
  const RuleImportSummary({
    this.blockCount = 0,
    this.allowCount = 0,
    this.rewriteCount = 0,
    this.urlBlockCount = 0,
    this.urlAllowCount = 0,
    this.cosmeticCount = 0,
    this.scriptletCount = 0,
    this.removeParamCount = 0,
    this.ipCount = 0,
    this.duplicateCount = 0,
    this.invalidCount = 0,
    this.unsupportedCount = 0,
    this.typeSkippedCount = 0,
    this.badfilteredCount = 0,
  });

  final int blockCount;
  final int allowCount;
  final int rewriteCount;
  final int urlBlockCount;
  final int urlAllowCount;
  final int cosmeticCount;
  final int scriptletCount;
  final int removeParamCount;
  final int ipCount;
  final int duplicateCount;
  final int invalidCount;
  final int unsupportedCount;
  final int typeSkippedCount;
  final int badfilteredCount;

  int get insertedCount =>
      blockCount +
      allowCount +
      rewriteCount +
      urlBlockCount +
      urlAllowCount +
      cosmeticCount +
      scriptletCount +
      removeParamCount +
      ipCount;

  int get notAppliedCount => unsupportedCount;

  bool get isEmpty => insertedCount == 0;

  RuleImportSummary merge(RuleImportSummary other) => RuleImportSummary(
    blockCount: blockCount + other.blockCount,
    allowCount: allowCount + other.allowCount,
    rewriteCount: rewriteCount + other.rewriteCount,
    urlBlockCount: urlBlockCount + other.urlBlockCount,
    urlAllowCount: urlAllowCount + other.urlAllowCount,
    cosmeticCount: cosmeticCount + other.cosmeticCount,
    scriptletCount: scriptletCount + other.scriptletCount,
    removeParamCount: removeParamCount + other.removeParamCount,
    ipCount: ipCount + other.ipCount,
    duplicateCount: duplicateCount + other.duplicateCount,
    invalidCount: invalidCount + other.invalidCount,
    unsupportedCount: unsupportedCount + other.unsupportedCount,
    typeSkippedCount: typeSkippedCount + other.typeSkippedCount,
    badfilteredCount: badfilteredCount + other.badfilteredCount,
  );
}

/// 订阅原文直通入库的结果。
class RuleDocumentImport {
  const RuleDocumentImport({
    required this.summary,
    required this.hash,
    required this.unchanged,
    required this.versionRules,
    required this.versionSkipped,
    this.deleted = false,
  });

  final RuleImportSummary summary;
  final String hash;
  final bool unchanged;

  /// 导入期间订阅被删除，规则已随事务回滚。
  final bool deleted;

  /// 用于版本快照的规范化规则行；超过上限时为空。
  final List<String> versionRules;
  final bool versionSkipped;
}

String subscriptionSourceTag(int subscriptionId) => 'sub_$subscriptionId';

/// 导入期间的暂存来源。引擎与规则列表都只认 `sub_*` / 自定义来源，
/// 因此暂存行在原子切换前不会生效。
String subscriptionStagingTag(int subscriptionId) =>
    'staging_sub_$subscriptionId';

class RuleImporter {
  RuleImporter(this._db, {this.chunkSize = ruleStreamChunkLines});

  static final int orphanPageSize = _orphanPageSize();

  static int _orphanPageSize() {
    final plan = RustRuleStoreCore.instance.plan({
      'op': 'removeSource',
      'source': '',
    });
    for (final orphan in plan['orphans'] as List? ?? const []) {
      if (orphan is! Map) continue;
      final args = orphan['selectArgs'];
      if (args is List && args.isNotEmpty && args.first is int) {
        return args.first as int;
      }
    }
    return 2000;
  }

  final Database _db;
  final int chunkSize;

  Future<RuleImportSummary> import(
    CategorizedRules parsed, {
    required String source,
    required bool enabled,
  }) async {
    final now = DateTime.now().millisecondsSinceEpoch;
    final counts = <String, int>{};

    // 每批规则一次 FFI 调用即可拿到全部 family 的 SQL 计划，
    // 避免按 family 反复序列化同一批规则。
    // 订阅不再区分收录类型，解析器识别出的所有 family 都入库。
    final body = <String, Object?>{
      'blockRules': [for (final rule in parsed.blockRules) _ruleJson(rule)],
      'allowRules': [for (final rule in parsed.allowRules) _ruleJson(rule)],
      'rewriteRules': [
        for (final rule in parsed.rewriteRules) _rewriteJson(rule),
      ],
      'urlBlockRules': [
        for (final rule in parsed.urlBlockRules)
          if (_keepUrlRule(rule)) _urlJson(rule),
      ],
      'urlAllowRules': [
        for (final rule in parsed.urlAllowRules)
          if (_keepUrlRule(rule)) _urlJson(rule),
      ],
      'cosmeticRules': [
        for (final rule in parsed.cosmeticRules) _cosmeticJson(rule),
      ],
      'scriptletRules': [
        for (final rule in parsed.scriptletRules) _scriptletJson(rule),
      ],
      'removeParamRules': [
        for (final rule in parsed.removeParamRules) _removeParamJson(rule),
      ],
      'ipRules': [for (final rule in parsed.ipRules) _ipJson(rule)],
    };

    // 分片导入仍会在主 isolate 上做 FFI 解析与写库，逐片让出给滑动帧。
    await ScrollActivityGate.whenIdleAsync();
    final plan = RustRuleStoreCore.instance.plan({
      'op': 'import',
      'source': source,
      'kind': subscriptionRuleKind,
      'enabled': enabled,
      'chunkSize': chunkSize,
      'nowMs': now,
      'parsed': body,
    });
    counts.addAll(await _runPlan(plan['batches'] as List? ?? const []));

    return RuleImportSummary(
      blockCount: counts['block'] ?? 0,
      allowCount: counts['allow'] ?? 0,
      rewriteCount: counts['rewrite'] ?? 0,
      urlBlockCount: counts['urlBlock'] ?? 0,
      urlAllowCount: counts['urlAllow'] ?? 0,
      cosmeticCount: counts['cosmetic'] ?? parsed.cosmeticRules.length,
      scriptletCount: counts['scriptlet'] ?? parsed.scriptletRules.length,
      removeParamCount: counts['removeParam'] ?? parsed.removeParamRules.length,
      ipCount: counts['ip'] ?? parsed.ipRules.length,
      duplicateCount: parsed.duplicateCount,
      invalidCount: parsed.invalidCount,
      unsupportedCount: parsed.unsupportedCount,
      badfilteredCount: parsed.badfilteredCount,
    );
  }

  /// 把订阅原文整个交给 Rust：解析、生成规则表语句、写入暂存并原子切换，
  /// 全部在同一个事务里完成。Dart 只负责调用与结果映射。
  ///
  /// Android 上写入在独立进程执行（Rust 的 bundled SQLite 与主进程的 Android
  /// SQLite 只有跨进程文件锁才能正确协调同一个 WAL 库）；其他平台与单元测试
  /// 仍走后台 isolate + FFI。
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
    final request = <String, Object?>{
      'dbPath': _db.path,
      'source': source,
      'staging': staging,
      'kind': subscriptionRuleKind,
      'enabled': enabled,
      'subscriptionId': subscriptionId,
      'chunkLines': ruleStreamChunkLines,
      'chunkSize': chunkSize,
      'nowMs': now,
      'knownHash': knownHash,
      'maxVersionRules': maxVersionRules,
    };
    final answer = Platform.isAndroid
        ? await RuleImportClient.instance.importDocument(request, document)
        : await Isolate.run(
            () => RustRuleImportCore.instance.run(
              Map<String, Object?>.of(request)..['text'] = document,
            ),
          );
    if (answer['error'] case final error?) {
      throw RuleImportException(error.toString());
    }
    final hash = answer['hash'] as String? ?? '';
    if (answer['deleted'] == true) {
      return RuleDocumentImport(
        summary: const RuleImportSummary(),
        hash: hash,
        unchanged: false,
        deleted: true,
        versionRules: const [],
        versionSkipped: false,
      );
    }
    if (answer['unchanged'] == true) {
      return RuleDocumentImport(
        summary: const RuleImportSummary(),
        hash: hash,
        unchanged: true,
        versionRules: const [],
        versionSkipped: false,
      );
    }
    int read(Map<String, Object?> values, String key) =>
        (values[key] as num?)?.toInt() ?? 0;
    final counts =
        (answer['counts'] as Map?)?.cast<String, Object?>() ?? const {};
    final parsed =
        (answer['parsed'] as Map?)?.cast<String, Object?>() ?? const {};
    return RuleDocumentImport(
      summary: RuleImportSummary(
        blockCount: read(counts, 'block'),
        allowCount: read(counts, 'allow'),
        rewriteCount: read(counts, 'rewrite'),
        urlBlockCount: read(counts, 'urlBlock'),
        urlAllowCount: read(counts, 'urlAllow'),
        cosmeticCount: read(counts, 'cosmetic'),
        scriptletCount: read(counts, 'scriptlet'),
        removeParamCount: read(counts, 'removeParam'),
        ipCount: read(counts, 'ip'),
        duplicateCount: read(parsed, 'duplicate'),
        invalidCount: read(parsed, 'invalid'),
        unsupportedCount: read(parsed, 'unsupported'),
        typeSkippedCount: read(parsed, 'typeSkipped'),
        badfilteredCount: read(parsed, 'badfiltered'),
      ),
      hash: hash,
      unchanged: false,
      versionRules: (answer['versionRules'] as List? ?? const [])
          .cast<String>(),
      versionSkipped: answer['versionSkipped'] == true,
    );
  }

  Future<void> removeRulesBySource(String source) async {
    final plan = RustRuleStoreCore.instance.plan({
      'op': 'removeSource',
      'source': source,
    });
    await _db.transaction((txn) async {
      for (final step in plan['steps'] as List? ?? const []) {
        if (step is! Map) continue;
        await txn.rawDelete('${step['sql']}', sqlArgs(step['args']));
      }
    });
    for (final orphan in plan['orphans'] as List? ?? const []) {
      if (orphan is Map) await _sweepOrphans(orphan);
    }
  }

  Future<void> setSourceEnabled(String source, bool enabled) async {
    final plan = RustRuleStoreCore.instance.plan({
      'op': 'setSourceEnabled',
      'source': source,
      'enabled': enabled,
    });
    await _db.transaction((txn) async {
      for (final step in plan['steps'] as List? ?? const []) {
        if (step is! Map) continue;
        await txn.rawUpdate('${step['sql']}', sqlArgs(step['args']));
      }
    });
  }

  /// 把暂存来源原子切换到正式来源：同一事务内删除旧关联、
  /// 复制暂存关联并清理暂存行，失败时旧规则原样保留。
  Future<void> commitStaging(
    String staging,
    String source, {
    required bool enabled,
  }) async {
    final plan = RustRuleStoreCore.instance.plan({
      'op': 'commitSource',
      'staging': staging,
      'source': source,
      'enabled': enabled,
    });
    await _db.transaction((txn) async {
      for (final step in plan['steps'] as List? ?? const []) {
        if (step is! Map) continue;
        final sql = '${step['sql']}';
        final args = sqlArgs(step['args']);
        if (sql.startsWith('INSERT')) {
          await txn.rawInsert(sql, args);
        } else if (sql.startsWith('UPDATE') || sql.startsWith('DELETE')) {
          await txn.rawUpdate(sql, args);
        } else {
          await txn.rawQuery(sql, args);
        }
      }
    });
    for (final orphan in plan['orphans'] as List? ?? const []) {
      if (orphan is Map) await _sweepOrphans(orphan);
    }
  }

  Future<void> _sweepOrphans(Map orphan) async {
    final selectSql = '${orphan['selectSql']}';
    final selectArgs = sqlArgs(orphan['selectArgs']);
    final deletePrefix = '${orphan['deletePrefix']}';
    while (true) {
      final removed = await _db.transaction<int>((txn) async {
        final rows = await txn.rawQuery(selectSql, selectArgs);
        if (rows.isEmpty) return 0;
        final ids = [for (final row in rows) row['id'] as int];
        final placeholders = List.filled(ids.length, '?').join(',');
        await txn.rawDelete('$deletePrefix$placeholders)', ids);
        return ids.length;
      });
      if (removed == 0) return;
      await Future<void>.delayed(Duration.zero);
    }
  }

  /// 一个解析分片的所有 family 在同一个事务内写入，减少提交次数；
  /// 任一 family 失败时整片回滚，不会留下半套规则。
  Future<Map<String, int>> _runPlan(List batches) async {
    final counts = <String, int>{};
    if (batches.isEmpty) return counts;
    await _db.transaction((txn) async {
      final batch = txn.batch();
      final counted = <(int, String)>[];
      var index = 0;
      for (final entry in batches) {
        if (entry is! Map) continue;
        final family = '${entry['family']}';
        for (final step in entry['steps'] as List? ?? const []) {
          if (step is! Map) continue;
          final sql = '${step['sql']}';
          final args = sqlArgs(step['args']);
          if (sql.startsWith('INSERT')) {
            batch.rawInsert(sql, args);
          } else if (sql.startsWith('UPDATE') || sql.startsWith('DELETE')) {
            batch.rawUpdate(sql, args);
          } else if (sql.startsWith('CREATE') ||
              sql.startsWith('DROP') ||
              sql.startsWith('ALTER') ||
              sql.startsWith('PRAGMA')) {
            batch.execute(sql, args);
          } else {
            batch.rawQuery(sql, args);
          }
          index++;
          if (step['changes'] == true) {
            batch.rawQuery('SELECT changes() AS c');
            counted.add((index, family));
            index++;
          }
        }
      }
      final results = await batch.commit(noResult: false);
      for (final (position, family) in counted) {
        final rows = results[position];
        if (rows is List && rows.isNotEmpty) {
          counts[family] =
              (counts[family] ?? 0) + ((rows.first as Map)['c'] as int? ?? 0);
        }
      }
    });
    return counts;
  }

  static Map<String, Object?> _rewriteJson(ParsedRewriteRule rule) => {
    'pattern': rule.pattern,
    'targetType': rule.targetType,
    'targetValue': rule.targetValue,
    'rawLine': rule.rawLine,
  };

  static bool _keepUrlRule(ParsedUrlRule rule) {
    final scope = rule.appScope;
    return scope == null || scope.trim().isEmpty;
  }

  static Map<String, Object?> _ruleJson(ParsedRule rule) => {
    'pattern': rule.pattern,
    'rawLine': rule.rawLine,
    'important': rule.important,
    'appScope': rule.appScope,
    'appInverted': rule.appInverted,
    'isWildcard': rule.isWildcard,
    'denyallow': rule.denyallow,
    'isRegex': rule.isRegex,
    'dnsType': rule.dnsType,
  };

  static Map<String, Object?> _urlJson(ParsedUrlRule rule) => {
    'pattern': rule.pattern,
    'rawLine': rule.rawLine,
    'isAllow': rule.isAllow,
    'appScope': rule.appScope,
  };

  static Map<String, Object?> _cosmeticJson(ParsedCosmeticRule rule) => {
    'domain': rule.domain,
    'selector': rule.selector,
    'rawLine': rule.rawLine,
    'isException': rule.isException,
  };

  static Map<String, Object?> _scriptletJson(ParsedScriptletRule rule) => {
    'domain': rule.domain,
    'name': rule.name,
    'argsJson': rule.argsJson,
    'rawLine': rule.rawLine,
    'isException': rule.isException,
  };

  static Map<String, Object?> _removeParamJson(ParsedRemoveParamRule rule) => {
    'pattern': rule.pattern,
    'param': rule.param,
    'rawLine': rule.rawLine,
  };

  static Map<String, Object?> _ipJson(ParsedIpRule rule) => {
    'cidr': rule.cidr,
    'rawLine': rule.rawLine,
    'isAllow': rule.isAllow,
  };
}
