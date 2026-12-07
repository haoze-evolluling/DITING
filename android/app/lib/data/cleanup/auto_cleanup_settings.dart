library;

import 'dart:convert';

import 'package:diting_android/app/l10n/l10n.dart';

enum AutoCleanupCategory {
  dnsLogs,
  httpLogs,
  raceLogs,
  bootstrapLogs,
  trafficStats,
  runtimeLogs,
  crashLogs,
  dnsCache;

  String get id => name;

  bool get isFileBased => this == runtimeLogs || this == crashLogs;

  int get maxRowsLimit => isFileBased ? 1000 : 10000000;

  String title(AppL10n l10n) => switch (this) {
    AutoCleanupCategory.dnsLogs => l10n.autoCleanupCategoryDnsLogs,
    AutoCleanupCategory.httpLogs => l10n.autoCleanupCategoryHttpLogs,
    AutoCleanupCategory.raceLogs => l10n.autoCleanupCategoryRaceLogs,
    AutoCleanupCategory.bootstrapLogs => l10n.autoCleanupCategoryBootstrapLogs,
    AutoCleanupCategory.trafficStats => l10n.autoCleanupCategoryTrafficStats,
    AutoCleanupCategory.runtimeLogs => l10n.autoCleanupCategoryRuntimeLogs,
    AutoCleanupCategory.crashLogs => l10n.autoCleanupCategoryCrashLogs,
    AutoCleanupCategory.dnsCache => l10n.autoCleanupCategoryDnsCache,
  };

  String description(AppL10n l10n) => switch (this) {
    AutoCleanupCategory.dnsLogs => l10n.autoCleanupDescDnsLogs,
    AutoCleanupCategory.httpLogs => l10n.autoCleanupDescHttpLogs,
    AutoCleanupCategory.raceLogs => l10n.autoCleanupDescRaceLogs,
    AutoCleanupCategory.bootstrapLogs => l10n.autoCleanupDescBootstrapLogs,
    AutoCleanupCategory.trafficStats => l10n.autoCleanupDescTrafficStats,
    AutoCleanupCategory.runtimeLogs => l10n.autoCleanupDescRuntimeLogs,
    AutoCleanupCategory.crashLogs => l10n.autoCleanupDescCrashLogs,
    AutoCleanupCategory.dnsCache => l10n.autoCleanupDescDnsCache,
  };

  String unitLabel(AppL10n l10n) =>
      isFileBased ? l10n.autoCleanupFilesUnit : l10n.autoCleanupRowsUnit;

  String maxRowsToggleLabel(AppL10n l10n) =>
      isFileBased ? l10n.autoCleanupUseMaxFiles : l10n.autoCleanupUseMaxRows;

  String maxRowsLabel(AppL10n l10n) =>
      isFileBased ? l10n.autoCleanupMaxFiles : l10n.autoCleanupMaxRows;

  String maxRowsPolicy(AppL10n l10n, int count) => isFileBased
      ? l10n.autoCleanupPolicyFiles(count)
      : l10n.autoCleanupPolicyRows(count);

  String retentionPolicy(AppL10n l10n, int days) => isFileBased
      ? l10n.autoCleanupPolicyDaysFiles(days)
      : l10n.autoCleanupPolicyDays(days);

  static AutoCleanupCategory? fromId(String? id) {
    for (final category in values) {
      if (category.id == id) return category;
    }
    return null;
  }
}

class AutoCleanupPolicy {
  const AutoCleanupPolicy({
    this.enabled = true,
    this.intervalDays = 1,
    this.timeMinutes = defaultTimeMinutes,
    this.useDays = true,
    this.keepDays = 7,
    this.useMaxRows = false,
    this.maxRows = 0,
  });

  static const minIntervalDays = 1;
  static const maxIntervalDays = 90;
  static const maxKeepDays = 365;
  static const defaultTimeMinutes = 3 * 60;

  final bool enabled;
  final int intervalDays;
  final int timeMinutes;
  final bool useDays;
  final int keepDays;
  final bool useMaxRows;
  final int maxRows;

  bool get hasPolicy => useDays || useMaxRows;

  AutoCleanupPolicy copyWith({
    bool? enabled,
    int? intervalDays,
    int? timeMinutes,
    bool? useDays,
    int? keepDays,
    bool? useMaxRows,
    int? maxRows,
  }) => AutoCleanupPolicy(
    enabled: enabled ?? this.enabled,
    intervalDays: intervalDays ?? this.intervalDays,
    timeMinutes: timeMinutes ?? this.timeMinutes,
    useDays: useDays ?? this.useDays,
    keepDays: keepDays ?? this.keepDays,
    useMaxRows: useMaxRows ?? this.useMaxRows,
    maxRows: maxRows ?? this.maxRows,
  );

  AutoCleanupPolicy normalized(AutoCleanupCategory category) {
    final rows = useMaxRows ? maxRows.clamp(1, category.maxRowsLimit) : 0;
    return AutoCleanupPolicy(
      enabled: enabled,
      intervalDays: intervalDays.clamp(minIntervalDays, maxIntervalDays),
      timeMinutes: timeMinutes.clamp(0, 24 * 60 - 1),
      useDays: useDays,
      keepDays: keepDays.clamp(1, maxKeepDays),
      useMaxRows: useMaxRows,
      maxRows: rows,
    );
  }

