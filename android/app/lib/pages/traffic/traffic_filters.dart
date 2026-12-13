part of 'traffic_page.dart';

extension TrafficPeriodL10n on TrafficPeriod {
  String label(AppL10n l10n) => switch (this) {
    TrafficPeriod.day => l10n.trafficPeriodDay,
    TrafficPeriod.week => l10n.trafficPeriodWeek,
    TrafficPeriod.month => l10n.trafficPeriodMonth,
  };
}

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

String _scopeNote(BuildContext context, TrafficViewData data) {
  final selected = data.selected;
  if (selected != null && !data.scopeIsDay) {
    return context.l10n.trafficSelectedDayNote(
      _dayLabel(context, data.range.dateOfBar(selected)),
    );
  }
  return context.l10n.trafficShareWindow(
    _rangeTitle(context, data.range),
    _rangeSubtitle(context, data.range),
  );
}

class _SortOption {
  const _SortOption(this.label, this.sort);

  final String label;
  final TrafficSort sort;
}

List<_SortOption> _sortOptions(AppL10n l10n) => [
  _SortOption(l10n.trafficSortTotal, TrafficSort.total),
  _SortOption(l10n.trafficSortDownload, TrafficSort.download),
  _SortOption(l10n.trafficSortUpload, TrafficSort.upload),
];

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
