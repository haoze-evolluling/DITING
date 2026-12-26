import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/data/dashboard/dashboard_models.dart';
import 'package:diting_android/data/dashboard/site_latency_targets.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/diagnostics_bridge.dart';
import 'package:diting_android/data/native/tab_pages_bridge.dart';
import 'package:diting_android/pages/home/dashboard/cards/resolution_card.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:diting_android/pages/server/server_launcher_page.dart';
import 'package:diting_android/state/appearance_providers.dart';
import 'package:diting_android/state/dashboard_providers.dart';
import 'package:diting_android/state/diagnostics_providers.dart';
import 'package:diting_android/state/home_dashboard_providers.dart';
import 'package:diting_android/state/memory_providers.dart';
import 'package:diting_android/state/primary_provider_providers.dart';
import 'package:diting_android/state/site_latency_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/dashboard/dashboard_format.dart';
import 'package:diting_android/widgets/dashboard/dashboard_style.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

/// 「首页」页已迁移为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/homedashboard/`。
Map<String, Object?> homePayload(
  BuildContext context,
  ProviderContainer container,
) {
  final l10n = context.l10n;
  keepHomeDashboardPolling(container);
  final editing = container.read(dashboardEditingProvider);
  final power = container.read(powerProvider);
  final mode = container.read(workModeProvider);
  final opacity = container.read(homeOpacityProvider);
  final sentence = container.read(homeSentenceProvider);
  final widgets = container.read(visibleDashboardWidgetsProvider);
  final scale = MediaQuery.textScalerOf(context).scale(1);
  final headlineText = power.isRunning || power == PowerState.starting
      ? sentence.running
      : sentence.stopped;
  final modeTitle = switch (mode) {
    AppWorkMode.normal => l10n.homeTitleNormal,
    AppWorkMode.express => l10n.homeTitleExpress,
    AppWorkMode.server => l10n.homeTitleServer,
  };
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    ...tabDockPayload(container, l10n, TabPageKey.home),
    'page': TabPageKey.home,
    'title': modeTitle,
    'editTitle': l10n.homeEditDashboard,
    'editing': editing,
    'editTooltip': editing ? l10n.homeDone : l10n.homeEditDashboard,
    'switchTooltip': l10n.homeSwitchWorkMode,
    'scale': scale,
    'headline': <String, Object?>{
      'running': power.isRunning,
      'busy': power.isBusy,
      'runningLabel': l10n.powerButtonStop,
      'stoppedLabel': l10n.powerButtonStart,
      'busyLabel': l10n.powerButtonStarting,
      'poem': headlineText,
      'powerOpacity': opacity[HomeLayer.powerButton] ?? 1,
      'poemOpacity': opacity[HomeLayer.poem] ?? 1,
    },
    'cards': [
      for (final widget in widgets)
        if (editing)
          _cardPayload(context, container, widget, editing: true)
        else
          _cardPayload(context, container, widget, editing: false),
    ],
    'providerSheet': _providerSheetPayload(context, container),
    'available': [
      for (final widget in DashboardWidget.values)
        if (!container.read(dashboardWidgetsProvider).contains(widget))
          {'kind': widget.name, 'label': widget.label(l10n)},
    ],
    'strings': <String, Object?>{
      'editHint': l10n.dashboardEditHint,
      'addCard': l10n.dashboardAddCard,
      'detailTooltip': l10n.dashboardDetailTooltip,
      'uptime': l10n.statusUptime,
      'activeProvider': l10n.statusActiveProvider,
      'notSelected': l10n.statusNotSelected,
      'todayQueries': l10n.statusTodayQueries,
      'upload': l10n.speedUpload,
      'download': l10n.speedDownload,
      'retest': l10n.siteLatencyRetest,
      'allRemovedLabel': l10n.dashboardAllRemovedLabel,
      'allRemovedDescription': l10n.dashboardAllRemovedDescription,
      'availableCards': l10n.dashboardAvailableCards,
      'restoreDefaults': l10n.dashboardRestoreDefaults,
      'allCardsAdded': l10n.dashboardAllCardsAdded,
      'allCardsAddedDescription': l10n.dashboardAllCardsAddedDescription,
      'copy': l10n.intranetCopyAddress,
      'copied': l10n.commonCopied('{value}'),
      'gotIt': l10n.commonGotIt,
      'bannerInfo': l10n.errorSeverityInfo,
      'bannerSuccess': l10n.commonSuccess,
      'bannerWarning': l10n.errorSeverityWarning,
      'bannerError': l10n.errorSeverityError,
    },
  };
}

