library;

import 'dart:math' as math;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/error_presenter.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/tab_pages_bridge.dart';
import 'package:diting_android/data/server/server_launch_models.dart';
import 'package:diting_android/data/server/server_models.dart';
import 'package:diting_android/data/server/server_runtime_models.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:diting_android/state/server_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

String _serverCount(int value) {
  if (value >= 1000000) return '${(value / 1000000).toStringAsFixed(1)}M';
  if (value >= 10000) return '${(value / 1000).toStringAsFixed(1)}K';
  return '$value';
}

String _serverPercent(double value) =>
    '${(value * 100).clamp(0, 100).toStringAsFixed(1)}%';

String _serverMs(double value) =>
    '${value.toStringAsFixed(value < 10 ? 1 : 0)} ms';

String _powerState(ServerStatus status) {
  if (status.stopping) return 'stopping';
  if (status.running || status.restarting) return 'running';
  if (status.starting) return 'starting';
  if (status.error != null) return 'error';
  return 'stopped';
}

String _uptimeLabel(Duration uptime, AppL10n l10n) {
  final hours = uptime.inHours;
  final minutes = uptime.inMinutes % 60;
  final seconds = uptime.inSeconds % 60;
  if (hours > 0) {
    return '${l10n.durationHours(hours)}${l10n.durationMinutes(minutes)}';
  }
  if (minutes > 0) {
    return '${l10n.durationMinutes(minutes)}${l10n.durationSeconds(seconds)}';
  }
  return l10n.durationSeconds(seconds);
}

String? _uptimeText(ServerStatus status, AppL10n l10n) {
  final started = status.startedAt;
  if (!status.running || started == null) return null;
  final elapsed = DateTime.now().difference(started);
  return _uptimeLabel(elapsed.isNegative ? Duration.zero : elapsed, l10n);
}

