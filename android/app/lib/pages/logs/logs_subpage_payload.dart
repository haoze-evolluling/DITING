library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/db/dns_cache_repository.dart';
import 'package:diting_android/data/errors/error_presenter.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/rules/rule_domain_utils.dart';
import 'package:diting_android/pages/logs/logs_cache_detail.dart';
import 'package:diting_android/pages/logs/logs_native_polling.dart';
import 'package:diting_android/pages/logs/logs_shared.dart';
import 'package:diting_android/pages/observability/observability_common.dart';
import 'package:diting_android/state/hub_settings_providers.dart';
import 'package:diting_android/state/hit_ranking_providers.dart';
import 'package:diting_android/state/log_dashboard_providers.dart';
import 'package:diting_android/state/log_providers.dart';
import 'package:diting_android/state/log_race_providers.dart';
import 'package:diting_android/state/rules_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

String _errorText(Object error) =>
    presentAppError(error, domain: 'DB', source: 'log_stats');

Future<Map<String, Object?>> logsSubpagePayload(
  BuildContext context,
  ProviderContainer container,
  String screen,
) async {
  final l10n = context.l10n;
  keepLogsNativePolling(container);
  final chrome = composePageChromePayload(context, container);
  switch (screen) {
    case 'cache':
      return _cachePayload(context, container, l10n, chrome);
    case 'race':
      return _racePayload(container, l10n, chrome);
    case 'bootstrap':
      return _bootstrapPayload(container, l10n, chrome);
    case 'subscriptionStats':
      return _subscriptionStatsPayload(container, l10n, chrome);
    case 'hitRanking':
      return _hitRankingPayload(container, l10n, chrome);
    default:
      return <String, Object?>{...chrome, 'screen': screen};
  }
}

Map<String, Object?> _baseStrings(AppL10n l10n) {
  final timeRange = l10n.logsTimeRange;
  final rangeLabels = <String, Object?>{
    for (final range in LogStatsRange.values)
      range.name: range.label(l10n),
  };
  return {
    'timeRange': timeRange,
    'overview': l10n.logsOverview,
    'refreshTooltip': l10n.logsRefresh,
    'rangeLabels': rangeLabels,
    'loadingStats': l10n.logsLoadingStats,
    'successRate': l10n.logsSuccessRate,
    'noticeInfo': l10n.errorSeverityInfo,
    'noticeSuccess': l10n.commonSuccess,
    'noticeWarning': l10n.errorSeverityWarning,
    'noticeError': l10n.errorSeverityError,
    'gotIt': l10n.commonGotIt,
  };
}

