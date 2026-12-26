library;

import 'dart:async';
import 'dart:math' as math;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/db/app_traffic_repository.dart';
import 'package:diting_android/data/errors/error_presenter.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/tab_pages_bridge.dart';
import 'package:diting_android/pages/observability/observability_common.dart';
import 'package:diting_android/state/log_providers.dart';
import 'package:diting_android/state/traffic_providers.dart';
import 'package:diting_android/state/traffic_view_providers.dart';
import 'package:diting_android/widgets/dashboard/dashboard_format.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:intl/intl.dart' show DateFormat;

String _localeOf(BuildContext context) =>
    Localizations.localeOf(context).toString();

String _dayLabel(BuildContext context, DateTime date) {
  final locale = _localeOf(context);
  return '${DateFormat.MMMd(locale).format(date)} '
      '${DateFormat.E(locale).format(date)}';
}

String _monthLabel(BuildContext context, DateTime date) =>
    DateFormat.yMMM(_localeOf(context)).format(date);

String _rangeTitle(BuildContext context, TrafficRange range) {
  final l10n = context.l10n;
  return switch ((range.period, range.offset)) {
    (TrafficPeriod.day, 0) => l10n.trafficPeriodToday,
    (TrafficPeriod.day, 1) => l10n.trafficPeriodYesterday,
    (TrafficPeriod.week, 0) => l10n.trafficPeriodThisWeek,
    (TrafficPeriod.week, 1) => l10n.trafficPeriodLastWeek,
    (TrafficPeriod.month, 0) => l10n.trafficPeriodThisMonth,
    (TrafficPeriod.month, 1) => l10n.trafficPeriodLastMonth,
    (TrafficPeriod.day, _) => l10n.trafficPeriodDaysAgo(range.offset),
    (TrafficPeriod.week, _) => l10n.trafficPeriodWeeksAgo(range.offset),
    (TrafficPeriod.month, _) => l10n.trafficPeriodMonthsAgo(range.offset),
  };
}

String _rangeSubtitle(BuildContext context, TrafficRange range) {
  return switch (range.period) {
    TrafficPeriod.day => _dayLabel(context, range.first),
    TrafficPeriod.week =>
      '${DateFormat.MMMd(_localeOf(context)).format(range.first)} – '
          '${DateFormat.MMMd(_localeOf(context)).format(range.last)}',
    TrafficPeriod.month => _monthLabel(context, range.first),
  };
}

String _barTitle(BuildContext context, TrafficRange range, int index) {
  if (range.period == TrafficPeriod.day) {
    return context.l10n.trafficHourRange(index, index + 1);
  }
  return _dayLabel(context, range.dateOfBar(index));
}

String _axisLabel(BuildContext context, TrafficRange range, int index) {
  return switch (range.period) {
    TrafficPeriod.day => index % 6 == 0 ? '$index' : '',
    TrafficPeriod.week =>
      AppTrafficRepository.dateKey(range.dateOfBar(index)) ==
              AppTrafficRepository.todayKey()
          ? context.l10n.trafficPeriodToday
          : DateFormat.E(_localeOf(context)).format(range.dateOfBar(index)),
    TrafficPeriod.month => index % 7 == 0 ? '${index + 1}' : '',
  };
}

const _knownSystemPrefixes = <String>[
  'android',
  'com.android.',
  'android.uid.',
  'com.google.android.gms',
  'com.google.android.gsf',
  'com.google.android.ext.services',
  'com.google.android.networkstack',
  'com.google.android.providers.media.module',
  'com.miui.',
  'com.xiaomi.',
  'com.huawei.',
  'com.hihonor.',
  'com.coloros.',
  'com.heytap.',
  'com.oplus.',
  'com.vivo.',
  'com.bbk.',
  'com.samsung.',
  'com.sec.',
  'com.lenovo.',
  'com.motorola.',
  'com.meizu.',
  'com.qualcomm.',
  'com.qti.',
  'com.mediatek.',
];

bool isKnownSystemPackagePrefix(String packageName) {
  if (packageName.trim().isEmpty) return false;
  for (final prefix in _knownSystemPrefixes) {
    if (packageName.startsWith(prefix)) return true;
  }
  return false;
}