Map<String, Object?> _cardPayload(
  BuildContext context,
  ProviderContainer container,
  DashboardWidget widget, {
  required bool editing,
}) {
  final l10n = context.l10n;
  switch (widget) {
    case DashboardWidget.provider:
      final resolution = container.read(resolutionModeProvider);
      final catalog = container.read(dnsProviderCatalogProvider);
      final single = resolution.isSingle;
      return <String, Object?>{
        'kind': widget.name,
        'label': widget.label(l10n),
        'title': single
            ? l10n.homeProviderSingleLabel
            : l10n.homeProviderRaceLabel,
        'subtitle': single
            ? endpointOfProvider(
                container.read(selectedProviderProvider),
                catalog,
              )
            : summaryOfProviders(container.read(raceProvidersProvider), catalog),
      };
    case DashboardWidget.resolution:
      final resolution = container.read(resolutionModeProvider);
      final catalog = container.read(dnsProviderCatalogProvider);
      final byId = {for (final provider in catalog) provider.id: provider};
      final endpoints = resolution.isSingle
          ? [
              endpointOfProvider(
                container.read(selectedProviderProvider),
                catalog,
              ),
            ]
          : [
              for (final id in container.read(raceProvidersProvider))
                if (byId[id] case final provider?)
                  '${provider.protocol.label} · ${provider.address}',
            ];
      return <String, Object?>{
        'kind': widget.name,
        'label': widget.label(l10n),
        'title': l10n.resolutionModeTitle,
        'modeLabel': resolution.label(l10n),
        'description': describeResolutionMode(resolution, l10n),
        'lines': endpoints.isEmpty
            ? <String>[l10n.resolutionNoProvider]
            : endpoints,
        'selected': resolution.storageValue,
        'options': [
          for (final option in ResolutionMode.values)
            {'id': option.storageValue, 'label': option.label(l10n)},
        ],
      };
    case DashboardWidget.status:
      final core = container.read(coreStateProvider);
      final stats = container.read(serviceStatsProvider);
      final primary = container.read(primaryProviderProvider);
      final mode = container.read(workModeProvider);
      return <String, Object?>{
        'kind': widget.name,
        'label': widget.label(l10n),
        'title': l10n.statusTitle,
        'running': core.isRunning,
        'chipLabel': core.label(l10n),
        'chipTone': switch (core) {
          CoreState.running => 'ok',
          CoreState.starting => 'idle',
          CoreState.failed => 'warn',
          CoreState.stopped => 'idle',
        },
        'uptime': core.isRunning ? stats.uptimeLabel : null,
        'cells': [
          {
            'label': l10n.statusActiveProvider,
            'value': primary?.name ?? l10n.statusNotSelected,
            'hint': primary?.address,
          },
          {
            'label': l10n.statusTodayQueries,
            'value': dashboardCount(stats.queries),
            'hint': mode.title(l10n),
          },
        ],
      };
    case DashboardWidget.networkSpeed:
      final series = container.read(speedSeriesProvider);
      final totals = container.read(trafficTotalsProvider).value;
      final colors = DashboardColors.of(context);
      final unsupported = series.unsupported;
      Map<String, Object?> tile({
        required String label,
        required List<double> values,
        required double rate,
        required double? total,
        required int glyph,
        required int color,
      }) {
        final parts = unsupported ? ('—', '') : _splitSpeed(dashboardBinaryBytes(rate));
        return <String, Object?>{
          'label': label,
          'glyph': glyph,
          'color': color,
          'value': parts.$1,
          'unit': parts.$2,
          'total': total == null
              ? l10n.speedTotalDash
              : l10n.speedTotalAccumulated(dashboardBinaryBytes(total)),
          'values': values,
        };
      }

      return <String, Object?>{
        'kind': widget.name,
        'label': widget.label(l10n),
        'title': l10n.speedTitle,
        'unsupported': unsupported,
        'noChannel': l10n.speedNoChannel,
        'tiles': [
          tile(
            label: l10n.speedUpload,
            values: series.upValues(),
            rate: series.last.up,
            total: totals?.up,
            glyph: TablerIcons.arrow_up.codePoint,
            color: colors.series2.toARGB32(),
          ),
          tile(
            label: l10n.speedDownload,
            values: series.downValues(),
            rate: series.last.down,
            total: totals?.down,
            glyph: TablerIcons.arrow_down.codePoint,
            color: Theme.of(context).colorScheme.primary.toARGB32(),
          ),
        ],
      };
    case DashboardWidget.siteLatency:
      final runner = container.read(homeSiteLatencyProvider);
      final sites = container.read(dashboardSitesProvider);
      if (!editing) {
        container.read(homeSiteLatencyProvider.notifier).autoProbe();
      }
      final primary = container.read(primaryProviderProvider);
      final measured = sites
          .where((site) => runner.results.containsKey(site.id))
          .length;
      final alive = sites
          .where((site) => runner.results[site.id]?.success ?? false)
          .length;
      final String verdict;
      String tone;
      if (runner.probing) {
        verdict = l10n.siteLatencyTesting;
        tone = 'idle';
      } else if (measured == 0) {
        verdict = l10n.siteLatencyNotTested;
        tone = 'idle';
      } else {
        verdict = l10n.siteLatencyAliveRatio(alive, sites.length);
        tone = alive == sites.length ? 'ok' : 'warn';
      }
      return <String, Object?>{
        'kind': widget.name,
        'label': widget.label(l10n),
        'title': l10n.siteLatencyTitle,
        'chipLabel': verdict,
        'chipTone': tone,
        'probing': runner.probing,
        'cells': [
          for (final target in sites)
            _siteCell(target, runner.results[target.id], runner.probing, l10n),
        ],
        'lastRun':
            '${l10n.siteLatencyLastRun(elapsedAgoLabel(runner.lastRunAt))}'
            '${primary == null ? '' : l10n.siteLatencyProviderSuffix(primary.name)}',
      };
    case DashboardWidget.memoryInfo:
      final memory = container.read(processMemoryProvider);
      final scheme = Theme.of(context).colorScheme;
      final colors = DashboardColors.of(context);
      final available = memory.available;
      final rest = (memory.totalPss - memory.javaHeap - memory.nativeHeap).clamp(
        0,
        memory.totalPss,
      );
      String legendValue(int value, {int? percentOf}) {
        if (!available) return '—';
        if (percentOf == null || percentOf <= 0) {
          return dashboardBinaryBytes(value);
        }
        return '${dashboardBinaryBytes(value)}'
            '（${(value * 100 / percentOf).toStringAsFixed(0)}%）';
      }

      return <String, Object?>{
        'kind': widget.name,
        'label': widget.label(l10n),
        'title': l10n.memoryTitle,
        'available': available,
        'pss': available ? dashboardBinaryBytes(memory.totalPss) : '—',
        'segments': [
          {'value': memory.javaHeap, 'color': scheme.primary.toARGB32()},
          {'value': memory.nativeHeap, 'color': colors.series2.toARGB32()},
          {'value': rest, 'color': colors.track.toARGB32()},
        ],
        'legends': [
          {
            'label': l10n.memoryJavaHeap,
            'value': legendValue(memory.javaHeap),
            'color': scheme.primary.toARGB32(),
          },
          {
            'label': l10n.memoryNativeHeap,
            'value': legendValue(memory.nativeHeap),
            'color': colors.series2.toARGB32(),
          },
          if (available && memory.systemTotal > 0)
            {
              'label': l10n.memorySystemAvailable,
              'value': legendValue(
                memory.systemAvail,
                percentOf: memory.systemTotal,
              ),
              'color': colors.track.toARGB32(),
            },
        ],
      };
    case DashboardWidget.intranetIp:
      final network = container.read(networkInfoProvider);
      final snapshot = network.asData?.value;
      final loading = network.isLoading;
      final mode = container.read(workModeProvider);
      final localIp = snapshot?.localIpv4 ?? '';
      final hasAddress = localIp.isNotEmpty;
      final gateway = snapshot?.gateway ?? '';
      final interfaceName = snapshot?.interfaceName ?? '';
      return <String, Object?>{
        'kind': widget.name,
        'label': widget.label(l10n),
        'title': l10n.intranetIpTitle,
        'hasAddress': hasAddress,
        'address': hasAddress
            ? localIp
            : (loading
                  ? l10n.intranetReading
                  : l10n.intranetNoActiveNetwork),
        'lanGlyph': (hasAddress ? TablerIcons.wifi : TablerIcons.wifi_off).codePoint,
        'lanTitle': l10n.intranetLanAccess,
        'lanHint': hasAddress
            ? l10n.intranetModeNotListening(mode.title(l10n))
            : l10n.intranetConnectHint,
        'interfaceLine': interfaceName.isEmpty
            ? null
            : '$interfaceName'
                  '${gateway.isEmpty ? '' : l10n.intranetGatewaySuffix(gateway)}',
      };
  }
}

