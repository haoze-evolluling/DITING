library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/diagnostics_bridge.dart';
import 'package:diting_android/data/native/tab_pages_bridge.dart';
import 'package:diting_android/data/native/dns_latency_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/routes/feature_routes.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:diting_android/routes/system_routes.dart';
import 'package:diting_android/state/diagnostics_providers.dart';
import 'package:diting_android/state/hub_settings_providers.dart';
import 'package:diting_android/state/network_diagnostics_providers.dart';
import 'package:diting_android/state/network_tools_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

final _toolMemory = <String, Map<String, Object?>>{};

Map<String, Object?> _memoryOf(String screen) =>
    _toolMemory.putIfAbsent(screen, () => <String, Object?>{});

Map<String, Object?> _toolStrings(BuildContext context) {
  final l10n = context.l10n;
  final ui = UiLocalizations.of(context);
  return {
    'titleMain': l10n.bottomBarNetworkTools,
    'toolOverviewTitle': l10n.toolOverviewTitle,
    'toolToolsSection': l10n.toolToolsSection,
    'hubDiagnostics': l10n.hubDiagnostics,
    'hubAiAnalysis': l10n.hubAiAnalysis,
    'toolSpeedTest': l10n.toolSpeedTest,
    'toolPing': l10n.toolPing,
    'toolDnsLookup': l10n.toolDnsLookup,
    'toolTraceroute': l10n.toolTraceroute,
    'dnsLeakSection': l10n.dnsLeakSection,
    'captiveSection': l10n.captiveSection,
    'devIpQuality': l10n.devIpQuality,
    'agentApiSettingsEntry': l10n.agentApiSettingsEntry,
    'agentApiEnabled': l10n.agentApiEnabled,
    'agentApiDisabled': l10n.agentApiDisabled,
    'toolRefreshInfo': l10n.toolRefreshInfo,
    'toolActiveInterface': l10n.toolActiveInterface,
    'toolLocalAddress': l10n.toolLocalAddress,
    'toolDnsServers': l10n.toolDnsServers,
    'toolCountUnit': l10n.toolCountUnit,
    'toolPhysicalProbe': l10n.toolPhysicalProbe,
    'toolInputHostOrIp': l10n.toolInputHostOrIp,
    'toolInputDomain': l10n.toolInputDomain,
    'toolPingSettings': l10n.toolPingSettings,
    'toolPingCount': l10n.toolPingCount,
    'toolPingCount4': l10n.toolPingCount4,
    'toolPingCount10': l10n.toolPingCount10,
    'toolViaTunnel': l10n.toolViaTunnel,
    'toolStartPing': l10n.toolStartPing,
    'toolPinging': l10n.toolPinging,
    'toolPingResults': l10n.toolPingResults,
    'toolNotRunTitle': l10n.toolNotRunTitle,
    'toolPingEmpty': l10n.toolPingEmpty,
    'toolPacketLoss': l10n.toolPacketLoss,
    'toolAvgLatency': l10n.toolAvgLatency,
    'toolJitter': l10n.toolJitter,
    'toolTarget': l10n.toolTarget,
    'toolResolvedAddress': l10n.toolResolvedAddress,
    'toolAddressFamily': l10n.toolAddressFamily,
    'toolSentReceived': l10n.toolSentReceived,
    'toolMinAvgMax': l10n.toolMinAvgMax,
    'toolPingFailed': l10n.toolPingFailed,
    'toolTcpFallback': l10n.toolTcpFallback,
    'toolPingReplies': l10n.toolPingReplies,
    'toolTimeout': l10n.toolTimeout,
    'toolDnsSettings': l10n.toolDnsSettings,
    'toolRecordType': l10n.toolRecordType,
    'toolDnsSystem': l10n.toolDnsSystem,
    'toolDnsCustom': l10n.toolDnsCustom,
    'toolCustomDnsHint': l10n.toolCustomDnsHint,
    'toolCustomDnsError': l10n.toolCustomDnsError,
    'toolStartQuery': l10n.toolStartQuery,
    'toolQuerying': l10n.toolQuerying,
    'toolDnsResults': l10n.toolDnsResults,
    'toolDnsEmpty': l10n.toolDnsEmpty,
    'toolElapsed': l10n.toolElapsed,
    'toolAnswerCount': l10n.toolAnswerCount,
    'toolAnswerSource': l10n.toolAnswerSource,
    'toolQueryDomain': l10n.toolQueryDomain,
    'toolDnsAnswers': l10n.toolDnsAnswers,
    'toolDnsNoAnswers': l10n.toolDnsNoAnswers,
    'toolTunnelEngine': l10n.toolTunnelEngine,
    'toolTraceSettings': l10n.toolTraceSettings,
    'toolTraceHops': l10n.toolTraceHops,
    'toolTraceHops15': l10n.toolTraceHops15,
    'toolTraceHops30': l10n.toolTraceHops30,
    'toolStartTrace': l10n.toolStartTrace,
    'toolTracing': l10n.toolTracing,
    'toolTraceResults': l10n.toolTraceResults,
    'toolTraceEmpty': l10n.toolTraceEmpty,
    'toolHopCount': l10n.toolHopCount,
    'toolResponded': l10n.toolResponded,
    'toolLastHopLatency': l10n.toolLastHopLatency,
    'toolTraceFailed': l10n.toolTraceFailed,
    'toolTraceCancelled': l10n.toolTraceCancelled,
    'toolNoResponse': l10n.toolNoResponse,
    'toolSpeedSettings': l10n.toolSpeedSettings,
    'toolSpeedDomainHint': l10n.toolSpeedDomainHint,
    'obsProtocol': l10n.obsProtocol,
    'toolNoProvidersBody': l10n.toolNoProvidersBody,
    'toolTestQueryTime': l10n.toolTestQueryTime,
    'toolSpeedRunning': l10n.toolSpeedRunning,
    'toolSpeedResults': l10n.toolSpeedResults,
    'toolSpeedEmptyTitle': l10n.toolSpeedEmptyTitle,
    'toolSpeedEmpty': l10n.toolSpeedEmpty,
    'toolSpeedChecking': l10n.toolSpeedChecking,
    'toolSpeedUnsupported': l10n.toolSpeedUnsupported,
    'toolFastest': l10n.toolFastest,
    'toolSpeedAvgElapsed': l10n.toolSpeedAvgElapsed,
    'toolSpeedSucceeded': l10n.toolSpeedSucceeded,
    'toolSpeedProviderResults': l10n.toolSpeedProviderResults,
    'toolCheckResults': l10n.toolCheckResults,
    'dnsLeakEmptyBody': l10n.dnsLeakEmptyBody,
    'dnsLeakRun': l10n.dnsLeakRun,
    'dnsLeakPass': l10n.dnsLeakPass,
    'dnsLeakLeak': l10n.dnsLeakLeak,
    'dnsLeakUnknown': l10n.dnsLeakUnknown,
    'dnsLeakReasonBypass': l10n.dnsLeakReasonBypass,
    'dnsLeakReasonProxied': l10n.dnsLeakReasonProxied,
    'dnsLeakReasonMismatch': l10n.dnsLeakReasonMismatch,
    'dnsLeakReasonPlaintext': l10n.dnsLeakReasonPlaintext,
    'dnsLeakReasonInsufficient': l10n.dnsLeakReasonInsufficient,
    'captiveEmptyBody': l10n.captiveEmptyBody,
    'captiveRun': l10n.captiveRun,
    'captiveOpen': l10n.captiveOpen,
    'captivePortal': l10n.captivePortal,
    'captiveUnknown': l10n.captiveUnknown,
    'captiveOpenPortal': l10n.captiveOpenPortal,
    'networkDiagnosticsFailed': l10n.networkDiagnosticsFailed,
    'search': ui.search,
    'noticeInfo': l10n.errorSeverityInfo,
    'noticeSuccess': l10n.commonSuccess,
    'noticeWarning': l10n.errorSeverityWarning,
    'noticeError': l10n.errorSeverityError,
    'gotIt': l10n.commonGotIt,
  };
}