Future<Map<String, Object?>> _cachePayload(
  BuildContext context,
  ProviderContainer container,
  AppL10n l10n,
  Map<String, Object?> chrome,
) async {
  Object? error;
  List<DnsCacheRecord>? entries;
  try {
    entries = await container.read(dnsCacheProvider.future);
  } catch (e) {
    error = e;
  }
  final lastHits =
      container.read(cacheLastHitProvider).value ??
      const <String, int>{};
  container
      .read(rulesProvider.notifier)
      .requestKinds(const [RuleKind.block, RuleKind.allow]);
  final blockRules = container.read(rulesOfKindProvider(RuleKind.block));
  final allowRules = container.read(rulesOfKindProvider(RuleKind.allow));
  final showAgent = container.read(agentKeyConfiguredProvider);

  final list = <Map<String, Object?>>[];
  for (final entry in entries ?? const <DnsCacheRecord>[]) {
    final domain = entry.domain;
    final host = domain.replaceFirst(RegExp(r'\.+$'), '');
    final normalized = host.isEmpty ? null : normalizeDomain(host);
    final inBlock =
        normalized != null && blockRules.any((r) => r.pattern == normalized);
    final inAllow =
        normalized != null && allowRules.any((r) => r.pattern == normalized);
    final remaining = entry.remainingTtlSeconds;
    final expiring = remaining < cacheExpiringSeconds;
    final lastHit = lastHits['${entry.domain}|${entry.queryType}'];
    final lastHitText = lastHit == null
        ? l10n.logsNeverHit
        : shortDateTimeOf(lastHit);
    final originalText = remainingLabel(entry.originalTtlSeconds, l10n);
    final remainingText = remainingLabel(remaining, l10n);
    final typeName = dnsTypeName(entry.queryType);
    list.add({
      'id': '${entry.domain}|${entry.queryType}',
      'domain': entry.domain,
      'host': host,
      'typeName': typeName,
      'expiring': expiring,
      'statusLabel': expiring ? l10n.logsExpiring : l10n.logsValid,
      'hitTimes': l10n.logsHitTimes(entry.hitCount),
      'rowSubtitle': l10n.logsCacheRow(
        '${l10n.logsOriginalTtl} $originalText',
        entry.hitCount,
        entry.responseSize,
      ),
      'rowLastHit': l10n.logsLastHitAt(lastHitText),
      'trailingTtl': '${l10n.logsRemainingTtl} $remainingText',
      'remainingTtlText': remainingText,
      'originalTtlText': originalText,
      'expiryText': shortDateTimeOf(entry.expiresAt),
      'hitCountText': countOf(entry.hitCount),
      'lastHitText': lastHitText,
      'responseSizeText': obsFormatBytes(entry.responseSize),
      'copyLabel': host.isNotEmpty && normalized == null
          ? l10n.obsCopyAddress
          : l10n.obsCopyDomain,
      'copyEnabled': host.isNotEmpty,
      'blockLabel': inBlock ? l10n.obsInBlocklist : l10n.obsAddToBlocklist,
      'blockEnabled': normalized != null && !inBlock,
      'allowLabel': inAllow ? l10n.obsInAllowlist : l10n.obsAddToAllowlist,
      'allowEnabled': normalized != null && !inAllow,
    });
  }

  return <String, Object?>{
    ...chrome,
    'screen': 'cache',
    'title': l10n.logsCacheTableTitle,
    'refreshTooltip': l10n.logsRefresh,
    'searchHint': UiLocalizations.of(context).search,
    'clearSearchTooltip': UiLocalizations.of(context).clearSearch,
    'cancelLabel': UiLocalizations.of(context).cancel,
    'status': error != null ? 'error' : 'data',
    'errorText': error == null
        ? null
        : presentAppError(error, domain: 'DB', source: 'dns_cache'),
    'loadingLabel': l10n.logsLoadingCache,
    'entries': list,
    'showAgent': showAgent,
    'strings': <String, Object?>{
      ..._baseStrings(l10n),
      'liveCache': l10n.logsLiveCache,
      'entryCount': l10n.logsEntryCount(-1).replaceFirst('-1', '{count}'),
      'footerCount': l10n
          .logsCacheFooterCount(-1)
          .replaceFirst('-1', '{count}'),
      'emptyLabel': l10n.logsCacheEmpty,
      'emptyDescription': l10n.logsCacheEmptyBody,
      'noMatchLabel': l10n.logsCacheNoMatch,
      'noMatchDescription': l10n.logsCurrentSearch('{query}'),
      'detailTitle': l10n.logsCacheDetailTitle,
      'infoTitle': l10n.logsCacheInfo,
      'recordType': l10n.logsRecordType,
      'remainingTtl': l10n.logsRemainingTtl,
      'originalTtl': l10n.logsOriginalTtl,
      'expiry': l10n.logsExpiry,
      'hitCount': l10n.logsHitCount,
      'lastHit': l10n.logsLastHit,
      'responseSize': l10n.logsResponseSize,
      'aiAnalysis': l10n.obsAiAnalysis,
      'analyzeDomain': l10n.logsAnalyzeDomain,
      'analyzeBody': l10n.obsAnalyzeRequestBody,
      'copiedHost': l10n.obsCopiedHost('{host}'),
    },
  };
}

