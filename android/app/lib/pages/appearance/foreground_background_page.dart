library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/foreground_background_bridge.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

const _routeCountSentinel = 987654321;

/// 「前后台行为」及其子页面已重构为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/foregroundbackground/`。
///
/// Flutter 侧只负责下发主题、字号、字体与本地化文案；开关、IPv6 模式与路由列表
/// 直接由原生侧读写 SharedPreferences。
Map<String, Object?> foregroundBackgroundPayload(
  BuildContext context,
  ProviderContainer container, {
  String initialScreen = 'main',
}) {
  final l10n = context.l10n;
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'initialScreen': initialScreen,
    'title': l10n.foregroundTitle,
    'startupSection': l10n.foregroundStartupSection,
    'bootAutoStartTitle': l10n.settingsBootAutoStartTitle,
    'autoStartTitle': l10n.settingsAutoStartTitle,
    'vpnWatchdogTitle': l10n.settingsVpnWatchdogTitle,
    'routingSection': l10n.foregroundRouting,
    'bypassLan': l10n.foregroundBypassLan,
    'backgroundPermissionsSection': l10n.foregroundBackgroundPermissions,
    'hideFromRecents': l10n.foregroundHide,
    'ignoreBattery': l10n.foregroundIgnoreBattery,
    'ipv6ModeTitle': l10n.ipv6ModeTitle,
    'ipv6ModeSection': l10n.ipv6ModeSectionTitle,
    'ipv6ModeIpv4': l10n.ipv6ModeIpv4,
    'ipv6ModeAuto': l10n.ipv6ModeAuto,
    'ipv6ModeIpv6': l10n.ipv6ModeIpv6,
    'routeIncludeTitle': l10n.routeIncludeTitle,
    'routeExcludeTitle': l10n.routeExcludeTitle,
    'routeIncludeAll': l10n.routeIncludeAll,
    'routeCidrCountTemplate': l10n
        .routeCidrCount(_routeCountSentinel)
        .replaceFirst('$_routeCountSentinel', '{count}'),
    'routeCidrAddTitle': l10n.routeCidrAddTitle,
    'routeCidrLabel': l10n.routeCidrLabel,
    'routeCidrHint': l10n.routeCidrHint,
    'routeCidrInvalid': l10n.routeCidrInvalid,
    'routeCidrDuplicate': l10n.routeCidrDuplicate,
    'routeCidrEmpty': l10n.routeCidrEmpty,
    'configCancel': l10n.configCancel,
    'commonCancel': l10n.commonCancel,
    'commonSave': l10n.commonSave,
    'commonDelete': l10n.commonDelete,
  };
}

/// 启动「前后台行为」Activity；`initialScreen` 支持 `main` / `ipv6` / `routeInclude` / `routeExclude`。
Future<void> openForegroundBackground(
  BuildContext context, {
  String initialScreen = 'main',
}) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(foregroundBackgroundBridgeProvider)
      .open(
        foregroundBackgroundPayload(
          context,
          container,
          initialScreen: initialScreen,
        ),
      );
}