String _dnsSourceLabel(BuildContext context, String source) => switch (source) {
  'upstream' => context.l10n.diagnosticsAnswerUpstream,
  'cache' => context.l10n.diagnosticsAnswerCache,
  'rewrite' => context.l10n.diagnosticsAnswerRewrite,
  'blocked' => context.l10n.diagnosticsAnswerBlocked,
  _ => context.l10n.diagnosticsAnswerFailed,
};

String _leakLabel(BuildContext context, String status) => switch (status) {
  'pass' => context.l10n.dnsLeakPass,
  'leak' => context.l10n.dnsLeakLeak,
  _ => context.l10n.dnsLeakUnknown,
};

String _leakReason(BuildContext context, String reason) => switch (reason) {
  'bypass_upstream' => context.l10n.dnsLeakReasonBypass,
  'proxied_without_identity' => context.l10n.dnsLeakReasonProxied,
  'exit_mismatch' => context.l10n.dnsLeakReasonMismatch,
  'plaintext_dns_egress' => context.l10n.dnsLeakReasonPlaintext,
  _ => context.l10n.dnsLeakReasonInsufficient,
};

String _captiveLabel(BuildContext context, String state) => switch (state) {
  'open' => context.l10n.captiveOpen,
  'portal' => context.l10n.captivePortal,
  _ => context.l10n.captiveUnknown,
};

