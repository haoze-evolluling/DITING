library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/network_pages_bridge.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 「连接监控」页已重构为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/networkpages/`。
///
/// Flutter 侧只负责把主题、字号缩放、字体与本地化文案组装成界面快照并启动该
/// Activity；连接快照与汇总统计由原生侧直接完成。
Map<String, Object?> connectionMonitorPayload(
  BuildContext context,
  ProviderContainer container,
) {
  final l10n = context.l10n;
  final statTemplate = l10n
      .appInsightsStat(123456789, 987654321, '__BYTES__')
      .replaceAll('123456789', '{connections}')
      .replaceAll('987654321', '{blocked}')
      .replaceAll('__BYTES__', '{bytes}');
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'title': l10n.flowTitle,
    'liveTab': l10n.flowLiveTab,
    'insightsTab': l10n.appInsightsTitle,
    'refresh': l10n.flowRefresh,
    'appsSection': l10n.flowAppsSection,
    'reports': l10n.appInsightsReports,
    'noDomains': l10n.appInsightsNoDomains,
    'statTemplate': statTemplate,
    'statusActive': l10n.flowStatusActive,
    'statusFailed': l10n.flowStatusFailed,
    'statusClosed': l10n.flowStatusClosed,
  };
}

/// 启动「连接监控」Activity。
Future<void> openConnectionMonitor(BuildContext context) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(networkPagesBridgeProvider)
      .openConnectionMonitor(connectionMonitorPayload(context, container));
}