Map<String, Object?> _siteCell(
  SiteLatencyTarget target,
  PingSummary? summary,
  bool probing,
  AppL10n l10n,
) {
  final icon = target.icon;
  final failed = summary != null && !summary.success;
  final pending = probing || summary == null;
  final status = switch (summary) {
    _ when probing => l10n.siteLatencyTesting,
    null => l10n.siteLatencyNotTested,
    final s when !s.success => l10n.commonFailed,
    final s => _latencyLabel(s, l10n),
  };
  final statusTone = probing || summary == null
      ? 'muted'
      : failed
      ? 'error'
      : 'success';
  final dotTone = pending
      ? 'outline'
      : failed
      ? 'error'
      : 'success';
  return <String, Object?>{
    'name': target.name,
    'host': target.host,
    'glyph': icon is TablerSiteIcon ? icon.icon.codePoint : null,
    'brandPath': icon is BrandSiteIcon ? icon.glyph.data : null,
    'status': status,
    'statusTone': statusTone,
    'dotTone': dotTone,
  };
}

String _latencyLabel(PingSummary summary, AppL10n l10n) {
  final avg = summary.avgMs;
  if (avg == null) return l10n.siteLatencyNoReply;
  final rounded = avg.round();
  return summary.measuredWithFallback ? '$rounded ms*' : '$rounded ms';
}