Future<Map<String, Object?>> _racePayload(
  ProviderContainer container,
  AppL10n l10n,
  Map<String, Object?> chrome,
) async {
  final range = container.read(raceStatsRangeProvider);
  RaceStatsSnapshot? stats;
  Object? error;
  try {
    stats = await container.read(raceStatsProvider.future);
  } catch (e) {
    error = e;
  }
  Map<String, Object?>? data;
  if (stats != null) {
    final hasData = stats.summary.requests > 0;
    final failures = stats.summary.failures;
    final topWins = stats.entries.isEmpty ? 0 : stats.entries.first.wins;
    data = {
      'hasData': hasData,
      'note': hasData
          ? l10n.logsRaceSummary(
              range.label(l10n),
              countOf(stats.summary.requests),
            )
          : l10n.logsRaceEmptyRange,
      'tiles': [
        {
          'label': l10n.logsRaceRequests,
          'value': countOf(stats.summary.requests),
          'glyph': TablerIcons.arrows_shuffle.codePoint,
          'color': 'primary',
        },
        {
          'label': l10n.logsSuccess,
          'value': hasData ? countOf(stats.summary.successes) : '—',
          'glyph': TablerIcons.check.codePoint,
          'color': hasData ? 'success' : 'onSurfaceVariant',
        },
        {
          'label': l10n.commonFailed,
          'value': hasData ? countOf(failures) : '—',
          'glyph': TablerIcons.x.codePoint,
          'color': hasData && failures > 0
              ? 'error'
              : 'onSurfaceVariant',
        },
        {
          'label': l10n.logsAverageElapsed,
          'value': hasData
              ? millisOf(stats.summary.averageLatencyMs)
              : '—',
          'glyph': TablerIcons.gauge.codePoint,
          'color': null,
        },
      ],
      'ratio': hasData
          ? {
              'label': l10n.logsSuccessRate,
              'value': percentOf(
                stats.summary.successes / stats.summary.requests,
              ),
              'segments': [
                {
                  'value': stats.summary.successes,
                  'color': 'success',
                },
                {'value': failures, 'color': 'error'},
              ],
            }
          : null,
      'strategies': [
        for (final item in stats.strategyStats)
          {
            'label': item.label,
            'glyph': _strategyGlyph(item.strategy).codePoint,
            'subtitle': _strategySubtitle(item, l10n),
            'trailing': l10n.logTimes(countOf(item.requests)),
          },
      ],
      'winners': [
        for (var i = 0; i < stats.entries.length; i++)
          {
            'rank': i + 1,
            'name': stats.entries[i].name,
            'subtitle': l10n.logsAverageWinLatency(
              millisOf(stats.entries[i].averageLatencyMs),
            ),
            'share': topWins <= 0 ? 0.0 : stats.entries[i].wins / topWins,
            'trailing': l10n.logTimes(countOf(stats.entries[i].wins)),
          },
      ],
      'smartSelections': [
        for (final item in stats.smartSelections)
          {
            'name': item.name,
            'subtitle': l10n.logsPrimaryHit(
              percentOf(item.selectedSuccessRate),
              millisOf(item.averageElapsedMs),
            ),
            'trailing': l10n.logTimes(countOf(item.selectedCount)),
          },
      ],
    };
  }

  return <String, Object?>{
    ...chrome,
    'screen': 'race',
    'title': l10n.logsRaceTitle,
    'refreshTooltip': l10n.logsRefresh,
    'status': error != null ? 'error' : 'data',
    'errorText': error == null ? null : _errorText(error),
    'loadingLabel': l10n.logsLoadingRace,
    'selectedRange': range.name,
    'data': data,
    'strings': <String, Object?>{
      ..._baseStrings(l10n),
      'loadFailed': l10n.logsRaceLoadFailed,
      'strategyTitle': l10n.logsStrategyOverview,
      'winnerTitle': l10n.logsWinnerProviders,
      'noWinnersTitle': l10n.logsNoWinners,
      'noWinnersBody': l10n.logsNoWinnersBody,
      'smartTitle': l10n.logsSmartPrimary,
    },
  };
}