Map<String, Object?> _serverStrings(BuildContext context) {
  final l10n = context.l10n;
  return {
    'homeTitleServer': l10n.homeTitleServer,
    'switchWorkMode': l10n.homeSwitchWorkMode,
    'serverRetry': l10n.serverRetry,
    'serverRetryPort1053': l10n.serverRetryPort1053,
    'serverStop': l10n.serverStop,
    'serverStart': l10n.serverStart,
    'serverStarting': l10n.serverStarting,
    'serverStopping': l10n.stateStopping,
    'serverStatusTitle': l10n.serverStatusTitle,
    'serverUptime': l10n.serverUptime,
    'serverRootMode': l10n.serverRootMode,
    'serverNonRootMode': l10n.serverNonRootMode,
    'serverLocalTakeoverChip': l10n.serverLocalTakeoverChip,
    'serverLocalIpv6BypassChip': l10n.serverLocalIpv6BypassChip,
    'serverListening': l10n.serverListening,
    'serverStopped': l10n.serverStopped,
    'serverRestarting': l10n.serverRestarting,
    'serverUpstreamShort': l10n.serverUpstreamShort(0),
    'serverFilterOn': l10n.serverFilterOn,
    'serverFilterOff': l10n.serverFilterOff,
    'serverCacheEntriesShort': l10n.serverCacheEntriesShort(0),
    'serverClientHint': l10n.serverClientHint(0),
    'serverQuickActions': l10n.serverQuickActions,
    'serverUpstream': l10n.serverUpstream,
    'serverUpstreamRequired': l10n.serverUpstreamRequired,
    'serverFilterTitle': l10n.serverFilterTitle,
    'serverLogsTitle': l10n.serverLogsTitle,
    'serverLogDays': l10n.serverLogDays(0),
    'serverOverviewTitle': l10n.serverOverviewTitle,
    'serverLast24Hours': l10n.serverLast24Hours,
    'serverQueries': l10n.serverQueries,
    'serverBlocked': l10n.serverBlocked,
    'serverAllowed': l10n.serverAllowed,
    'serverBlockRate': l10n.serverBlockRate,
    'serverAverageLatency': l10n.serverAverageLatency,
    'serverAverageLatencyHint': l10n.serverAverageLatencyHint,
    'serverCacheEfficiency': l10n.serverCacheEfficiency,
    'serverNoStatistics': l10n.serverNoStatistics,
    'serverLogEmptyBody': l10n.serverLogEmptyBody,
    'serverCacheHit': l10n.serverCacheHit,
    'serverLogCached': l10n.serverLogCached,
    'serverCacheForwarded': l10n.serverCacheForwarded,
    'serverCacheErrors': l10n.serverCacheErrors,
    'serverTopDomainsTitle': l10n.serverTopDomainsTitle,
    'serverTopClientsTitle': l10n.serverTopClientsTitle,
    'serverNoRanking': l10n.serverNoRanking,
    'serverSettingsTitle': l10n.serverSettingsTitle,
    'serverSettingsListen': l10n.serverSettingsListen,
    'serverSettingsRoot': l10n.serverSettingsRoot,
    'serverSettingsRootRunning': l10n.serverSettingsRootRunning,
    'serverSettingsRootBody': l10n.serverSettingsRootBody,
    'serverSettingsLocalTakeover': l10n.serverSettingsLocalTakeover,
    'serverSettingsLocalNeedsRoot': l10n.serverSettingsLocalNeedsRoot,
    'serverSettingsLocalIpv6Bypass': l10n.serverSettingsLocalIpv6Bypass,
    'serverSettingsLocalRunning': l10n.serverSettingsLocalRunning,
    'serverSettingsLocalBody': l10n.serverSettingsLocalBody,
    'serverSettingsBlockDot': l10n.serverSettingsBlockDot,
    'serverPort': l10n.serverPort,
    'serverSettingsProbeRoot': l10n.serverSettingsProbeRoot,
    'serverSettingsLaunch': l10n.serverSettingsLaunch,
    'serverSettingsBootAutoStart': l10n.serverSettingsBootAutoStart,
    'serverSettingsAutoRestart': l10n.serverSettingsAutoRestart,
    'serverSettingsRuntime': l10n.serverSettingsRuntime,
    'serverSettingsPid': l10n.serverSettingsPid,
    'serverSettingsAddresses': l10n.serverSettingsAddresses,
    'serverSettingsNotRunning': l10n.serverSettingsNotRunning,
    'serverSettingsStartedAt': l10n.serverSettingsStartedAt,
    'serverRootAvailable': l10n.serverRootAvailable,
    'serverRootDenied': l10n.serverRootDenied,
    'commonSaved': l10n.commonSaved,
    'serverSettingsRootRestartHint': l10n.serverSettingsRootRestartHint,
    'serverDiagnosticsFailed': l10n.networkDiagnosticsFailed,
    'noticeInfo': l10n.errorSeverityInfo,
    'noticeSuccess': l10n.commonSuccess,
    'noticeWarning': l10n.errorSeverityWarning,
    'noticeError': l10n.errorSeverityError,
    'gotIt': l10n.commonGotIt,
  };
}

Map<String, Object?> _rankPayload(List<ServerNameCount> items) {
  if (items.isEmpty) return {'items': []};
  final maxCount = items.map((item) => item.count).reduce(math.max);
  return {
    'items': [
      for (final (index, item) in items.indexed)
        {
          'rank': index + 1,
          'name': item.name,
          'countText': _serverCount(item.count),
          'progress': maxCount == 0 ? 0.0 : item.count / maxCount,
        },
    ],
  };
}