List<AppTrafficDaily> _ranked(
  List<AppTrafficDaily> rows,
  TrafficSort sort,
  String search, {
  bool hideSystemApps = false,
}) {
  final query = search.toLowerCase();
  final filtered = <AppTrafficDaily>[
    for (final row in rows)
      if (!(hideSystemApps && isKnownSystemPackagePrefix(row.packageName)) &&
          (query.isEmpty ||
              row.appName.toLowerCase().contains(query) ||
              row.packageName.toLowerCase().contains(query)))
        row,
  ];
  filtered.sort((a, b) {
    final result = switch (sort) {
      TrafficSort.total => a.totalBytes.compareTo(b.totalBytes),
      TrafficSort.download => a.rxBytes.compareTo(b.rxBytes),
      TrafficSort.upload => a.txBytes.compareTo(b.txBytes),
    };
    return -result;
  });
  return filtered;
}

String _updatedAtLabel(int millis) {
  final time = DateTime.fromMillisecondsSinceEpoch(millis);
  String two(int value) => value.toString().padLeft(2, '0');
  return '${time.year}-${two(time.month)}-${two(time.day)} '
      '${two(time.hour)}:${two(time.minute)}';
}

Map<String, Object?> _rowPayload(AppTrafficDaily row, int total) {
  final share = row.shareOf(total);
  return {
    'packageName': row.packageName,
    'name': row.appName.isEmpty ? row.packageName : row.appName,
    'totalText': obsFormatBytes(row.totalBytes),
    'share': share,
    'detailPackage': row.packageName,
    'detailAppName': row.appName,
    'detailDown': obsFormatBytes(row.rxBytes),
    'detailUp': obsFormatBytes(row.txBytes),
    'detailTotal': obsFormatBytes(row.totalBytes),
    'detailShare': '${(share * 100).toStringAsFixed(1)} %',
    'detailStartDate': row.date.isEmpty ? '—' : row.date,
    'hasUpdatedAt': row.updatedAt > 0,
    'detailUpdatedAt': row.updatedAt > 0 ? _updatedAtLabel(row.updatedAt) : '',
  };
}

Map<String, Object?> _strings(BuildContext context) {
  final l10n = context.l10n;
  return {
    'trafficPeriodDay': l10n.trafficPeriodDay,
    'trafficPeriodWeek': l10n.trafficPeriodWeek,
    'trafficPeriodMonth': l10n.trafficPeriodMonth,
    'trafficAppsSection': l10n.trafficAppsSection,
    'trafficAllApps': l10n.trafficAllApps,
    'trafficHideSystemApps': l10n.trafficHideSystemApps,
    'trafficNoData': l10n.trafficNoData,
    'trafficNoMatchingApps': l10n.trafficNoMatchingApps,
    'trafficLoading': l10n.trafficLoading,
    'trafficLoadFailed': l10n.trafficLoadFailed,
    'trafficPreviousPeriod': l10n.trafficPreviousPeriod,
    'trafficNextPeriod': l10n.trafficNextPeriod,
    'trafficNoHourlyData': l10n.trafficNoHourlyData,
    'speedDownload': l10n.speedDownload,
    'speedUpload': l10n.speedUpload,
    'trafficSortTotal': l10n.trafficSortTotal,
    'trafficSortDownload': l10n.trafficSortDownload,
    'trafficSortUpload': l10n.trafficSortUpload,
    'trafficSearchPlaceholder': l10n.trafficSearchPlaceholder,
    'trafficPackageName': l10n.trafficPackageName,
    'trafficAppName': l10n.trafficAppName,
    'trafficDown': l10n.trafficDown,
    'trafficUp': l10n.trafficUp,
    'trafficTotal': l10n.trafficTotal,
    'trafficShare': l10n.trafficShare,
    'trafficStartDate': l10n.trafficStartDate,
    'trafficLastUpdate': l10n.trafficLastUpdate,
    'trafficAllHistory': l10n.trafficAllHistory,
    'trafficRangeAllHistory': l10n.trafficRangeAllHistory,
    'trafficTotalStatisticsTitle': l10n.trafficTotalStatisticsTitle,
    'trafficAllAppsTitle': l10n.trafficAllApps,
    'trafficTitle': l10n.trafficTitle,
    'noticeInfo': l10n.errorSeverityInfo,
    'noticeSuccess': l10n.commonSuccess,
    'noticeWarning': l10n.errorSeverityWarning,
    'noticeError': l10n.errorSeverityError,
    'gotIt': l10n.commonGotIt,
  };
}