(String, String) _splitSpeed(String text) {
  final at = text.lastIndexOf(' ');
  return at < 0 ? (text, '') : (text.substring(0, at), text.substring(at + 1));
}

/// 首页的启动页：本页内容由原生 Activity 承载。
class HomeLauncherPage extends ConsumerStatefulWidget {
  const HomeLauncherPage({super.key});

  @override
  ConsumerState<HomeLauncherPage> createState() => _HomeLauncherPageState();
}

class _HomeLauncherPageState extends ConsumerState<HomeLauncherPage>
    with PageVisibilityMixin<HomeLauncherPage> {
  bool _dispatching = false;

  @override
  void onPageVisibilityChanged(bool visible) {
    if (!visible) return;
    if (ref.read(workModeProvider) == AppWorkMode.server) return;
    WidgetsBinding.instance.addPostFrameCallback((_) => _open());
  }

  Future<void> _open() async {
    if (_dispatching || !mounted) return;
    _dispatching = true;
    try {
      final container = ProviderScope.containerOf(context, listen: false);
      await container
          .read(tabPagesBridgeProvider)
          .open(homePayload(context, container));
    } finally {
      _dispatching = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    // 「服务器」模式的首页是另一套界面，仍由 Flutter 承载。
    if (ref.watch(workModeProvider) == AppWorkMode.server) {
      return const ServerLauncherPage();
    }
    return ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
  }
}

Map<String, Object?> _providerSheetPayload(
  BuildContext context,
  ProviderContainer container,
) {
  final l10n = context.l10n;
  final resolution = container.read(resolutionModeProvider);
  final raceIds = container.read(raceProvidersProvider);
  return <String, Object?>{
    'single': resolution.isSingle,
    'selectedId': container.read(selectedProviderProvider),
    'raceIds': [for (final id in raceIds) id],
    'providers': [
      for (final provider in container.read(visibleProvidersProvider))
        {
          'id': provider.id,
          'name': provider.name,
          'address': provider.address,
          'protocol': provider.protocol.label,
          'latency': provider.latencyMs >= 0
              ? providerLatencyLabel(provider)
              : null,
        },
    ],
    'protocols': [for (final protocol in ProviderProtocol.values) protocol.label],
    'routes': {
      'manage': HubPaths.providerManagement,
      'visibility': HubPaths.providerVisibility,
    },
    'strings': {
      'singleTitle': l10n.providerSheetSingleTitle,
      'raceTitle': l10n.providerSheetRaceTitle,
      'searchHint': l10n.providerSheetSearchHint,
      'noProviders': l10n.resolutionNoProviders,
      'noResults': UiLocalizations.of(context).noSearchResults,
      'actions': l10n.providerSheetActions,
      'manage': l10n.providerSheetManage,
      'visibility': l10n.providerSheetVisibility,
      'done': l10n.providerSheetDone,
      'minProviders': l10n.resolutionMinProviders,
      'raceHint': l10n.resolutionRaceHint(raceIds.length),
      'ready': l10n.resolutionReady,
      'pending': l10n.resolutionPending,
    },
  };
}
