library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/agent/agent_analysis_target.dart';
import 'package:diting_android/data/logs/log_dashboard_models.dart';
import 'package:diting_android/data/logs/log_dashboard_widgets.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/tab_pages_bridge.dart';
import 'package:diting_android/pages/logs/logs_native_polling.dart';
import 'package:diting_android/state/agent_providers.dart';
import 'package:diting_android/state/dashboard_providers.dart';
import 'package:diting_android/state/hub_settings_providers.dart';
import 'package:diting_android/state/installed_apps_providers.dart';
import 'package:diting_android/state/log_dashboard_layout_providers.dart';
import 'package:diting_android/state/log_dashboard_overview_providers.dart';
import 'package:diting_android/state/log_stats_providers.dart';
import 'package:diting_android/state/settings_providers.dart';
import 'package:diting_android/state/traffic_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/dashboard/dashboard_format.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

Future<T?> _valueOrNull<T>(Future<T> future) async {
  try {
    return await future;
  } catch (_) {
    return null;
  }
}

String _statusColor(LogRowStatus status) => switch (status) {
  LogRowStatus.passed || LogRowStatus.cached => 'primary',
  LogRowStatus.filtered || LogRowStatus.failed => 'error',
  LogRowStatus.bypassed => 'secondary',
};

String _recentMeta(LogRecentRequest row, Map<String, String> labels) {
  final packageName = row.packageName;
  if (packageName == null || packageName.isEmpty) return row.meta;
  final label = labels[packageName];
  if (label == null || label.isEmpty || label == packageName) return row.meta;
  return row.meta
      .replaceAll('app=$packageName', label)
      .replaceAll(packageName, label);
}

String _recentSubtitle(LogRecentRequest row, Map<String, String> labels) =>
    '${row.time} · ${row.source} · ${_recentMeta(row, labels)}';

String? _headlineOf(String markdown) {
  for (final line in markdown.split('\n')) {
    final text = line
        .trim()
        .replaceAll(RegExp(r'^#{1,6}\s*'), '')
        .replaceAll(RegExp(r'^(?:[-*+]|\d+\.)\s*'), '')
        .replaceAll(RegExp(r'^(?:-{3,}|\*{3,}|_{3,})$'), '')
        .replaceAll(RegExp(r'[*_~`]'), '')
        .trim();
    if (text.length < 8) continue;
    if (RegExp(r'^【?(?:近期|总体|摘要|结论|分析)').hasMatch(text)) continue;
    return text;
  }
  return null;
}