String _msText(double? value) =>
    value == null ? '—' : '${value.toStringAsFixed(1)} ms';

Map<String, Object?> _pingResultPayload(
  BuildContext context,
  PingSummary result,
) {
  final l10n = context.l10n;
  final avgMs = result.avgMs;
  final jitterMs = result.jitterMs;
  return {
    'success': result.success,
    'lossText': result.lossPercent.toStringAsFixed(1),
    'lossZero': result.lossPercent == 0,
    'avgText': avgMs == null ? '—' : avgMs.toStringAsFixed(1),
    'avgUnit': avgMs == null ? null : 'ms',
    'jitterText': jitterMs == null ? '—' : jitterMs.toStringAsFixed(1),
    'jitterUnit': jitterMs == null ? null : 'ms',
    'target': result.target,
    'resolvedAddress': result.resolvedAddress ?? '—',
    'addressFamily': result.addressFamily ?? '—',
    'sentReceived': '${result.transmitted} / ${result.received}',
    'minAvgMax':
        '${_msText(result.minMs)} / ${_msText(result.avgMs)} / '
        '${_msText(result.maxMs)}',
    'message': result.success
        ? null
        : (result.message ?? l10n.toolPingFailed),
    'measuredWithFallback': result.measuredWithFallback,
    'fallbackText': l10n.toolTcpFallback,
    'replies': [
      for (final reply in result.replies)
        {
          'ok': reply.ok,
          'title': l10n.toolPacketN('${reply.sequence}'),
          'trailing': reply.ok
              ? _msText(reply.elapsedMs)
              : (reply.error ?? l10n.toolTimeout),
        },
    ],
  };
}

Map<String, Object?> _dnsResultPayload(
  BuildContext context,
  DnsLookupResult result, {
  required bool ipv4,
  required String serverLabel,
}) {
  final l10n = context.l10n;
  return {
    'elapsedText': result.elapsedMs.toStringAsFixed(1),
    'answerCount': '${result.answers.length}',
    'source': _dnsSourceLabel(context, result.source),
    'sourceFailed': result.error != null || result.source == 'blocked',
    'domain': result.domain,
    'recordTypeLabel': ipv4 ? 'A (IPv4)' : 'AAAA (IPv6)',
    'serverLabel': serverLabel,
    'error': result.error,
    'noAnswers': result.error == null,
    'noAnswersText': l10n.toolDnsNoAnswers,
    'answers': [
      for (final answer in result.answers)
        {
          'value': answer.value,
          'meta': '${answer.recordType} · TTL ${answer.ttl}s',
        },
    ],
  };
}

