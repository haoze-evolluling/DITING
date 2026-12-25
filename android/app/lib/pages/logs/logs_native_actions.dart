library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/agent/agent_analysis_target.dart';
import 'package:diting_android/data/logs/log_dashboard_widgets.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/data/native/log_mode_bridge.dart';
import 'package:diting_android/data/native/log_pages_bridge.dart';
import 'package:diting_android/data/rules/rule_domain_utils.dart';
import 'package:diting_android/pages/hub/agent/agent_analysis_sheet.dart';
import 'package:diting_android/pages/hub/storage/log_retention_page.dart';
import 'package:diting_android/pages/logs/logs_subpage_payload.dart';
import 'package:diting_android/state/hit_ranking_providers.dart';
import 'package:diting_android/state/log_dashboard_layout_providers.dart';
import 'package:diting_android/state/log_dashboard_providers.dart';
import 'package:diting_android/state/log_providers.dart';
import 'package:diting_android/state/log_race_providers.dart';
import 'package:diting_android/state/log_stats_providers.dart';
import 'package:diting_android/state/rules_providers.dart';
import 'package:diting_android/state/settings_providers.dart';
import 'package:diting_android/state/traffic_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// 原生「日志仪表盘」Activity 委托的交互动作：复用 Flutter 侧既有状态与实现。
Future<Map<String, Object?>> handleLogsTabAction(
  BuildContext context,
  ProviderContainer container,
  String action,
  Map<String, Object?> args,
) async {
  final l10n = context.l10n;
  switch (action) {
    case 'refreshLogs':
      container.read(dnsLogRevisionProvider.notifier).bump();
      return const <String, Object?>{'ok': true};
    case 'setLogStatsRange':
      final target = args['target'] as String? ?? '';
      final value = args['value'] as String? ?? '';
      switch (target) {
        case 'requests':
        case 'data':
          final window = TrafficWindow.values
              .where((item) => item.name == value)
              .firstOrNull;
          if (window == null) return const <String, Object?>{'ok': false};
          final section = target == 'requests'
              ? LogStatsSection.requests
              : LogStatsSection.data;
          container.read(logStatsWindowProvider(section).notifier).select(window);
          return const <String, Object?>{'ok': true};
        case 'race':
          final range = LogStatsRange.values
              .where((item) => item.name == value)
              .firstOrNull;
          if (range == null) return const <String, Object?>{'ok': false};
          container.read(raceStatsRangeProvider.notifier).select(range);
          return const <String, Object?>{'ok': true};
        case 'bootstrap':
          final range = LogStatsRange.values
              .where((item) => item.name == value)
              .firstOrNull;
          if (range == null) return const <String, Object?>{'ok': false};
          container.read(bootstrapStatsRangeProvider.notifier).select(range);
          return const <String, Object?>{'ok': true};
        case 'subscriptionStats':
          final range = SubscriptionStatsRange.values
              .where((item) => item.name == value)
              .firstOrNull;
          if (range == null) return const <String, Object?>{'ok': false};
          container
              .read(subscriptionStatsRangeProvider.notifier)
              .select(range);
          return const <String, Object?>{'ok': true};
        case 'hitRanking':
          final range = LogStatsRange.values
              .where((item) => item.name == value)
              .firstOrNull;
          if (range == null) return const <String, Object?>{'ok': false};
          container.read(hitRankingRangeProvider.notifier).select(range);
          return const <String, Object?>{'ok': true};
        default:
          return const <String, Object?>{'ok': false};
      }
    case 'moveLogDashboardWidget':
      final mode = container.read(logModeProvider);
      final visible = container.read(visibleLogDashboardWidgetsProvider(mode));
      final oldIndex = (args['oldIndex'] as num?)?.toInt() ?? -1;
      final newIndex = (args['newIndex'] as num?)?.toInt() ?? -1;
      container
          .read(logDashboardWidgetsProvider(mode).notifier)
          .moveVisible(visible, oldIndex, newIndex);
      return const <String, Object?>{'ok': true};
    case 'removeLogDashboardWidget':
      final mode = container.read(logModeProvider);
      final kind = args['kind'] as String? ?? '';
      final widget = _widgetOf(kind);
      if (widget == null) return const <String, Object?>{'ok': false};
      container.read(logDashboardWidgetsProvider(mode).notifier).remove(widget);
      return const <String, Object?>{'ok': true};
    case 'addLogDashboardWidget':
      final mode = container.read(logModeProvider);
      final kind = args['kind'] as String? ?? '';
      final widget = _widgetOf(kind);
      if (widget == null) return const <String, Object?>{'ok': false};
      container.read(logDashboardWidgetsProvider(mode).notifier).add(widget);
      return const <String, Object?>{'ok': true};
    case 'restoreLogDashboardWidgets':
      final mode = container.read(logModeProvider);
      container.read(logDashboardWidgetsProvider(mode).notifier).reset();
      return const <String, Object?>{'ok': true};
    case 'openLogMode':
      await container
          .read(logModeBridgeProvider)
          .open(
            'openLogMode',
            logModePayload(context, container, screen: 'main'),
          );
      return const <String, Object?>{'ok': true};
    case 'openLogSubpage':
      final screen = args['screen'] as String? ?? '';
      if (screen.isEmpty) return const <String, Object?>{'ok': false};
      final payload = await logsSubpagePayload(context, container, screen);
      final method = switch (screen) {
        'cache' => 'openCache',
        'race' => 'openRace',
        'bootstrap' => 'openBootstrap',
        'subscriptionStats' => 'openSubscriptionStats',
        'hitRanking' => 'openHitRanking',
        _ => '',
      };
      if (method.isEmpty) return const <String, Object?>{'ok': false};
      await container.read(logPagesBridgeProvider).open(method, payload);
      return const <String, Object?>{'ok': true};
    case 'openLogsRoute':
      final route = args['route'] as String? ?? '';
      if (route.isEmpty) return const <String, Object?>{'ok': false};
      final routeContext = Navigator.of(context, rootNavigator: true).context;
      routeContext.push(route);
      return const <String, Object?>{'ok': true, 'flutter': true};
    case 'openHitRuleTest':
      final domain = args['domain'] as String? ?? '';
      final routeContext = Navigator.of(context, rootNavigator: true).context;
      routeContext.push(
        '/hub/rules/test?domain=${Uri.encodeComponent(domain)}',
      );
      return const <String, Object?>{'ok': true, 'flutter': true};
    case 'logsSubpageSnapshot':
      final screen = args['screen'] as String? ?? '';
      if (screen.isEmpty) return const <String, Object?>{};
      return logsSubpagePayload(context, container, screen);
    case 'openAgentAnalysis':
      final domain = args['domain'] as String? ?? '';
      final targetKind = args['targetKind'] as String? ?? 'traffic';
      final target = targetKind == 'domain' && domain.isNotEmpty
          ? AgentDomainTarget(domain)
          : const AgentTrafficTarget();
      final routeContext = Navigator.of(context, rootNavigator: true).context;
      await openAgentAnalysis(routeContext, target);
      return const <String, Object?>{'ok': true, 'flutter': true};
    case 'addLogRule':
      final host = args['host'] as String? ?? '';
      final kindName = args['kind'] as String? ?? 'block';
      final kind = RuleKind.values
          .where((item) => item.name == kindName)
          .firstOrNull;
      final domain = normalizeDomain(host);
      if (kind == null || domain == null) {
        return const <String, Object?>{'ok': false};
      }
      final added = await container.read(rulesProvider.notifier).add(kind, domain);
      return <String, Object?>{
        'ok': true,
        'message': added
            ? l10n.obsAddedToKind(domain, kind.title(l10n))
            : l10n.obsAlreadyInKind(domain, kind.title(l10n)),
      };
    default:
      return const <String, Object?>{};
  }
}

LogDashboardWidget? _widgetOf(String kind) => LogDashboardWidget.values
    .where((widget) => widget.name == kind)
    .firstOrNull;
