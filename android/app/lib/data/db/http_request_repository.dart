library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:sqflite/sqflite.dart';

import 'package:diting_android/data/rust/rust_log_query_core.dart';

enum RequestStatus {
  all,
  passed,
  rewritten,
  blocked,
  error,
  bypassed;

  String label(AppL10n l10n) => switch (this) {
    RequestStatus.all => l10n.obsStatusAll,
    RequestStatus.passed => l10n.obsStatusPassed,
    RequestStatus.rewritten => l10n.obsStatusRewritten,
    RequestStatus.blocked => l10n.obsStatusBlocked,
    RequestStatus.error => l10n.obsStatusError,
    RequestStatus.bypassed => l10n.obsStatusBypassed,
  };

  String explanation(AppL10n l10n) => switch (this) {
    RequestStatus.all => l10n.obsStatusAllExplanation,
    RequestStatus.passed => l10n.obsStatusPassedExplanation,
    RequestStatus.rewritten => l10n.obsStatusRewrittenExplanation,
    RequestStatus.blocked => l10n.obsStatusBlockedExplanation,
    RequestStatus.error => l10n.obsStatusErrorExplanation,
    RequestStatus.bypassed => l10n.obsStatusBypassedExplanation,
  };

  String get token => switch (this) {
    RequestStatus.all => 'all',
    RequestStatus.passed => 'passed',
    RequestStatus.rewritten => 'rewritten',
    RequestStatus.blocked => 'blocked',
    RequestStatus.error => 'error',
    RequestStatus.bypassed => 'bypassed',
  };
}

enum RequestSource {
  all,
  dns,
  https;

  String label(AppL10n l10n) => switch (this) {
    RequestSource.all => l10n.obsSourceAll,
    RequestSource.dns => l10n.obsSourceDns,
    RequestSource.https => l10n.obsSourceHttps,
  };
}

class HttpRequestRecord {
  const HttpRequestRecord({
    required this.id,
    required this.timestamp,
    required this.packageName,
    required this.protocol,
    required this.outcome,
    this.authority,
    this.matchedRule,
    this.blockSubscriptionId,
    this.statusToken,
  });

  factory HttpRequestRecord.fromParsed(Map<String, Object?> row) =>
      HttpRequestRecord(
        id: (row['id'] as num?)?.toInt() ?? 0,
        timestamp: (row['timestamp'] as num?)?.toInt() ?? 0,
        packageName: row['packageName'] as String? ?? '',
        protocol: row['protocol'] as String? ?? '',
        outcome: row['outcome'] as String? ?? '',
        authority: row['authority'] as String?,
        matchedRule: row['matchedRule'] as String?,
        blockSubscriptionId: (row['blockSubscriptionId'] as num?)?.toInt(),
        statusToken: row['status'] as String?,
      );

  final int id;
  final int timestamp;
  final String packageName;

  final String? authority;

  final String protocol;

  final String outcome;
  final String? matchedRule;
  final int? blockSubscriptionId;

  final String? statusToken;

  RequestStatus get status => statusToken == null
      ? statusOfOutcome(outcome)
      : _statusOfToken(statusToken!);

  Map<String, Object?> toKernelRow() => {
    'id': id,
    'timestamp': timestamp,
    'packageName': packageName,
    'protocol': protocol,
    'outcome': outcome,
    'authority': authority,
    'matchedRule': matchedRule,
    'blockSubscriptionId': blockSubscriptionId,
  };
}

RequestStatus _statusOfToken(String token) => switch (token) {
  'passed' => RequestStatus.passed,
  'rewritten' => RequestStatus.rewritten,
  'blocked' => RequestStatus.blocked,
  'bypassed' => RequestStatus.bypassed,
  _ => RequestStatus.error,
};

RequestStatus statusOfOutcome(String outcome) => _statusOfToken(
  RustLogQueryCore.instance.classify('httpRequestStatus', {
            'outcome': outcome,
          })['status']
          as String? ??
      'error',
);

class HttpRequestDailyStats {
  const HttpRequestDailyStats({required this.total, required this.byOutcome});