Map<String, Object?> _traceResultPayload(
  BuildContext context,
  TraceResult result,
  int maxHops,
) {
  final l10n = context.l10n;
  var responded = 0;
  double? lastHopMs;
  for (final hop in result.hops) {
    if (hop.responded) responded++;
    if (hop.elapsedMs != null) lastHopMs = hop.elapsedMs;
  }
  return {
    'hopCount': '${result.hops.length} / $maxHops',
    'responded': '$responded / ${result.hops.length}',
    'lastHopText': lastHopMs == null ? '—' : lastHopMs.toStringAsFixed(1),
    'lastHopUnit': lastHopMs == null ? null : 'ms',
    'target': result.target,
    'resolvedAddress': result.resolvedAddress ?? '—',
    'error': !result.success && !result.cancelled
        ? (result.message ?? l10n.toolTraceFailed)
        : null,
    'cancelled': result.cancelled,
    'cancelledText': l10n.toolTraceCancelled,
    'hops': [
      for (final hop in result.hops)
        {
          'rank': '${hop.hop}',
          'address': hop.address ?? '* * *',
          'responded': hop.responded,
          'reachedTarget': hop.reachedTarget,
          'trailing': hop.responded
              ? _msText(hop.elapsedMs)
              : l10n.toolNoResponse,
        },
    ],
  };
}

Map<String, Object?> _speedTestPayload(
  BuildContext context,
  ProviderContainer container,
) {
  final l10n = context.l10n;
  final protocols = container.read(latencyTestProtocolsProvider);
  final protocol = container.read(latencyProtocolProvider);
  final domain = container.read(latencyDomainProvider);
  final selected = container.read(latencySelectionProvider);
  final state = container.read(latencyTestProvider);
  final available = container.read(latencyTestAvailableProvider);
  final catalog = container.read(latencyTestCatalogProvider);
  final providers = [
    for (final spec in catalog)
      if (spec.protocol == protocol) spec,
  ];
  final unavailable = available.value == false || state.unavailable;
  final barMax = latencyBarMax(state.results);
  final successes = state.results.where((sample) => sample.success).toList();
  final successCount = successes.length;
  final fastestMs = successCount == 0 ? null : successes.first.elapsedMs;
  final avgMs = successCount == 0
      ? null
      : successes.fold<int>(0, (sum, sample) => sum + sample.elapsedMs) /
            successCount;
  final successColor = successCount == 0
      ? 'error'
      : successCount == state.results.length
      ? 'success'
      : 'warning';
  return {
    'title': l10n.toolSpeedTest,
    'availableLoading': available.isLoading,
    'unavailable': unavailable,
    'domain': domain,
    'protocol': protocol.wireValue,
    'protocols': [
      for (final item in protocols)
        {'value': item.wireValue, 'label': item.label},
    ],
    'providers': [
      for (final spec in providers)
        {
          'id': spec.id,
          'name': spec.name,
          'endpoint': latencyEndpointLabel(spec),
          'checked': selected.contains(spec.id),
        },
    ],
    'noProviders': providers.isEmpty,
    'noProvidersText': l10n.toolNoProviders(protocol.label),
    'running': state.running,
    'canRun': !unavailable && selected.isNotEmpty,
    'error': state.error,
    'showEmpty':
        !state.running &&
        state.results.isEmpty &&
        !unavailable &&
        state.error == null,
    'results': [
      for (final (index, sample) in state.results.indexed)
        {
          'rank': '${index + 1}',
          'providerName': sample.providerName,
          'protocolLabel': sample.protocol.label,
          'isFastest': index == 0 && sample.success,
          'success': sample.success,
          'elapsedText': '${sample.elapsedMs} ms',
          'share': barMax <= 0 ? 0.0 : sample.elapsedMs / barMax,
          'detail': sample.samplesMs.length > 1
              ? l10n.toolSampleCount(
                  sample.successRateLabel,
                  sample.samplesMs.map((ms) => '$ms ms').join(' / '),
                )
              : sample.successRateLabel,
          'failureText': l10n.toolAllFailed('${sample.attempts}'),
          'message': sample.message,
        },
    ],
    'hasStats': state.results.isNotEmpty,
    'fastestText': fastestMs == null ? '—' : '$fastestMs',
    'fastestUnit': fastestMs == null ? null : 'ms',
    'fastestHighlight': fastestMs != null,
    'avgText': avgMs == null ? '—' : avgMs.toStringAsFixed(1),
    'avgUnit': avgMs == null ? null : 'ms',
    'succeededText': '$successCount / ${state.results.length}',
    'successColor': successColor,
  };
}