Map<String, Object?> _summaryPayload(
  BuildContext context,
  TrafficViewData data,
) {
  final l10n = context.l10n;
  final selected = data.selected;
  final point = data.shown;
  final peak = data.points.fold<int>(
    0,
    (value, item) => math.max(value, item.total),
  );
  final full = obsFormatBytes(point.total);
  final at = full.lastIndexOf(' ');
  final value = at < 0 ? full : full.substring(0, at);
  final unit = at < 0 ? '' : full.substring(at + 1);
  final title = selected == null
      ? _rangeTitle(context, data.range)
      : _barTitle(context, data.range, selected);
  final subtitle = selected == null
      ? _rangeSubtitle(context, data.range)
      : _rangeTitle(context, data.range);
  return {
    'title': title,
    'subtitle': subtitle,
    'hasNewer': data.range.offset > 0,
    'value': value,
    'unit': unit,
    'downText': obsFormatBytes(point.down),
    'upText': obsFormatBytes(point.up),
    'percent': point.downPercent,
    'percentLabel': l10n.trafficDownShare('${point.downPercent}%'),
    'downLabel': l10n.speedDownload,
    'upLabel': l10n.speedUpload,
    'peakText': dashboardTraffic(peak),
    'points': [
      for (final (index, item) in data.points.indexed)
        {
          'up': item.up,
          'down': item.down,
          'total': item.total,
          'axis': _axisLabel(context, data.range, index),
          'label':
              '${_barTitle(context, data.range, index)}, '
              '${dashboardTraffic(item.total)}',
        },
    ],
    'selected': data.selected,
    'hourlyMissing': data.hourlyMissing,
    'period': data.range.period.name,
  };
}

Future<Map<String, Object?>> trafficPayload(
  BuildContext context,
  ProviderContainer container, {
  required String screen,
  bool standalone = false,
}) async {
  await initializeDateFormatting();
  final l10n = context.l10n;
  final hideSystemApps = container.read(trafficHideSystemAppsProvider);
  final base = <String, Object?>{
    ...composePageChromePayload(context, container),
    ...tabDockPayload(container, context.l10n, 'traffic'),
    'screen': screen,
    'standalone': standalone,
    'showBack': standalone,
    'hideSystemApps': hideSystemApps,
    'strings': _strings(context),
  };
  if (screen == 'total') {
    try {
      final snapshot = await container.read(
        trafficSnapshotOfProvider(TrafficWindow.all).future,
      );
      final rows = _ranked(
        snapshot.rows,
        TrafficSort.total,
        '',
        hideSystemApps: hideSystemApps,
      );
      final total = snapshot.totalBytes;
      final hiddenCount = hideSystemApps
          ? snapshot.rows
                .where((row) => isKnownSystemPackagePrefix(row.packageName))
                .length
          : 0;
      final full = obsFormatBytes(snapshot.totalBytes);
      final at = full.lastIndexOf(' ');
      final value = at < 0 ? full : full.substring(0, at);
      final unit = at < 0 ? '' : full.substring(at + 1);
      return {
        ...base,
        'title': l10n.trafficTotalStatisticsTitle,
        'error': null,
        'hasData': true,
        'total': {
          'appCountText': l10n.trafficAppCountValue(snapshot.rows.length),
          'value': value,
          'unit': unit,
          'downText': obsFormatBytes(snapshot.rxBytes),
          'upText': obsFormatBytes(snapshot.txBytes),
          'downLabel': l10n.speedDownload,
          'upLabel': l10n.speedUpload,
        },
        'rows': [for (final row in rows) _rowPayload(row, total)],
        'emptyLabel': hiddenCount > 0
            ? l10n.trafficNoMatchingApps
            : l10n.trafficNoData,
        'emptyDescription': hiddenCount > 0
            ? l10n.trafficHiddenCount(hiddenCount)
            : l10n.trafficNoRecordsPeriod(l10n.trafficAllHistory),
        'footer': l10n.trafficTotalApps(rows.length, obsFormatBytes(total)),
      };
    } catch (error) {
      return {
        ...base,
        'title': l10n.trafficTotalStatisticsTitle,
        'hasData': false,
        'error': presentAppError(error, domain: 'DB', source: 'traffic'),
      };
    }
  }
  if (screen == 'all') {
    try {
      final data = await container.read(trafficViewDataProvider.future);
      final search = container.read(trafficSearchProvider);
      final sort = container.read(trafficSortProvider);
      final rows = _ranked(
        data.ranking.rows,
        sort,
        search,
        hideSystemApps: hideSystemApps,
      );
      final total = data.ranking.totalBytes;
      final hiddenCount = hideSystemApps
          ? data.ranking.rows
                .where((row) => isKnownSystemPackagePrefix(row.packageName))
                .length
          : 0;
      return {
        ...base,
        'title': l10n.trafficAllApps,
        'error': null,
        'hasData': true,
        'search': search,
        'sort': sort.name,
        'rows': [for (final row in rows) _rowPayload(row, total)],
        'emptyLabel': search.isEmpty && hiddenCount == 0
            ? l10n.trafficNoData
            : l10n.trafficNoMatchingApps,
        'emptyDescription': search.isNotEmpty
            ? l10n.trafficSearchEmpty(search)
            : hiddenCount > 0
            ? l10n.trafficHiddenCount(hiddenCount)
            : l10n.trafficNoRecordsPeriod(_rangeTitle(context, data.range)),
        'footer': l10n.trafficTotalApps(rows.length, obsFormatBytes(total)),
      };
    } catch (error) {
      return {
        ...base,
        'title': l10n.trafficAllApps,
        'hasData': false,
        'error': presentAppError(error, domain: 'DB', source: 'traffic'),
      };
    }
  }
  try {
    final data = await container.read(trafficViewDataProvider.future);
    final state = container.read(trafficViewProvider);
    final ranked = _ranked(
      data.ranking.rows,
      TrafficSort.total,
      '',
      hideSystemApps: hideSystemApps,
    );
    final top = ranked.take(5).toList();
    final total = data.ranking.totalBytes;
    final hiddenCount = hideSystemApps
        ? data.ranking.rows
              .where((row) => isKnownSystemPackagePrefix(row.packageName))
              .length
        : 0;
    return {
      ...base,
      'title': l10n.trafficTitle,
      'error': null,
      'hasData': true,
      'period': state.period.name,
      'periods': [
        {'id': TrafficPeriod.day.name, 'label': l10n.trafficPeriodDay},
        {'id': TrafficPeriod.week.name, 'label': l10n.trafficPeriodWeek},
        {'id': TrafficPeriod.month.name, 'label': l10n.trafficPeriodMonth},
      ],
      'summary': _summaryPayload(context, data),
      'rows': [for (final row in top) _rowPayload(row, total)],
      'allCount': data.ranking.rows.length,
      'emptyLabel': hiddenCount > 0
          ? l10n.trafficNoMatchingApps
          : l10n.trafficNoData,
      'emptyDescription': hiddenCount > 0
          ? l10n.trafficHiddenCount(hiddenCount)
          : l10n.trafficNoRecordsPeriod(_rangeTitle(context, data.range)),
    };
  } catch (error) {
    return {
      ...base,
      'title': l10n.trafficTitle,
      'hasData': false,
      'error': presentAppError(error, domain: 'DB', source: 'traffic'),
    };
  }
}

