library;

import 'dart:convert';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/network_pages_bridge.dart';
import 'package:diting_android/data/vpn/dns_config_builder.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 「连接限速」页已重构为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/networkpages/`。
///
/// Flutter 侧只负责把主题、字号缩放、字体、本地化文案与预设服务商快照交给原生并
/// 启动该 Activity；参数读写与运行中热应用由原生侧直接完成。
Map<String, Object?> connectionRateLimitPayload(
  BuildContext context,
  ProviderContainer container,
) {
  final l10n = context.l10n;
  final providers = [
    for (final provider in defaultDnsProviders(l10n))
      {
        'id': provider.id,
        'name': provider.name,
        'protocol': provider.protocol.storageValue,
        'url': provider.url,
        'host': provider.host,
        'port': provider.port,
      },
  ];
  final bootstrap = [
    for (final entry in defaultBootstrapEntries(l10n))
      {'id': entry.id, 'name': entry.name, 'ip': entry.ip},
  ];
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'title': l10n.connectionRateLimitTitle,
    'sectionSwitch': l10n.connectionRateLimitSectionSwitch,
    'sectionParameters': l10n.connectionRateLimitSectionParameters,
    'enable': l10n.connectionRateLimitEnable,
    'rate': l10n.connectionRateLimitRate,
    'burst': l10n.connectionRateLimitBurst,
    'notifModeSingle': l10n.notifModeSingle,
    'notifModeSmart': l10n.notifModeSmart,
    'notifModeParallel': l10n.notifModeParallel,
    'notifModeBackup': l10n.notifModeBackup,
    'notifRunningModeTemplate': l10n
        .notifRunningMode('{mode}', 123456789)
        .replaceAll('123456789', '{count}'),
    'notifRunningProviderTemplate': l10n.notifRunningProvider('{name}'),
    'stateRunning': l10n.stateRunning,
    'presetProviders': jsonEncode(providers),
    'presetBootstrap': jsonEncode(bootstrap),
    'noticeError': l10n.errorSeverityError,
    'gotIt': l10n.commonGotIt,
  };
}

/// 启动「连接限速」Activity。
Future<void> openConnectionRateLimit(BuildContext context) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(networkPagesBridgeProvider)
      .openRateLimit(connectionRateLimitPayload(context, container));
}