Map<String, Object?> _leakPayload(
  BuildContext context,
  ProviderContainer container,
) {
  final state = container.read(networkDiagnosticsProvider);
  final leak = state.leak;
  return {
    'busy': state.leakBusy,
    'hasResult': leak != null,
    'isLeak': leak?.status == 'leak',
    'title': leak == null ? '' : _leakLabel(context, leak.status),
    'detail': leak == null ? '' : _leakReason(context, leak.reason),
    'error': state.error != null,
  };
}

Map<String, Object?> _captivePayload(
  BuildContext context,
  ProviderContainer container,
) {
  final state = container.read(networkDiagnosticsProvider);
  final captive = state.captive;
  return {
    'busy': state.captiveBusy,
    'hasResult': captive != null,
    'isPortal': captive?.state == 'portal',
    'title': captive == null ? '' : _captiveLabel(context, captive.state),
    'detail': captive?.portalUrl ?? '',
    'portalUrl': captive?.portalUrl,
    'error': state.error != null,
  };
}

Future<Map<String, Object?>> toolsPayload(
  BuildContext context,
  ProviderContainer container, {
  required String screen,
  bool standalone = false,
}) async {
  final l10n = context.l10n;
  final base = <String, Object?>{
    ...composePageChromePayload(context, container),
    ...tabDockPayload(container, context.l10n, 'tools'),
    'screen': screen,
    'standalone': standalone,
    'showBack': standalone,
    'strings': _toolStrings(context),
  };
  switch (screen) {
    case 'speedTest':
      return {
        ...base,
        ..._speedTestPayload(context, container),
      };
    case 'ping':
      final flags = container.read(networkToolFlagsProvider);
      final memory = _memoryOf('ping');
      return {
        ...base,
        'title': l10n.toolPing,
        'busy': memory['busy'] == true,
        'hostError': memory['hostError'],
        'viaTunnel': flags.pingViaTunnel,
        'viaTunnelKey': pingViaTunnelKey,
        'result': memory['result'],
      };
    case 'dnsLookup':
      final flags = container.read(networkToolFlagsProvider);
      final memory = _memoryOf('dnsLookup');
      return {
        ...base,
        'title': l10n.toolDnsLookup,
        'busy': memory['busy'] == true,
        'hostError': memory['hostError'],
        'viaTunnel': flags.dnsLookupViaTunnel,
        'viaTunnelKey': dnsLookupViaTunnelKey,
        'result': memory['result'],
      };
    case 'traceroute':
      final flags = container.read(networkToolFlagsProvider);
      final memory = _memoryOf('traceroute');
      return {
        ...base,
        'title': l10n.toolTraceroute,
        'busy': memory['busy'] == true,
        'hostError': memory['hostError'],
        'viaTunnel': flags.tracerouteViaTunnel,
        'viaTunnelKey': tracerouteViaTunnelKey,
        'result': memory['result'],
      };
    case 'dnsLeak':
      return {
        ...base,
        'title': l10n.dnsLeakSection,
        ..._leakPayload(context, container),
      };
    case 'captivePortal':
      return {
        ...base,
        'title': l10n.captiveSection,
        ..._captivePayload(context, container),
      };
    default:
      NetworkInfoSnapshot? info;
      try {
        info = await container.read(networkInfoProvider.future);
      } catch (_) {
        info = null;
      }
      final hasAddress = info?.localIpv4.isNotEmpty ?? false;
      final hasDns = info?.dnsServers.isNotEmpty ?? false;
      final agentEnabled = container.read(agentApiProvider).enabled;
      final interfaceLabel = info == null
          ? '—'
          : info.interfaceName.isEmpty
          ? l10n.diagnosticsNoActiveNetwork
          : info.interfaceName;
      return {
        ...base,
        'title': l10n.bottomBarNetworkTools,
        'overview': {
          'interfaceValue': interfaceLabel,
          'interfaceWarning': info?.vpnActive == true,
          'addressValue': hasAddress ? info!.localIpv4 : '—',
          'dnsValue': hasDns ? '${info!.dnsServers.length}' : '—',
          'dnsUnit': hasDns ? l10n.toolCountUnit : null,
          'probeText': info != null && info.privateDns != 'off'
              ? l10n.toolPrivateDnsProbe(info.privateDns)
              : l10n.toolPhysicalProbe,
        },
        'sections': [
          {
            'title': l10n.toolToolsSection,
            'items': [
              {
                'glyph': TablerIcons.gauge.codePoint,
                'title': l10n.toolSpeedTest,
                'screen': 'speedTest',
              },
              {
                'glyph': TablerIcons.topology_star.codePoint,
                'title': l10n.toolPing,
                'screen': 'ping',
              },
              {
                'glyph': TablerIcons.server_2.codePoint,
                'title': l10n.toolDnsLookup,
                'screen': 'dnsLookup',
              },
              {
                'glyph': TablerIcons.arrows_split.codePoint,
                'title': l10n.toolTraceroute,
                'screen': 'traceroute',
              },
            ],
          },
          {
            'title': l10n.hubDiagnostics,
            'items': [
              {
                'glyph': TablerIcons.shield_lock.codePoint,
                'title': l10n.dnsLeakSection,
                'screen': 'dnsLeak',
              },
              {
                'glyph': TablerIcons.wifi.codePoint,
                'title': l10n.captiveSection,
                'screen': 'captivePortal',
              },
              {
                'glyph': TablerIcons.target.codePoint,
                'title': l10n.devIpQuality,
                'route': SystemPaths.ipQuality,
              },
            ],
          },
          {
            'title': l10n.hubAiAnalysis,
            'items': [
              {
                'glyph': TablerIcons.sparkles.codePoint,
                'title': l10n.agentApiSettingsEntry,
                'subtitle': agentEnabled
                    ? l10n.agentApiEnabled
                    : l10n.agentApiDisabled,
                'route': HubPaths.agentApi,
              },
            ],
          },
        ],
      };
  }
}

