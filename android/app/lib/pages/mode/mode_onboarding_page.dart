library;

import 'dart:convert';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/mode_pages_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 「使用向导」页已重构为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/modepages/`。
///
/// Flutter 侧只负责把主题、字号缩放、字体、本地化文案与各模式的上手要点组装成
/// 界面快照并启动该 Activity；权限状态与请求由原生侧直接完成。
Map<String, Object?> modeOnboardingPayload(
  BuildContext context,
  ProviderContainer container, {
  bool? showBack,
}) {
  final l10n = context.l10n;
  final modes = <Map<String, Object?>>[
    for (final mode in AppWorkMode.values)
      <String, Object?>{
        'key': mode.storageValue,
        'title': mode.title(l10n),
        'chosenTitle': l10n.onboardingChosen(mode.title(l10n)),
        'summary': mode.summary(l10n),
        'glyph': switch (mode) {
          AppWorkMode.normal => 'stack2',
          AppWorkMode.express => 'bolt',
          AppWorkMode.server => 'server2',
        },
        'tips': switch (mode) {
          AppWorkMode.normal => [
            l10n.onboardingTipNormal1,
            l10n.onboardingTipNormal2,
            l10n.onboardingTipNormal3,
          ],
          AppWorkMode.express => [
            l10n.onboardingTipExpress1,
            l10n.onboardingTipExpress2,
            l10n.onboardingTipExpress3,
          ],
          AppWorkMode.server => [
            l10n.onboardingTipServer1,
            l10n.onboardingTipServer2,
            l10n.onboardingTipServer3,
          ],
        },
        'vpnBody': switch (mode) {
          AppWorkMode.normal => l10n.permVpnNormalBody,
          AppWorkMode.express => l10n.permVpnExpressBody,
          AppWorkMode.server => '',
        },
        'hasVpn': mode != AppWorkMode.server,
      },
  ];
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'showBack': ?showBack,
    'title': l10n.onboardingTitle,
    'skip': l10n.onboardingSkip,
    'prev': l10n.onboardingPrev,
    'next': l10n.onboardingNext,
    'start': l10n.onboardingStart,
    'changeable': l10n.onboardingChangeable,
    'changeableBody': l10n.onboardingChangeableBody,
    'sharedRules': l10n.onboardingSharedRules,
    'sharedRulesBody': l10n.onboardingSharedRulesBody,
    'exclusive': l10n.onboardingExclusive,
    'exclusiveBody': l10n.onboardingExclusiveBody,
    'permNeeded': l10n.permNeeded,
    'permAllLocal': l10n.permAllLocal,
    'permGrantedCountTemplate': l10n.permGrantedCount('{granted}', '{total}'),
    'permVpn': l10n.permVpn,
    'permRequired': l10n.permRequired,
    'permNotification': l10n.permNotification,
    'permNotificationBody': l10n.permNotificationBody,
    'permAppList': l10n.permAppList,
    'permOptional': l10n.permOptional,
    'permAppListBody': l10n.permAppListBody,
    'permBattery': l10n.permBattery,
    'permBatteryBody': l10n.permBatteryBody,
    'permVpnNormalBody': l10n.permVpnNormalBody,
    'permVpnExpressBody': l10n.permVpnExpressBody,
    'permGrant': l10n.permGrant,
    'permGranted': l10n.permGranted,
    'permDenied': l10n.permDenied,
    'permUnknown': l10n.permUnknown,
    'permStillDeniedTemplate': l10n.permStillDenied('{name}'),
    'ready': l10n.onboardingReady,
    'readyBody': l10n.onboardingReadyBody,
    'tipIndexTemplate': l10n.onboardingTipIndex('{index}'),
    'noticeInfo': l10n.errorSeverityInfo,
    'noticeSuccess': l10n.commonSuccess,
    'noticeWarning': l10n.errorSeverityWarning,
    'noticeError': l10n.errorSeverityError,
    'gotIt': l10n.commonGotIt,
    'modes': jsonEncode(modes),
  };
}

/// 启动「使用向导」Activity。
Future<void> openModeOnboarding(BuildContext context, {bool? showBack}) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(modePagesBridgeProvider)
      .openModeOnboarding(modeOnboardingPayload(context, container, showBack: showBack));
}

/// 启动重定向到「使用向导」时的宿主页：立即打开原生 Activity，
/// 原生侧完成或返回后依据偏好同步结果重新分发。
class ModeOnboardingLauncherPage extends ConsumerStatefulWidget {
  const ModeOnboardingLauncherPage({super.key});

  @override
  ConsumerState<ModeOnboardingLauncherPage> createState() =>
      _ModeOnboardingLauncherPageState();
}

class _ModeOnboardingLauncherPageState
    extends ConsumerState<ModeOnboardingLauncherPage> {
  bool _dispatching = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _dispatch());
  }

  Future<void> _dispatch() async {
    if (_dispatching || !mounted) return;
    _dispatching = true;
    try {
      if (ref.read(onboardingProvider)) {
        if (mounted) context.go('/');
        return;
      }
      await openModeOnboarding(context, showBack: false);
    } finally {
      _dispatching = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(nativePrefsSyncProvider, (_, _) => _dispatch());
    return ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
  }
}