Future<Map<String, Object?>> handleTrafficAction(
  BuildContext context,
  ProviderContainer container,
  String screen,
  String action,
  Map<String, Object?> args,
) async {
  switch (action) {
    case 'selectPeriod':
      final period = TrafficPeriod.values
          .where((item) => item.name == args['period'])
          .firstOrNull;
      if (period != null) {
        container.read(trafficViewProvider.notifier).selectPeriod(period);
      }
      return const {'ok': true};
    case 'showOlder':
      container.read(trafficViewProvider.notifier).showOlder();
      return const {'ok': true};
    case 'showNewer':
      container.read(trafficViewProvider.notifier).showNewer();
      return const {'ok': true};
    case 'selectBar':
      final index = (args['index'] as num?)?.toInt();
      container.read(trafficViewProvider.notifier).selectBar(index);
      return const {'ok': true};
    case 'setQuery':
      container
          .read(trafficSearchProvider.notifier)
          .setQuery((args['value'] as String? ?? '').trim());
      return const {'ok': true};
    case 'setSort':
      final sort = TrafficSort.values
          .where((item) => item.name == args['value'])
          .firstOrNull;
      if (sort != null) container.read(trafficSortProvider.notifier).select(sort);
      return const {'ok': true};
    case 'setHideSystem':
      final value = args['value'] == true;
      container.read(trafficHideSystemAppsProvider.notifier).setValue(value);
      return const {'ok': true};
    case 'refresh':
      container.read(dnsLogRevisionProvider.notifier).bump();
      container.invalidate(trafficViewDataProvider);
      container.invalidate(trafficSnapshotOfProvider(TrafficWindow.all));
      return const {'ok': true};
    default:
      return const {'ok': false};
  }
}