Future<Map<String, Object?>> _bootstrapPayload(
  ProviderContainer container,
  AppL10n l10n,
  Map<String, Object?> chrome,
) async {
  final range = container.read(bootstrapStatsRangeProvider);
  BootstrapStatsSnapshot? stats;
  Object? error;
  try {
    stats = await container.read(bootstrapStatsProvider.future);
  } catch (e) {
    error = e;
  }
  Map<String, Object?>? data;
  if (stats != null) {
    final hasData = stats.attempts > 0;
    final failures = stats.failures;
    data = {
      'hasData': hasData,
      'note': hasData
          ? l10n.logsBootstrapSummary(
              range.label(l10n),
              countOf(stats.attempts),
            )
          : l10n.logsBootstrapEmptyRange,
      'tiles': [
        {
          'label': l10n.logsAttempts,
          'value': countOf(stats.attempts),
          'glyph': TablerIcons.server_2.codePoint,
          'color': 'primary',
        },
        {
          'label': l10n.logsSuccess,
          'value': hasData ? countOf(stats.successes) : '—',
          'glyph': TablerIcons.check.codePoint,
          'color': hasData ? 'success' : 'onSurfaceVariant',
        },
        {
          'label': l10n.commonFailed,
          'value': hasData ? countOf(failures) : '—',
          'glyph': TablerIcons.x.codePoint,
          'color': hasData && failures > 0
              ? 'error'
              : 'onSurfaceVariant',
        },
        {
          'label': l10n.logsAverageElapsed,
          'value': hasData ? millisOf(stats.averageElapsedMs) : '—',
          'glyph': TablerIcons.gauge.codePoint,
          'color': null,
        },
      ],
      'ratio': hasData
          ? {
              'label': l10n.logsSuccessRate,
              'value': percentOf(stats.successRate),
              'segments': [
                {'value': stats.successes, 'color': 'success'},
                {'value': failures, 'color': 'error'},
              ],
            }
          : null,
      'nodes': [
        for (final ip in stats.ips)
          {
            'title': ip.name.isEmpty ? ip.id : ip.name,
            'subtitle': l10n.logsBootstrapRow(
              ip.ip,
              percentOf(ip.attempts == 0 ? 0 : ip.successes / ip.attempts),
              millisOf(ip.averageElapsedMs ?? 0),
              ip.failures > 0
                  ? l10n.logsBootstrapFailures(countOf(ip.failures))
                  : '',
            ),
            'trailing': l10n.logTimes(countOf(ip.attempts)),
          },
      ],
    };
  }

  return <String, Object?>{
    ...chrome,
    'screen': 'bootstrap',
    'title': l10n.logsBootstrapTitle,
    'refreshTooltip': l10n.logsRefresh,
    'status': error != null ? 'error' : 'data',
    'errorText': error == null ? null : _errorText(error),
    'loadingLabel': l10n.logsLoadingBootstrap,
    'selectedRange': range.name,
    'data': data,
    'strings': <String, Object?>{
      ..._baseStrings(l10n),
      'loadFailed': l10n.logsBootstrapLoadFailed,
      'nodesTitle': l10n.logsNodes,
      'noProbesTitle': l10n.logsNoProbes,
      'noProbesBody': l10n.logsNoProbesBody,
    },
  };
}