  factory HttpRequestDailyStats.fromParsed(Map<String, Object?> row) =>
      HttpRequestDailyStats(
        total: (row['total'] as num?)?.toInt() ?? 0,
        byOutcome: {
          for (final entry
              in (row['byOutcome'] as Map?)?.entries ?? const <MapEntry>[])
            entry.key as String: (entry.value as num?)?.toInt() ?? 0,
        },
      );

  const HttpRequestDailyStats.empty() : total = 0, byOutcome = const {};

  final int total;

  final Map<String, int> byOutcome;

  Map<String, Object?> toKernel() => {'total': total, 'byOutcome': byOutcome};
}

class HttpRequestRepository {
  HttpRequestRepository(this._db);

  final Database _db;

  static const _searchWindowMs = 7 * 24 * 60 * 60 * 1000;

  Future<List<HttpRequestRecord>> recent({
    int limit = 200,
    RequestStatus status = RequestStatus.all,
    String query = '',
    String? packageName,
    int? before,
  }) async {
    final searching = query.trim().isNotEmpty || status != RequestStatus.all;
    if (!searching) {
      return _recent(
        limit: limit,
        status: status,
        query: query,
        packageName: packageName,
        before: before,
      );
    }
    final anchor = before ?? DateTime.now().millisecondsSinceEpoch;
    final windowStart = anchor - _searchWindowMs;
    final first = await _recent(
      limit: limit,
      status: status,
      query: query,
      packageName: packageName,
      before: before,
      since: windowStart,
    );
    if (first.length >= limit || windowStart <= 0) return first;
    final remaining = limit - first.length;
    if (remaining <= 0) return first;
    final older = await _recent(
      limit: remaining,
      status: status,
      query: query,
      packageName: packageName,
      before: windowStart - 1,
    );
    return [...first, ...older];
  }

  Future<List<HttpRequestRecord>> _recent({
    required int limit,
    required RequestStatus status,
    required String query,
    String? packageName,
    int? before,
    int? since,
  }) async {
    final plan = RustLogQueryCore.instance.plan('http.query.recent', {
      'limit': limit,
      'status': status.token,
      'query': query,
      'packageName': ?packageName,
      'before': ?before,
      'since': ?since,
    });
    final rows = await _db.rawQuery(plan.sql, plan.args);
    return [
      for (final row in RustLogQueryCore.instance.rows('http.row', rows))
        HttpRequestRecord.fromParsed(row),
    ];
  }

  Future<HttpRequestDailyStats> dailyStats({DateTime? since}) async {
    final start = (since ?? _startOfToday()).millisecondsSinceEpoch;
    final plan = RustLogQueryCore.instance.plan('http.daily', {'since': start});
    final rows = await _db.rawQuery(plan.sql, plan.args);
    final parsed = RustLogQueryCore.instance.rows('http.daily', rows);
    return parsed.isEmpty
        ? const HttpRequestDailyStats.empty()
        : HttpRequestDailyStats.fromParsed(parsed.first);
  }

  Future<Map<String, int>> countByPackage() async {
    final plan = RustLogQueryCore.instance.plan('http.query.countByPackage');
    final rows = await _db.rawQuery(plan.sql, plan.args);
    return {
      for (final row in RustLogQueryCore.instance.rows('packageCount', rows))
        row['packageName'] as String: (row['count'] as num?)?.toInt() ?? 0,
    };
  }

  Future<List<HttpRequestRecord>> export({
    int limit = 1000,
    RequestStatus status = RequestStatus.all,
    int? since,
    int? until,
    Set<String> packages = const {},
  }) async {
    final plan = RustLogQueryCore.instance.plan('http.query.export', {
      'limit': limit,
      'status': status.token,
      'since': ?since,
      'until': ?until,
      if (packages.isNotEmpty) 'packages': packages.toList(),
    });
    final rows = await _db.rawQuery(plan.sql, plan.args);
    return [
      for (final row in RustLogQueryCore.instance.rows('http.row', rows))
        HttpRequestRecord.fromParsed(row),
    ];
  }

  Future<int> clearAll() => _db.delete('http_request_log');

  static DateTime _startOfToday() {
    final now = DateTime.now();
    return DateTime(now.year, now.month, now.day);
  }
}
