library;

import 'package:sqflite/sqflite.dart';

import 'package:diting_android/data/rust/rust_log_query_core.dart';

class AppTrafficDaily {
  const AppTrafficDaily({
    required this.date,
    required this.packageName,
    required this.appName,
    required this.txBytes,
    required this.rxBytes,
    required this.updatedAt,
  });

  factory AppTrafficDaily.fromParsed(Map<String, Object?> row) =>
      AppTrafficDaily(
        date: row['date'] as String? ?? '',
        packageName: row['packageName'] as String? ?? '',
        appName: row['appName'] as String? ?? '',
        txBytes: (row['txBytes'] as num?)?.toInt() ?? 0,
        rxBytes: (row['rxBytes'] as num?)?.toInt() ?? 0,
        updatedAt: (row['updatedAt'] as num?)?.toInt() ?? 0,
      );

  final String date;
  final String packageName;
  final String appName;
  final int txBytes;
  final int rxBytes;
  final int updatedAt;

  int get totalBytes => txBytes + rxBytes;

  double shareOf(int total) => total <= 0 ? 0 : totalBytes / total;

  Map<String, Object?> toKernel() => {
    'date': date,
    'packageName': packageName,
    'appName': appName,
    'txBytes': txBytes,
    'rxBytes': rxBytes,
    'updatedAt': updatedAt,
  };
}

class TrafficSeriesPoint {
  const TrafficSeriesPoint({
    required this.date,
    this.hour,
    required this.txBytes,
    required this.rxBytes,
  });

  factory TrafficSeriesPoint.fromParsed(Map<String, Object?> row) =>
      TrafficSeriesPoint(
        date: row['date'] as String? ?? '',
        hour: (row['hour'] as num?)?.toInt(),
        txBytes: (row['txBytes'] as num?)?.toInt() ?? 0,
        rxBytes: (row['rxBytes'] as num?)?.toInt() ?? 0,
      );

  final String date;
  final int? hour;
  final int txBytes;
  final int rxBytes;

  int get totalBytes => txBytes + rxBytes;
}

class AppTrafficRepository {
  AppTrafficRepository(this._db);

  final Database _db;

  Future<List<AppTrafficDaily>> _query(
    String name, [
    Map<String, Object?> params = const {},
  ]) async {
    final plan = RustLogQueryCore.instance.plan(name, params);
    final rows = await _db.rawQuery(plan.sql, plan.args);
    return [
      for (final row in RustLogQueryCore.instance.rows('traffic.row', rows))
        AppTrafficDaily.fromParsed(row),
    ];
  }

  Future<List<TrafficSeriesPoint>> _series(
    String name, [
    Map<String, Object?> params = const {},
  ]) async {
    final plan = RustLogQueryCore.instance.plan(name, params);
    final rows = await _db.rawQuery(plan.sql, plan.args);
    return [
      for (final row in RustLogQueryCore.instance.rows('traffic.series', rows))
        TrafficSeriesPoint.fromParsed(row),
    ];
  }

  Future<List<AppTrafficDaily>> byDate(String date) =>
      _query('traffic.byDate', {'date': date});

  Future<List<AppTrafficDaily>> dateRange(String startDate, String endDate) =>
      _query('traffic.dateRange', {'startDate': startDate, 'endDate': endDate});

  Future<List<AppTrafficDaily>> allHistory() => _query('traffic.all');

  Future<List<TrafficSeriesPoint>> hourlySeries(String date) =>
      _series('traffic.hours', {'date': date});

  Future<List<TrafficSeriesPoint>> dailySeries(
    String startDate,
    String endDate,
  ) => _series('traffic.days', {'startDate': startDate, 'endDate': endDate});

  Future<List<AppTrafficDaily>> today() => byDate(todayKey());

  static String dateKey(DateTime time) {
    String two(int value) => value.toString().padLeft(2, '0');
    return '${time.year}-${two(time.month)}-${two(time.day)}';
  }

  static String todayKey() => dateKey(DateTime.now());
}