Future<Map<String, Object?>> _subscriptionStatsPayload(
  ProviderContainer container,
  AppL10n l10n,
  Map<String, Object?> chrome,
) async {
  final range = container.read(subscriptionStatsRangeProvider);
  SubscriptionInterceptionSnapshot? stats;
  Object? error;
  try {
    stats = await container.read(subscriptionInterceptionProvider.future);
  } catch (e) {
    error = e;
  }
  Map<String, Object?>? data;
  if (stats != null) {
    if (stats.missingColumn) {
      data = {'missingColumn': true};
    } else {
      final blocked = stats.items.fold(0, (sum, item) => sum + item.hits);
      final hasData = stats.totalRequests > 0;
      final passed = stats.totalRequests - blocked;
      data = {
        'missingColumn': false,
        'hasData': hasData,
        'tiles': [
          {
            'label': l10n.logsAllRecordedRequests,
            'value': countOf(stats.totalRequests),
            'glyph': TablerIcons.clock.codePoint,
            'color': 'primary',
          },
          {
            'label': l10n.logsBlockedRequests,
            'value': countOf(blocked),
            'glyph': TablerIcons.ban.codePoint,
            'color': hasData && blocked > 0
                ? 'error'
                : 'onSurfaceVariant',
          },
        ],
        'ratio': hasData
            ? {
                'label': l10n.trafficStructureBlockRate,
                'value': percentOf(blocked / stats.totalRequests),
                'segments': [
                  {'value': blocked, 'color': 'error'},
                  {
                    'value': passed < 0 ? 0 : passed,
                    'color': 'onSurfaceVariant@0.35',
                  },
                ],
              }
            : null,
        'items': [
          for (final item in stats.items)
            {
              'name': item.name,
              'statusLabel': item.statusLabel,
              'hits': countOf(item.hits),
              'rate': percentOf(item.rate),
              'deleted': item.deleted,
              'enabled': item.enabled,
              'subtitle': l10n.logsSubStatsRow(
                item.statusLabel,
                countOf(item.hits),
              ),
            },
        ],
      };
    }
  }

  return <String, Object?>{
    ...chrome,
    'screen': 'subscriptionStats',
    'title': l10n.logsSubStatsTitle,
    'refreshTooltip': l10n.logsRefresh,
    'status': error != null ? 'error' : 'data',
    'errorText': error == null ? null : _errorText(error),
    'loadingLabel': l10n.logsLoadingStats,
    'selectedRange': range.name,
    'data': data,
    'strings': <String, Object?>{
      ..._baseStrings(l10n),
      'rangeLabels': <String, Object?>{
        for (final option in SubscriptionStatsRange.values)
          option.name: option.label(l10n),
      },
      'loadFailed': l10n.logsSubStatsLoadFailed,
      'missingColumn': l10n.logsMissingSubColumn,
      'blockingSubs': l10n.logsBlockingSubs,
      'noBlockingTitle': l10n.logsNoBlockingSubs,
      'noBlockingBody': l10n.logsNoBlockingSubsBody,
    },
  };
}

Future<Map<String, Object?>> _hitRankingPayload(
  ProviderContainer container,
  AppL10n l10n,
  Map<String, Object?> chrome,
) async {
  final range = container.read(hitRankingRangeProvider);
  HitRankingSnapshot? stats;
  Object? error;
  try {
    stats = await container.read(hitRankingProvider.future);
  } catch (e) {
    error = e;
  }
  Map<String, Object?>? data;
  if (stats != null) {
    data = {
      'empty': stats.isEmpty,
      'domains': [
        for (final row in stats.domains)
          {'label': row.label, 'count': countOf(row.count)},
      ],
      'reasons': [
        for (final row in stats.reasons)
          {'label': row.label, 'count': countOf(row.count)},
      ],
    };
  }

  return <String, Object?>{
    ...chrome,
    'screen': 'hitRanking',
    'title': l10n.hitRankingTitle,
    'refreshTooltip': l10n.logsRefresh,
    'status': error != null ? 'error' : 'data',
    'errorText': error == null ? null : _errorText(error),
    'loadingLabel': l10n.logsLoadingStats,
    'selectedRange': range.name,
    'data': data,
    'strings': <String, Object?>{
      ..._baseStrings(l10n),
      'loadFailed': l10n.hitRankingLoadFailed,
      'emptyTitle': l10n.hitRankingEmpty,
      'emptyBody': l10n.hitRankingEmptyBody,
      'domainsTitle': l10n.hitRankingDomains,
      'reasonsTitle': l10n.hitRankingReasons,
    },
  };
}

IconData _strategyGlyph(String strategy) => switch (strategy) {
  'smart_prediction' || 'prediction' => TablerIcons.sparkles,
  'primary_backup' => TablerIcons.arrows_split,
  'single' => TablerIcons.cloud_upload,
  _ => TablerIcons.arrows_shuffle,
};

String _strategySubtitle(RaceStrategyDisplay item, AppL10n l10n) {
  final parts = <String>[
    l10n.logsSuccessWith(percentOf(item.successRate)),
    l10n.logsAverageWith(millisOf(item.averageElapsedMs)),
  ];
  if (item.strategy == 'smart_prediction' || item.strategy == 'prediction') {
    parts.add(l10n.logsPrimaryHitOnly(percentOf(item.primaryWinRate)));
    parts.add(l10n.logsFallbackUses(countOf(item.fallbackUses)));
  }
  return parts.join(' · ');
}