  Map<String, Object?> toJson() => {
    'enabled': enabled,
    'intervalDays': intervalDays,
    'timeMinutes': timeMinutes,
    'useDays': useDays,
    'keepDays': keepDays,
    'useMaxRows': useMaxRows,
    'maxRows': maxRows,
  };

  static AutoCleanupPolicy fromJson(
    Map<String, Object?> json, {
    required AutoCleanupPolicy fallback,
  }) {
    return AutoCleanupPolicy(
      enabled: json['enabled'] is bool
          ? json['enabled'] as bool
          : fallback.enabled,
      intervalDays: _int(json['intervalDays'], fallback.intervalDays),
      timeMinutes: _int(json['timeMinutes'], fallback.timeMinutes),
      useDays: json['useDays'] is bool
          ? json['useDays'] as bool
          : fallback.useDays,
      keepDays: _int(json['keepDays'], fallback.keepDays),
      useMaxRows: json['useMaxRows'] is bool
          ? json['useMaxRows'] as bool
          : fallback.useMaxRows,
      maxRows: _int(json['maxRows'], fallback.maxRows),
    );
  }

  static int _int(Object? value, int fallback) => switch (value) {
    final int number => number,
    final num number => number.toInt(),
    _ => fallback,
  };

  static AutoCleanupPolicy defaultFor(
    AutoCleanupCategory category, {
    int logKeepDays = 7,
    int trafficKeepDays = 30,
  }) => switch (category) {
    AutoCleanupCategory.dnsLogs ||
    AutoCleanupCategory.httpLogs ||
    AutoCleanupCategory.raceLogs ||
    AutoCleanupCategory.bootstrapLogs => AutoCleanupPolicy(
      keepDays: logKeepDays.clamp(1, 30),
    ),
    AutoCleanupCategory.trafficStats => AutoCleanupPolicy(
      keepDays: trafficKeepDays.clamp(1, 90),
    ),
    AutoCleanupCategory.runtimeLogs => const AutoCleanupPolicy(
      enabled: false,
      keepDays: 7,
      useMaxRows: true,
      maxRows: 20,
    ),
    AutoCleanupCategory.crashLogs => const AutoCleanupPolicy(
      enabled: false,
      keepDays: 30,
      useMaxRows: true,
      maxRows: 20,
    ),
    AutoCleanupCategory.dnsCache => const AutoCleanupPolicy(
      enabled: false,
      keepDays: 7,
    ),
  };
}

class AutoCleanupSettings {
  AutoCleanupSettings(Map<AutoCleanupCategory, AutoCleanupPolicy> policies)
    : _policies = Map.unmodifiable({
        for (final category in AutoCleanupCategory.values)
          category:
              (policies[category] ?? AutoCleanupPolicy.defaultFor(category))
                  .normalized(category),
      });

  static const storageKey = 'auto_cleanup_policies_v1';
  static const schemaVersion = 1;

  final Map<AutoCleanupCategory, AutoCleanupPolicy> _policies;

  AutoCleanupPolicy policy(AutoCleanupCategory category) =>
      _policies[category] ?? AutoCleanupPolicy.defaultFor(category);

  int get enabledCount =>
      _policies.values.where((policy) => policy.enabled).length;

  AutoCleanupSettings withPolicy(
    AutoCleanupCategory category,
    AutoCleanupPolicy policy,
  ) => AutoCleanupSettings({..._policies, category: policy});

  String encode() => jsonEncode({
    'version': schemaVersion,
    'categories': {
      for (final entry in _policies.entries) entry.key.id: entry.value.toJson(),
    },
  });

  static AutoCleanupSettings defaults({
    required int logKeepDays,
    required int trafficKeepDays,
  }) => AutoCleanupSettings({
    for (final category in AutoCleanupCategory.values)
      category: AutoCleanupPolicy.defaultFor(
        category,
        logKeepDays: logKeepDays,
        trafficKeepDays: trafficKeepDays,
      ),
  });

  static AutoCleanupSettings? decode(String? raw) {
    if (raw == null || raw.trim().isEmpty) return null;
    Object? decoded;
    try {
      decoded = jsonDecode(raw);
    } on FormatException {
      return null;
    }
    if (decoded is! Map) return null;
    final version = decoded['version'];
    if (version is num && version.toInt() != schemaVersion) return null;
    final categories = decoded['categories'];
    if (categories is! Map) return null;

    final policies = <AutoCleanupCategory, AutoCleanupPolicy>{};
    for (final entry in categories.entries) {
      final category = AutoCleanupCategory.fromId('${entry.key}');
      final value = entry.value;
      if (category == null || value is! Map) continue;
      final normalized = value.cast<String, Object?>();
      policies[category] = AutoCleanupPolicy.fromJson(
        normalized,
        fallback: AutoCleanupPolicy.defaultFor(category),
      );
    }
    return AutoCleanupSettings(policies);
  }
}