Map<String, Object?> _homePayload(
  BuildContext context,
  ProviderContainer container,
) {
  final l10n = context.l10n;
  final async = container.read(serverControllerProvider);
  final value = async.value;
  if (value == null) {
    return {
      'loading': true,
      'error': async.hasError
          ? presentAppError(async.error!, domain: 'SY', source: 'server')
          : null,
    };
  }
  final status = value.status;
  final config = value.config;
  final stats = value.stats;
  final running = status.running;
  final address = status.addresses.isEmpty
      ? '0.0.0.0:${status.port}'
      : status.addresses.join('  ·  ');
  final stateText = running
      ? l10n.serverListening
      : status.stopping
      ? l10n.stateStopping
      : status.restarting
      ? l10n.serverRestarting
      : status.starting
      ? l10n.serverStarting
      : l10n.serverStopped;
  final dotColor = running
      ? 'success'
      : status.isBusy || status.restarting
      ? 'warning'
      : status.error != null
      ? 'error'
      : 'onSurfaceVariant';
  final errorText = status.error != null && !status.restarting
      ? presentAppError(status.error!, domain: 'SY', source: 'server_runtime')
      : null;
  final allowed = (stats.queries - stats.blocked).clamp(0, stats.queries);
  final power = _powerState(status);
  return {
    'loading': false,
    'error': null,
    'statusError': errorText,
    'canFallback1053': status.root && status.error?.contains('53') == true,
    'power': {
      'state': power,
      'running': running || status.restarting,
      'busy': status.isBusy || status.restarting,
      'label': status.stopping
          ? l10n.stateStopping
          : status.starting
          ? l10n.serverStarting
          : running
          ? l10n.serverStop
          : l10n.serverStart,
      'runningLabel': l10n.serverStop,
      'stoppedLabel': l10n.serverStart,
      'busyLabel': status.stopping
          ? l10n.stateStopping
          : l10n.serverStarting,
    },
    'status': {
      'stateText': stateText,
      'dotColor': dotColor,
      'running': running,
      'root': status.root,
      'rootModeText': status.root
          ? l10n.serverRootMode
          : l10n.serverNonRootMode,
      'localTakeover': status.localTakeover,
      'localTakeoverText': l10n.serverLocalTakeoverChip,
      'pid': status.pid,
      'hasPid': running && status.pid > 0,
      'address': address,
      'uptimeText': _uptimeText(status, l10n),
      'pills': [
        {
          'label': l10n.serverUpstreamShort(config.upstream.providers.length),
          'glyph': TablerIcons.cloud_upload.codePoint,
          'tone': 'primary',
        },
        {
          'label': config.filter.enabled
              ? l10n.serverFilterOn
              : l10n.serverFilterOff,
          'glyph': TablerIcons.shield.codePoint,
          'tone': config.filter.enabled ? 'primary' : 'muted',
        },
        {
          'label': l10n.serverCacheEntriesShort(config.cache.maxEntries),
          'glyph': TablerIcons.database.codePoint,
          'tone': 'muted',
        },
        if (status.localTakeover && status.localTakeoverIpv6Bypass)
          {
            'label': l10n.serverLocalIpv6BypassChip,
            'glyph': TablerIcons.alert_triangle.codePoint,
            'tone': 'warning',
          },
      ],
      'hint': l10n.serverClientHint(status.port),
    },
    'quickActions': [
      {
        'glyph': TablerIcons.cloud_upload.codePoint,
        'title': l10n.serverUpstream,
        'subtitle': config.upstream.providers.isEmpty
            ? l10n.serverUpstreamRequired
            : l10n.serverUpstreamShort(config.upstream.providers.length),
        'route': HubPaths.resolution,
      },
      {
        'glyph': TablerIcons.filter.codePoint,
        'title': l10n.serverFilterTitle,
        'subtitle': config.filter.enabled
            ? l10n.serverFilterOn
            : l10n.serverFilterOff,
        'route': HubPaths.ruleControl,
      },
      {
        'glyph': TablerIcons.logs.codePoint,
        'title': l10n.serverLogsTitle,
        'subtitle': l10n.serverLogDays(config.queryLog.retentionDays),
        'route': HubPaths.logRetention,
      },
    ],
    'requestStats': [
      {
        'glyph': TablerIcons.server_2.codePoint,
        'label': l10n.serverQueries,
        'value': _serverCount(stats.queries),
        'hint': '${l10n.serverCacheHit} ${_serverPercent(stats.cacheHitRate)}',
        'color': 'primary',
      },
      {
        'glyph': TablerIcons.ban.codePoint,
        'label': l10n.serverBlocked,
        'value': _serverCount(stats.blocked),
        'hint': '${l10n.serverAllowed} ${_serverCount(allowed)}',
        'color': 'muted',
      },
      {
        'glyph': TablerIcons.shield.codePoint,
        'label': l10n.serverBlockRate,
        'value': _serverPercent(stats.blockedRate),
        'hint': '${_serverCount(stats.blocked)} / ${_serverCount(stats.queries)}',
        'color': 'primary',
      },
      {
        'glyph': TablerIcons.clock.codePoint,
        'label': l10n.serverAverageLatency,
        'value': _serverMs(stats.averageResponseMs),
        'hint': l10n.serverAverageLatencyHint,
        'color': 'muted',
      },
    ],
    'cache': {
      'empty': stats.queries == 0,
      'hitRateText': _serverPercent(stats.cacheHitRate),
      'cachedQueriesText':
          '${_serverCount(stats.cached)} / ${_serverCount(stats.queries)}',
      'cachedText': _serverCount(stats.cached),
      'forwardedText': _serverCount(stats.forwarded),
      'errorsText': _serverCount(stats.errors),
      'hasErrors': stats.errors > 0,
    },
    'topDomains': _rankPayload(stats.topDomains.take(5).toList()),
    'topClients': _rankPayload(stats.topClients.take(5).toList()),
  };
}

