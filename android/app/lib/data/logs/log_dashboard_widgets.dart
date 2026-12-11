library;

import 'package:diting_android/app/l10n/l10n.dart';

enum LogDashboardWidget {
  hero,

  stats,
  trafficMonitor,
  requestOverview,
  filteredHighlight,
  privacyMode,
  offModeMetric,
  resolutionPerf,

  aiInsight,
  trafficStructure,
  recentRequests,
  recentBlocked,
  cacheHotspots,
  raceWinners,
  bootstrapDns,
  ruleBlocks;

  String label(AppL10n l10n) => switch (this) {
    LogDashboardWidget.hero => l10n.logDashboardCardHero,
    LogDashboardWidget.stats => l10n.logStatsTitle,
    LogDashboardWidget.trafficMonitor => l10n.trafficMonitorTitle,
    LogDashboardWidget.requestOverview => l10n.logRequestsOverview,
    LogDashboardWidget.filteredHighlight => l10n.logHighlights,
    LogDashboardWidget.privacyMode => l10n.logPrivacyMode,
    LogDashboardWidget.offModeMetric => l10n.logOffModeTitle,
    LogDashboardWidget.resolutionPerf => l10n.logPerfTitle,
    LogDashboardWidget.aiInsight => l10n.logsAiInsight,
    LogDashboardWidget.trafficStructure =>
      l10n.logDashboardCardTrafficStructure,
    LogDashboardWidget.recentRequests => l10n.logRecentRequests,
    LogDashboardWidget.recentBlocked => l10n.logRecentBlocked,
    LogDashboardWidget.cacheHotspots => l10n.logCacheHotspots,
    LogDashboardWidget.raceWinners => l10n.logRaceWinners,
    LogDashboardWidget.bootstrapDns => 'Bootstrap DNS',
    LogDashboardWidget.ruleBlocks => l10n.logRuleBlocks,
  };

}