/// 「日志仪表盘」页及其卡片的界面快照。
Future<Map<String, Object?>> logsDashboardPayload(
  BuildContext context,
  ProviderContainer container,
) async {
  final l10n = context.l10n;
  keepLogsNativePolling(container, includeSpeed: true);
  final mode = container.read(logModeProvider);
  final visible = container.read(visibleLogDashboardWidgetsProvider(mode));
  final stored = container.read(logDashboardWidgetsProvider(mode));
  final showAi = container.read(agentKeyConfiguredProvider);
  final dashboard =
      await _valueOrNull(container.read(logDashboardProvider.future)) ??
      const LogDashboardSnapshot.empty();
  final totals = await _valueOrNull(
    container.read(trafficTotalsProvider.future),
  );
  final speed = container.read(speedSeriesProvider);
  final agent = container.read(agentAnalysisProvider);
  final appLabels = container.read(appLabelMapProvider);

  final requestsWindow = container.read(
    logStatsWindowProvider(LogStatsSection.requests),
  );
  final dataWindow = container.read(
    logStatsWindowProvider(LogStatsSection.data),
  );
  final requestsStats = await _valueOrNull(
    container.read(logStatsRequestsProvider(requestsWindow).future),
  );
  final dataStats = await _valueOrNull(
    container.read(logStatsDataProvider(dataWindow).future),
  );

  String windowLabel(TrafficWindow value) =>
      value == TrafficWindow.all ? l10n.trafficAllHistory : value.label(l10n);

  Map<String, Object?> statSection({
    required String title,
    required TrafficWindow selected,
    required List<({String value, String label, String color})> cells,
    required List<({int value, String color})> segments,
  }) => {
    'title': title,
    'windowLabel': windowLabel(selected),
    'windows': [
      for (final window in TrafficWindow.values)
        {'id': window.name, 'label': windowLabel(window)},
    ],
    'selected': selected.name,
    'cells': [
      for (final cell in cells)
        {'value': cell.value, 'label': cell.label, 'color': cell.color},
    ],
    'segments': [
      for (final segment in segments)
        {'value': segment.value, 'color': segment.color},
    ],
  };

  final requestsCells = [
    (
      value: requestsStats == null ? '—' : dashboardCount(requestsStats.blocked),
      label: l10n.logBlocked,
      color: 'error',
    ),
    (
      value: requestsStats == null ? '—' : dashboardCount(requestsStats.cached),
      label: l10n.logCacheHits,
      color: 'tertiary',
    ),
    (
      value: requestsStats == null ? '—' : dashboardCount(requestsStats.total),
      label: l10n.logStatsTotal,
      color: 'onSurface',
    ),
  ];
  final requestsSegments = requestsStats == null
      ? const <({int value, String color})>[]
      : [
          (value: requestsStats.blocked, color: 'error'),
          (value: requestsStats.cached, color: 'tertiary'),
          (
            value:
                requestsStats.total -
                requestsStats.blocked -
                requestsStats.cached,
            color: 'onSurfaceVariant@0.6',
          ),
        ];
  final dataCells = [
    (
      value: dataStats == null ? '—' : dashboardTraffic(dataStats.saved),
      label: l10n.logStatsSaved,
      color: 'success',
    ),
    (
      value: dataStats == null ? '—' : dashboardTraffic(dataStats.uploaded),
      label: l10n.logStatsUploaded,
      color: 'primary',
    ),
    (
      value: dataStats == null ? '—' : dashboardTraffic(dataStats.downloaded),
      label: l10n.logStatsDownloaded,
      color: 'onSurface',
    ),
  ];
  final dataSegments = dataStats == null
      ? const <({int value, String color})>[]
      : [
          (value: dataStats.saved, color: 'success'),
          (value: dataStats.uploaded, color: 'primary'),
          (value: dataStats.downloaded, color: 'onSurfaceVariant@0.6'),
        ];

  final report =
      agent.success && agent.target is AgentTrafficTarget ? agent.content : null;
  final hasReport = report != null;
  final headline = hasReport ? _headlineOf(report) : null;
  final metaParts = <String>[
    if (agent.model case final model? when model.isNotEmpty)
      l10n.logsModelName(model),
    if (agent.startedAt case final at?)
      '${at.hour.toString().padLeft(2, '0')}:'
          '${at.minute.toString().padLeft(2, '0')}',
  ];

  final breakdown = dashboard.breakdown;
  final race = dashboard.race;
  final bootstrap = dashboard.bootstrap;
  final quality = dashboard.quality;
  final filteredStructure = mode == LegacyLogMode.blockedAndErrors;
  final structureSegments = filteredStructure
      ? [
          if (breakdown.blocked > 0) (value: breakdown.blocked, color: 'error'),
          if (breakdown.error > 0) (value: breakdown.error, color: 'error@0.7'),
          if (breakdown.bypassed > 0)
            (value: breakdown.bypassed, color: 'secondary'),
        ]
      : [
          if (breakdown.passed > 0) (value: breakdown.passed, color: 'primary'),
          if (breakdown.blocked > 0) (value: breakdown.blocked, color: 'error'),
          if (breakdown.error > 0) (value: breakdown.error, color: 'error@0.7'),
          if (breakdown.bypassed > 0)
            (value: breakdown.bypassed, color: 'secondary'),
          if (breakdown.cached > 0) (value: breakdown.cached, color: 'tertiary'),
        ];
  final structureLegends = filteredStructure
      ? [
          (label: l10n.logFiltered, value: dashboardCount(breakdown.blocked), color: 'error'),
          (label: l10n.commonFailed, value: dashboardCount(breakdown.error), color: 'error@0.7'),
          (label: l10n.trafficStructureBypass, value: dashboardCount(breakdown.bypassed), color: 'secondary'),
        ]
      : [
          (label: l10n.logPassed, value: dashboardCount(breakdown.passed), color: 'primary'),
          (label: l10n.logFiltered, value: dashboardCount(breakdown.blocked), color: 'error'),
          (label: l10n.commonFailed, value: dashboardCount(breakdown.error), color: 'error@0.7'),
          (label: l10n.trafficStructureBypass, value: dashboardCount(breakdown.bypassed), color: 'secondary'),
          (label: l10n.trafficStructureCache, value: dashboardCount(breakdown.cached), color: 'tertiary'),
        ];
  final structureRates = <Map<String, Object?>>[
    {
      'label': l10n.trafficStructureRaceRate,
      'value': l10n.trafficStructureRateValue(
        dashboardPercent(race.successRate),
        dashboardCount(race.requests),
        dashboardLatency(race.averageElapsedMs),
      ),
      'progress': race.successRate,
    },
    {
      'label': l10n.trafficStructureBootstrapRate,
      'value': l10n.trafficStructureRateValue(
        dashboardPercent(bootstrap.successRate),
        dashboardCount(bootstrap.attempts),
        dashboardLatency(bootstrap.averageElapsedMs),
      ),
      'progress': bootstrap.successRate,
    },
    {
      'label': filteredStructure
          ? l10n.trafficStructureBlockedShare
          : l10n.trafficStructureBlockRate,
      'value': l10n.trafficStructureShareValue(
        dashboardPercent(breakdown.blockRate),
        dashboardCount(breakdown.blocked),
      ),
      'progress': breakdown.blockRate,
    },
    if (!filteredStructure)
      {
        'label': l10n.trafficStructureCacheRate,
        'value': l10n.trafficStructureShareValue(
          dashboardPercent(breakdown.cacheRate),
          dashboardCount(breakdown.cached),
        ),
        'progress': breakdown.cacheRate,
      },
  ];

  Map<String, Object?> cardOf(LogDashboardWidget widget) {
    switch (widget) {
      case LogDashboardWidget.hero:
        final (title, description) = switch (mode) {
          LegacyLogMode.all => (
            l10n.logsRequestsDashboard,
            l10n.logsRequestsDashboardBody,
          ),
          LegacyLogMode.blockedAndErrors => (
            l10n.logsFocusedDashboard,
            l10n.logsFocusedDashboardBody,
          ),
          LegacyLogMode.off => (l10n.logsServiceOverview, l10n.logsPrivacyBody),
        };
        return {
          'kind': widget.name,
          'label': widget.label(l10n),
          'title': title,
          'description': description,
        };
      case LogDashboardWidget.stats:
        return {
          'kind': widget.name,
          'label': widget.label(l10n),
          'title': l10n.logStatsTitle,
          'recentActivity': l10n.logStatsRecentActivity,
          'recentRoute': '/requests',
          'requests': statSection(
            title: l10n.logStatsRequests,
            selected: requestsWindow,
            cells: requestsCells,
            segments: requestsSegments,
          ),
          'data': statSection(
            title: l10n.logStatsData,
            selected: dataWindow,
            cells: dataCells,
            segments: dataSegments,
          ),
        };
      case LogDashboardWidget.trafficMonitor:
        final live = speed.unsupported
            ? l10n.trafficMonitorNoStats
            : speed.samples.isEmpty
            ? '—'
            : '↓ ${dashboardBinarySpeed(speed.last.down)}  '
                  '↑ ${dashboardBinarySpeed(speed.last.up)}';
        return {
          'kind': widget.name,
          'label': widget.label(l10n),
          'title': l10n.trafficMonitorTitle,
          'detailRoute': 'traffic',
          'todayLabel': l10n.trafficMonitorToday,
          'todayValue': totals == null ? '—' : dashboardBinaryBytes(totals.total),
          'liveLabel': l10n.trafficMonitorLiveRate,
          'liveValue': live,
        };
      case LogDashboardWidget.requestOverview:
        return {
          'kind': widget.name,
          'label': widget.label(l10n),
          'title': l10n.logRequestsOverview,
          'glyph': TablerIcons.clock.codePoint,
          'cells': [
            {'label': l10n.logTodayRequests, 'value': dashboardCount(breakdown.total), 'color': 'primary'},
            {'label': l10n.logPassed, 'value': dashboardCount(breakdown.passed), 'color': 'primary'},
            {'label': l10n.logFiltered, 'value': dashboardCount(breakdown.blocked), 'color': 'error'},
            {'label': l10n.logCacheHits, 'value': dashboardCount(breakdown.cached), 'color': 'tertiary'},
          ],
        };
      case LogDashboardWidget.filteredHighlight:
        return {
          'kind': widget.name,
          'label': widget.label(l10n),
          'title': l10n.logHighlights,
          'glyph': TablerIcons.list_details.codePoint,
          'cells': [
            {'label': l10n.logHighlights, 'value': dashboardCount(breakdown.blocked + breakdown.error), 'color': 'primary'},
            {'label': l10n.logBlocked, 'value': dashboardCount(breakdown.blocked), 'color': 'error'},
            {'label': l10n.logFailed, 'value': dashboardCount(breakdown.error), 'color': 'error'},
            {'label': l10n.logBypassed, 'value': dashboardCount(breakdown.bypassed), 'color': 'secondary'},
          ],
        };
      case LogDashboardWidget.privacyMode:
        return {
          'kind': widget.name,
          'label': widget.label(l10n),
          'title': l10n.logPrivacyMode,
          'chip': l10n.logLoggingOff,
          'body': l10n.logPrivacyModeBody,
        };
      case LogDashboardWidget.offModeMetric:
        return {
          'kind': widget.name,
          'label': widget.label(l10n),
          'title': l10n.logOffModeTitle,
          'glyph': TablerIcons.eye_off.codePoint,
          'cells': [
            {'label': l10n.logCacheEntries, 'value': dashboardCount(dashboard.offMode.cacheEntries), 'color': 'primary'},
            {'label': l10n.logCacheHitsTotal, 'value': dashboardCount(dashboard.offMode.cacheHits), 'color': 'tertiary'},
            {'label': l10n.logRaceRequests, 'value': dashboardCount(dashboard.offMode.raceRequests), 'color': 'secondary'},
            {'label': l10n.logBootstrapAttempts, 'value': dashboardCount(dashboard.offMode.bootstrapAttempts), 'color': 'primary'},
          ],
        };
      case LogDashboardWidget.resolutionPerf:
        final latency = quality.averageLatencyMs;
        final latencyValue = latency == null
            ? l10n.logNoTimingSamples
            : l10n.logSampleValue(
                dashboardLatency(latency),
                dashboardCount(quality.latencySamples),
              );
        return {
          'kind': widget.name,
          'label': widget.label(l10n),
          'title': l10n.logPerfTitle,
          'chip': l10n.logTodayStats,
          'rows': [
            {
              'label': l10n.logAverageLatency,
              'value': latencyValue,
              'progress': null,
            },
            {
              'label': l10n.logCacheHitRate,
              'value': l10n.logCacheHitRateValue(
                dashboardPercent(quality.cacheHitRate),
              ),
              'progress': quality.cacheHitRate,
            },
            {
              'label': l10n.logRaceSuccessRate,
              'value': l10n.logRateValue(
                dashboardPercent(race.successRate),
                dashboardCount(race.requests),
                dashboardLatency(race.averageElapsedMs),
              ),
              'progress': race.successRate,
            },
            {
              'label': l10n.logBootstrapSuccessRate,
              'value': l10n.logRateValue(
                dashboardPercent(bootstrap.successRate),
                dashboardCount(bootstrap.attempts),
                dashboardLatency(bootstrap.averageElapsedMs),
              ),
              'progress': bootstrap.successRate,
            },
          ],
        };
      case LogDashboardWidget.aiInsight:
        return {
          'kind': widget.name,
          'label': widget.label(l10n),
          'title': l10n.logsAiInsight,
          'chip': hasReport ? l10n.logsHasReport : l10n.logsNotAnalysed,
          'tone': hasReport ? 'ok' : 'idle',
          'headline': headline,
          'body': headline == null ? l10n.logsAiInsightBody : null,
          'meta': metaParts.join(' · '),
          'buttonLabel': hasReport
              ? l10n.logsViewFullReport
              : l10n.logsAnalyseTraffic,
          'hasReport': hasReport,
        };
      case LogDashboardWidget.trafficStructure:
        return {
          'kind': widget.name,
          'label': widget.label(l10n),
          'title': filteredStructure
              ? l10n.trafficStructureFocused
              : l10n.trafficStructureToday,
          'chip': l10n.trafficStructureLive,
          'total': filteredStructure
              ? breakdown.blocked + breakdown.error
              : breakdown.total,
          'centerText': dashboardCount(
            filteredStructure
                ? breakdown.blocked + breakdown.error
                : breakdown.total,
          ),
          'segments': [
            for (final segment in structureSegments)
              {'value': segment.value, 'color': segment.color},
          ],
          'legends': [
            for (final legend in structureLegends)
              {'label': legend.label, 'value': legend.value, 'color': legend.color},
          ],
          'rates': structureRates,
        };
      case LogDashboardWidget.recentRequests:
        return _logListCard(
          widget,
          l10n,
          glyph: TablerIcons.clock.codePoint,
          title: l10n.logRecentRequests,
          emptyText: l10n.logRecentRequestsEmpty,
          detailRoute: 'requests',
          rows: [
            for (final row in dashboard.recentRequests)
              {
                'title': row.name,
                'subtitle': _recentSubtitle(row, appLabels),
                'tag': row.resultLabel,
                'tagColor': _statusColor(row.status),
              },
          ],
        );
      case LogDashboardWidget.recentBlocked:
        return _logListCard(
          widget,
          l10n,
          glyph: TablerIcons.ban.codePoint,
          title: l10n.logRecentBlocked,
          emptyText: l10n.logRecentBlockedEmpty,
          detailRoute: 'requests',
          rows: [
            for (final row in dashboard.recentRequests)
              if (row.status != LogRowStatus.passed &&
                  row.status != LogRowStatus.cached)
                {
                  'title': row.name,
                  'subtitle': _recentSubtitle(row, appLabels),
                  'tag': row.resultLabel,
                  'tagColor': _statusColor(row.status),
                },
          ],
        );
      case LogDashboardWidget.cacheHotspots:
        return _logListCard(
          widget,
          l10n,
          glyph: TablerIcons.database.codePoint,
          title: l10n.logCacheHotspots,
          emptyText: l10n.logCacheHotspotsEmpty,
          detailRoute: 'logsCache',
          rows: [
            for (final row in dashboard.cacheHotspots)
              {
                'title': row.queryName,
                'subtitle':
                    '${row.queryType} · '
                    '${l10n.logExpiresIn(dashboardDuration(row.remainingSeconds, l10n))} · '
                    '${dashboardCount(row.responseSize)} B',
                'tag': l10n.logTimes(dashboardCount(row.hitCount)),
                'tagColor': 'tertiary',
              },
          ],
        );
      case LogDashboardWidget.raceWinners:
        return _logListCard(
          widget,
          l10n,
          glyph: TablerIcons.arrows_shuffle.codePoint,
          title: l10n.logRaceWinners,
          emptyText: l10n.logRaceWinnersEmpty,
          detailRoute: 'logsRace',
          rows: [
            for (final row in dashboard.raceWinners)
              {
                'title': row.name,
                'subtitle': l10n.logAverageWinLatency(
                  dashboardLatency(row.averageElapsedMs),
                ),
                'tag': l10n.logTimes(dashboardCount(row.wins)),
                'tagColor': 'secondary',
              },
          ],
        );
      case LogDashboardWidget.bootstrapDns:
        return _logListCard(
          widget,
          l10n,
          glyph: TablerIcons.server_2.codePoint,
          title: 'Bootstrap DNS',
          emptyText: l10n.logBootstrapDnsEmpty,
          detailRoute: 'logsBootstrap',
          rows: [
            for (final row in dashboard.bootstrapIps)
              {
                'title': row.name,
                'subtitle': l10n.logBootstrapRow(
                  row.ip,
                  dashboardPercent(row.successRate),
                  dashboardLatency(row.averageElapsedMs),
                ),
                'tag': l10n.logTimes(dashboardCount(row.attempts)),
                'tagColor': 'primary',
              },
          ],
        );
      case LogDashboardWidget.ruleBlocks:
        return _logListCard(
          widget,
          l10n,
          glyph: TablerIcons.list_details.codePoint,
          title: l10n.logRuleBlocks,
          emptyText: l10n.logRuleBlocksEmpty,
          detailRoute: 'logsSubscriptionStats',
          rows: [
            for (final row in dashboard.subscriptionBlocks)
              {
                'title': row.name,
                'subtitle': l10n.logShareRow(
                  dashboardPercent(row.rate),
                  row.statusLabel,
                ),
                'tag': l10n.logTimes(dashboardCount(row.hits)),
                'tagColor': 'error',
              },
          ],
        );
    }
  }

  final available = [
    for (final widget in logDashboardCatalogOf(mode))
      if (!stored.contains(widget) &&
          (showAi || widget != LogDashboardWidget.aiInsight))
        {'kind': widget.name, 'label': widget.label(l10n)},
  ];

  return <String, Object?>{
    ...composePageChromePayload(context, container),
    ...tabDockPayload(container, l10n, TabPageKey.logs),
    'page': TabPageKey.logs,
    'title': l10n.logsDashboardTitle,
    'editTitle': l10n.homeEditDashboard,
    'editTooltip': l10n.homeEditDashboard,
    'doneTooltip': l10n.homeDone,
    'modeTooltip': l10n.logsModeTooltip,
    'refreshTooltip': l10n.logsRefresh,
    'detailTooltip': l10n.dashboardDetailTooltip,
    'editHint': l10n.logDashboardEditHint(mode.label(l10n)),
    'cards': [for (final widget in visible) cardOf(widget)],
    'available': available,
    'strings': <String, Object?>{
      'editHint': l10n.logDashboardEditHint(mode.label(l10n)),
      'addCard': l10n.dashboardAddCard,
      'restoreDefaults': l10n.dashboardRestoreDefaults,
      'availableCards': l10n.dashboardAvailableCards,
      'allCardsAdded': l10n.dashboardAllCardsAdded,
      'allCardsAddedDescription': l10n.dashboardAllCardsAddedDescription,
      'emptyLabel': l10n.dashboardEmptyLabel,
      'emptyDescription': l10n.dashboardEmptyDescription,
      'enterEditMode': l10n.dashboardEnterEditMode,
      'allRemovedLabel': l10n.dashboardAllRemovedLabel,
      'allRemovedDescription': l10n.dashboardAllRemovedDescription,
      'detailTooltip': l10n.dashboardDetailTooltip,
      'noticeInfo': l10n.errorSeverityInfo,
      'noticeSuccess': l10n.commonSuccess,
      'noticeWarning': l10n.errorSeverityWarning,
      'noticeError': l10n.errorSeverityError,
      'gotIt': l10n.commonGotIt,
    },
  };
}

Map<String, Object?> _logListCard(
  LogDashboardWidget widget,
  AppL10n l10n, {
  required int glyph,
  required String title,
  required String emptyText,
  required String detailRoute,
  required List<Map<String, Object?>> rows,
}) => {
  'kind': widget.name,
  'label': widget.label(l10n),
  'glyph': glyph,
  'title': title,
  'emptyText': emptyText,
  'detailRoute': detailRoute,
  'rows': rows,
};