Map<String, Object?> _settingsPayload(
  BuildContext context,
  ProviderContainer container,
) {
  final l10n = context.l10n;
  final snapshot = container.read(serverControllerProvider).value;
  if (snapshot == null) {
    return {'loading': true, 'error': null};
  }
  final config = snapshot.config;
  final status = snapshot.status;
  final launch =
      container.read(serverLaunchSettingsProvider).value ??
      const ServerLaunchSettings();
  final port = status.running ? status.port : (config.listen.root ? 53 : 1053);
  final active = status.active;
  String two(int part) => part.toString().padLeft(2, '0');
  final started = status.startedAt;
  return {
    'loading': false,
    'error': null,
    'listen': {
      'root': config.listen.root,
      'rootSubtitle': active
          ? l10n.serverSettingsRootRunning
          : l10n.serverSettingsRootBody,
      'localTakeover': config.listen.localTakeover,
      'localSubtitle': !config.listen.root
          ? l10n.serverSettingsLocalNeedsRoot
          : status.localTakeover && status.localTakeoverIpv6Bypass
          ? l10n.serverSettingsLocalIpv6Bypass
          : status.active
          ? l10n.serverSettingsLocalRunning
          : l10n.serverSettingsLocalBody,
      'blockDot': config.listen.blockDot,
      'blockDotEnabled': config.listen.localTakeover,
      'port': '$port',
    },
    'launch': {
      'autoStart': launch.autoStart,
      'autoRestart': launch.autoRestart,
      'enabled': container.read(serverLaunchSettingsProvider).hasValue,
    },
    'runtime': {
      'pid': status.running && status.pid > 0 ? '${status.pid}' : '—',
      'addresses': status.addresses.isEmpty
          ? l10n.serverSettingsNotRunning
          : status.addresses.join('  ·  '),
      'startedAt': started == null
          ? '—'
          : '${started.year}-${two(started.month)}-${two(started.day)} '
                '${two(started.hour)}:${two(started.minute)}',
    },
  };
}

Future<Map<String, Object?>> serverPagePayload(
  BuildContext context,
  ProviderContainer container, {
  required String screen,
  bool standalone = false,
}) async {
  try {
    await container.read(serverControllerProvider.future);
  } catch (_) {
    // 错误通过 provider 状态传给界面。
  }
  if (screen == 'settings') {
    try {
      await container.read(serverLaunchSettingsProvider.future);
    } catch (_) {}
  }
  final l10n = context.l10n;
  final dockPayload = tabDockPayload(container, l10n, 'home');
  final dockList = (dockPayload['dock'] as List<Object?>?)
      ?.where((entry) =>
          container.read(workModeProvider) != AppWorkMode.server ||
          entry is! Map<String, Object?> ||
          entry['key'] != 'traffic')
      .toList();
  final base = <String, Object?>{
    ...composePageChromePayload(context, container),
    ...dockPayload,
    if (dockList != null) 'dock': dockList,
    'screen': screen,
    'standalone': standalone,
    'showBack': standalone || screen != 'home',
    'title': screen == 'settings'
        ? l10n.serverSettingsTitle
        : l10n.homeTitleServer,
    'strings': _serverStrings(context),
  };
  if (screen == 'settings') {
    return {...base, ..._settingsPayload(context, container)};
  }
  return {...base, ..._homePayload(context, container)};
}

