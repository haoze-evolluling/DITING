library;

import 'package:diting_android/data/db/app_traffic_repository.dart';
import 'package:diting_android/state/log_providers.dart';
import 'package:diting_android/state/traffic_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

enum TrafficPeriod { day, week, month }

/// A day, week or month of history, counted back from the current period.
class TrafficRange {
  const TrafficRange._(this.period, this.offset, this.first, this.last);

  factory TrafficRange.of(TrafficPeriod period, int offset, DateTime today) {
    final (year, month, day) = (today.year, today.month, today.day);
    final (first, last) = switch (period) {
      TrafficPeriod.day => (
        DateTime(year, month, day - offset),
        DateTime(year, month, day - offset),
      ),
      TrafficPeriod.week => (
        DateTime(year, month, day - today.weekday + 1 - 7 * offset),
        DateTime(year, month, day - today.weekday + 7 - 7 * offset),
      ),
      TrafficPeriod.month => (
        DateTime(year, month - offset),
        DateTime(year, month - offset + 1, 0),
      ),
    };
    return TrafficRange._(period, offset, first, last);
  }

  final TrafficPeriod period;
  final int offset;
  final DateTime first;
  final DateTime last;

  int get barCount => switch (period) {
    TrafficPeriod.day => 24,
    TrafficPeriod.week => 7,
    TrafficPeriod.month => last.day,
  };

  DateTime dateOfBar(int index) => period == TrafficPeriod.day
      ? first
      : DateTime(first.year, first.month, first.day + index);

  String get startDate => AppTrafficRepository.dateKey(first);
  String get endDate => AppTrafficRepository.dateKey(last);

  @override
  bool operator ==(Object other) =>
      other is TrafficRange &&
      other.period == period &&
      other.offset == offset &&
      other.first == first;

  @override
  int get hashCode => Object.hash(period, offset, first);
}

class TrafficViewState {
  const TrafficViewState({
    this.period = TrafficPeriod.day,
    this.offset = 0,
    this.selected,
  });

  final TrafficPeriod period;
  final int offset;
  final int? selected;

  @override
  bool operator ==(Object other) =>
      other is TrafficViewState &&
      other.period == period &&
      other.offset == offset &&
      other.selected == selected;

  @override
  int get hashCode => Object.hash(period, offset, selected);
}

class TrafficViewNotifier extends Notifier<TrafficViewState> {
  @override
  TrafficViewState build() => const TrafficViewState();

  void selectPeriod(TrafficPeriod period) {
    if (state.period == period) return;
    state = TrafficViewState(period: period);
  }

  void showOlder() {
    state = TrafficViewState(period: state.period, offset: state.offset + 1);
  }

  void showNewer() {
    if (state.offset == 0) return;
    state = TrafficViewState(period: state.period, offset: state.offset - 1);
  }

  void selectBar(int? index) {
    final selected = state.selected == index ? null : index;
    state = TrafficViewState(
      period: state.period,
      offset: state.offset,
      selected: selected,
    );
  }
}

final trafficViewProvider =
    NotifierProvider<TrafficViewNotifier, TrafficViewState>(
      TrafficViewNotifier.new,
    );

final trafficRangeProvider = Provider<TrafficRange>((ref) {
  final state = ref.watch(trafficViewProvider);
  return TrafficRange.of(state.period, state.offset, DateTime.now());
});

class TrafficPoint {
  const TrafficPoint({
    required this.date,
    this.hour,
    required this.up,
    required this.down,
  });

  final String date;
  final int? hour;
  final int up;
  final int down;

  int get total => up + down;

  int get downPercent => total == 0 ? 0 : (down * 200 + total) ~/ (total * 2);
}

class TrafficViewData {
  const TrafficViewData({
    required this.range,
    required this.points,
    required this.ranking,
    required this.selected,
    required this.scopeStart,
    required this.scopeEnd,
    required this.hourlyMissing,
  });

  final TrafficRange range;
  final List<TrafficPoint> points;
  final TrafficSnapshot ranking;