Future<Map<String, Object?>> handleToolsAction(
  BuildContext context,
  ProviderContainer container,
  String screen,
  String action,
  Map<String, Object?> args,
) async {
  switch (action) {
    case 'refreshInfo':
      container.invalidate(networkInfoProvider);
      return const {'ok': true};
    case 'setFlag':
      final key = args['key'] as String? ?? '';
      final value = args['value'] == true;
      if (key.isNotEmpty) {
        container
            .read(legacyPrefsStoreProvider)
            .putBool(networkToolsContainer, key, value);
        container.read(legacySettingsRevisionProvider.notifier).bump();
      }
      return const {'ok': true};
    case 'runPing':
      {
        final memory = _memoryOf('ping');
        final resolved = resolveProbeHost(args['target'] as String? ?? '');
        if (resolved.error != null) {
          memory['hostError'] = resolved.error;
          return const {'ok': true};
        }
        final count = (args['count'] as num?)?.toInt() ?? 4;
        memory['busy'] = true;
        memory['hostError'] = null;
        memory['result'] = null;
        try {
          final summary = await container
              .read(diagnosticsRunnerProvider)
              .ping(resolved.host, count: count);
          memory['result'] = _pingResultPayload(context, summary);
        } catch (error) {
          memory['result'] = _pingResultPayload(
            context,
            PingSummary(
              target: resolved.host,
              transmitted: 0,
              received: 0,
              lossPercent: 100,
              success: false,
              message: '$error',
            ),
          );
        } finally {
          memory['busy'] = false;
        }
        return const {'ok': true};
      }
    case 'runDnsLookup':
      {
        final memory = _memoryOf('dnsLookup');
        final resolved = resolveProbeHost(args['domain'] as String? ?? '');
        if (resolved.error != null) {
          memory['hostError'] = resolved.error;
          return const {'ok': true};
        }
        final ipv4 = args['ipv4'] != false;
        final viaTunnel = container
            .read(networkToolFlagsProvider)
            .dnsLookupViaTunnel;
        final serverMode = args['serverMode'] as String? ?? 'system';
        final customServer = (args['server'] as String? ?? '').trim();
        final server = !viaTunnel && serverMode == 'custom'
            ? customServer
            : null;
        if (server != null && server.isEmpty) {
          memory['hostError'] = context.l10n.toolCustomDnsError;
          return const {'ok': true};
        }
        memory['busy'] = true;
        memory['hostError'] = null;
        memory['result'] = null;
        try {
          final result = await container
              .read(diagnosticsRunnerProvider)
              .lookupDns(
                resolved.host,
                viaTunnel: viaTunnel,
                ipv4: ipv4,
                server: server,
              );
          final serverLabel = viaTunnel
              ? context.l10n.toolTunnelEngine
              : serverMode == 'custom'
              ? customServer
              : context.l10n.toolDnsSystem;
          memory['result'] = _dnsResultPayload(
            context,
            result,
            ipv4: ipv4,
            serverLabel: serverLabel,
          );
        } catch (error) {
          memory['result'] = _dnsResultPayload(
            context,
            DnsLookupResult(
              domain: resolved.host,
              source: 'error',
              answers: const [],
              elapsedMs: 0,
              error: '$error',
            ),
            ipv4: ipv4,
            serverLabel: viaTunnel
                ? context.l10n.toolTunnelEngine
                : context.l10n.toolDnsSystem,
          );
        } finally {
          memory['busy'] = false;
        }
        return const {'ok': true};
      }
    case 'runTraceroute':
      {
        final memory = _memoryOf('traceroute');
        final resolved = resolveProbeHost(args['target'] as String? ?? '');
        if (resolved.error != null) {
          memory['hostError'] = resolved.error;
          return const {'ok': true};
        }
        final maxHops = (args['maxHops'] as num?)?.toInt() ?? 15;
        memory['busy'] = true;
        memory['hostError'] = null;
        memory['result'] = null;
        try {
          final result = await container
              .read(diagnosticsRunnerProvider)
              .traceRoute(resolved.host, maxHops: maxHops);
          memory['result'] = _traceResultPayload(context, result, maxHops);
        } catch (error) {
          memory['result'] = _traceResultPayload(
            context,
            TraceResult(
              target: resolved.host,
              hops: const [],
              success: false,
              message: '$error',
            ),
            maxHops,
          );
        } finally {
          memory['busy'] = false;
        }
        return const {'ok': true};
      }
    case 'setSpeedDomain':
      container
          .read(latencyDomainProvider.notifier)
          .setDomain(args['value'] as String? ?? '');
      return const {'ok': true};
    case 'setSpeedProtocol':
      final wire = args['value'] as String? ?? '';
      final protocol = DnsLatencyProtocol.fromWire(wire);
      if (protocol != null) {
        container.read(latencyProtocolProvider.notifier).select(protocol);
      }
      return const {'ok': true};
    case 'toggleProvider':
      final id = args['id'] as String? ?? '';
      if (id.isNotEmpty) {
        container.read(latencySelectionProvider.notifier).toggle(id);
      }
      return const {'ok': true};
    case 'runSpeedTest':
      await container.read(latencyTestProvider.notifier).run();
      final error = container.read(latencyTestProvider).error;
      return {
        'ok': true,
        if (error != null) 'message': error,
      };
    case 'runLeakCheck':
      await container.read(networkDiagnosticsProvider.notifier).runLeakCheck();
      return const {'ok': true};
    case 'runCaptiveCheck':
      await container
          .read(networkDiagnosticsProvider.notifier)
          .runCaptiveCheck();
      return const {'ok': true};
    default:
      return const {'ok': false};
  }
}

@pragma('vm:entry-point')
Object? _unused = ToolPaths.ping;