Future<Map<String, Object?>> handleServerAction(
  BuildContext context,
  ProviderContainer container,
  String screen,
  String action,
  Map<String, Object?> args,
) async {
  final l10n = context.l10n;
  switch (action) {
    case 'refreshLive':
      try {
        final snapshot = container.read(serverControllerProvider).value;
        if (snapshot != null && snapshot.status.running) {
          await container
              .read(serverControllerProvider.notifier)
              .refreshLive();
        }
      } catch (_) {}
      return const {'ok': true};
    case 'refresh':
      try {
        await container.read(serverControllerProvider.notifier).refresh();
      } catch (error) {
        return {
          'ok': true,
          'message': presentAppError(error, domain: 'SY', source: 'server'),
        };
      }
      return const {'ok': true};
    case 'startServer':
      final preferRoot = args['preferRoot'] != false;
      try {
        final controller = container.read(serverControllerProvider.notifier);
        final snapshot = container.read(serverControllerProvider).value;
        await controller.start(
          preferRoot: args.containsKey('preferRoot')
              ? preferRoot
              : (snapshot?.config.listen.root ?? true),
        );
      } catch (error) {
        return {
          'ok': true,
          'message': presentAppError(error, domain: 'SY', source: 'server'),
        };
      }
      return const {'ok': true};
    case 'stopServer':
      try {
        await container.read(serverControllerProvider.notifier).stop();
      } catch (error) {
        return {
          'ok': true,
          'message': presentAppError(error, domain: 'SY', source: 'server'),
        };
      }
      return const {'ok': true};
    case 'saveListen':
      {
        final config = container.read(serverControllerProvider).value?.config;
        if (config == null) return const {'ok': true};
        final status = container
            .read(serverControllerProvider)
            .value!
            .status;
        final nextRoot = args['root'] is bool
            ? args['root'] == true
            : config.listen.root;
        final nextLocal = nextRoot
            ? (args['localTakeover'] is bool
                  ? args['localTakeover'] == true
                  : config.listen.localTakeover)
            : false;
        final nextBlockDot = args['blockDot'] is bool
            ? args['blockDot'] == true
            : config.listen.blockDot;
        try {
          await container
              .read(serverControllerProvider.notifier)
              .saveConfig(
                config.copyWith(
                  listen: ServerListenConfig(
                    port: nextRoot ? 53 : 1053,
                    bindAddress: config.listen.bindAddress,
                    root: nextRoot,
                    lan: true,
                    localTakeover: nextLocal,
                    blockDot: nextBlockDot,
                  ),
                ),
              );
          return {
            'ok': true,
            'message': status.active
                ? l10n.serverSettingsRootRestartHint
                : l10n.commonSaved,
          };
        } catch (error) {
          return {
            'ok': true,
            'message': presentAppError(error, domain: 'SY', source: 'server'),
          };
        }
      }
    case 'saveLaunch':
      {
        final current =
            container.read(serverLaunchSettingsProvider).value ??
            const ServerLaunchSettings();
        final next = current.copyWith(
          autoStart: args['autoStart'] is bool
              ? args['autoStart'] == true
              : current.autoStart,
          autoRestart: args['autoRestart'] is bool
              ? args['autoRestart'] == true
              : current.autoRestart,
        );
        try {
          await container
              .read(serverLaunchSettingsProvider.notifier)
              .save(next);
          return {'ok': true, 'message': l10n.commonSaved};
        } catch (error) {
          return {
            'ok': true,
            'message': presentAppError(error, domain: 'SY', source: 'server'),
          };
        }
      }
    case 'probeRoot':
      try {
        final result = await container.read(serverClientProvider).probeRoot();
        return {
          'ok': true,
          'message': result.available
              ? l10n.serverRootAvailable
              : l10n.serverRootUnavailable(
                  result.message.isEmpty
                      ? l10n.serverRootDenied
                      : result.message,
                ),
        };
      } catch (error) {
        return {
          'ok': true,
          'message': presentAppError(error, domain: 'SY', source: 'server'),
        };
      }
    default:
      return const {'ok': false};
  }
}