  /// The bar the figures and split are read from, when one is selected.
  final int? selected;

  /// The dates the app ranking covers; a selected day narrows it to that day.
  final DateTime scopeStart;
  final DateTime scopeEnd;

  /// A day stored before hourly buckets existed has only its daily total.
  final bool hourlyMissing;

  /// The scope's figures, from the daily table. A day's hourly buckets can be
  /// shorter than its day total on the day the hourly table was added.
  TrafficPoint get total => TrafficPoint(
    date: range.startDate,
    up: ranking.txBytes,
    down: ranking.rxBytes,
  );

  TrafficPoint get shown {
    final selected = this.selected;
    if (selected == null || selected < 0 || selected >= points.length) {
      return total;
    }
    return points[selected];
  }

  bool get scopeIsDay =>
      scopeStart.year == scopeEnd.year &&
      scopeStart.month == scopeEnd.month &&
      scopeStart.day == scopeEnd.day;
}

Future<List<TrafficPoint>> _pointsOf(
  AppTrafficRepository? repository,
  TrafficRange range,
) async {
  if (range.period == TrafficPeriod.day) {
    final stored = repository == null
        ? const <TrafficSeriesPoint>[]
        : await repository.hourlySeries(range.startDate);
    final byHour = <int, TrafficSeriesPoint>{
      for (final point in stored)
        if (point.hour != null) point.hour!: point,
    };
    return [
      for (var hour = 0; hour < range.barCount; hour++)
        TrafficPoint(
          date: range.startDate,
          hour: hour,
          up: byHour[hour]?.txBytes ?? 0,
          down: byHour[hour]?.rxBytes ?? 0,
        ),
    ];
  }
  final stored = repository == null
      ? const <TrafficSeriesPoint>[]
      : await repository.dailySeries(range.startDate, range.endDate);
  final byDate = <String, TrafficSeriesPoint>{
    for (final point in stored) point.date: point,
  };
  return [
    for (var index = 0; index < range.barCount; index++)
      _dayPoint(range, byDate, index),
  ];
}

TrafficPoint _dayPoint(
  TrafficRange range,
  Map<String, TrafficSeriesPoint> byDate,
  int index,
) {
  final date = AppTrafficRepository.dateKey(range.dateOfBar(index));
  final point = byDate[date];
  return TrafficPoint(
    date: date,
    up: point?.txBytes ?? 0,
    down: point?.rxBytes ?? 0,
  );
}

final trafficViewDataProvider = FutureProvider<TrafficViewData>((ref) async {
  ref.watch(logDataRevisionProvider(LogDataScope.trafficView));
  final state = ref.watch(trafficViewProvider);
  final range = ref.watch(trafficRangeProvider);
  final selected =
      state.selected != null &&
          state.selected! >= 0 &&
          state.selected! < range.barCount
      ? state.selected
      : null;
  final day = state.period == TrafficPeriod.day || selected == null
      ? null
      : range.dateOfBar(selected);
  final scopeStart = day ?? range.first;
  final scopeEnd = day ?? range.last;
  final repository = await ref.watch(appTrafficRepositoryProvider.future);
  final points = await _pointsOf(repository, range);
  final rows = repository == null
      ? const <AppTrafficDaily>[]
      : day == null
      ? await repository.dateRange(range.startDate, range.endDate)
      : await repository.byDate(AppTrafficRepository.dateKey(day));
  return TrafficViewData(
    range: range,
    points: points,
    ranking: TrafficSnapshot(
      rows: rows,
      startDate: AppTrafficRepository.dateKey(scopeStart),
      endDate: AppTrafficRepository.dateKey(scopeEnd),
    ),
    selected: selected,
    scopeStart: scopeStart,
    scopeEnd: scopeEnd,
    hourlyMissing:
        range.period == TrafficPeriod.day &&
        rows.isNotEmpty &&
        points.every((point) => point.total == 0),
  );
}, isAutoDispose: true);
