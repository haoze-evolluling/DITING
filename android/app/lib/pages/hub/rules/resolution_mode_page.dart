library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/dns_pages_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// 「解析策略」及其模式配置子页已迁移为独立的 Android Activity
/// （Kotlin + Jetpack Compose），界面代码见
/// `android/app/src/main/kotlin/com/haoze/diting/dnspages/`。
Map<String, Object?> dnsResolutionPayload(
  BuildContext context,
  ProviderContainer container, {
  String? modeId,
}) {
  final l10n = context.l10n;
  String count(String Function(int) build) =>
      build(123456789).replaceAll('123456789', '{count}');
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    ...dnsPagesPresetPayload(l10n),
    'modeId': ?modeId,
    'title': l10n.resolutionModeTitle,
    'modeTitle': l10n.resolutionModeTitle,
    'modeSingle': l10n.resolutionModeSingle,
    'modeSmart': l10n.resolutionModeSmart,
    'modeParallel': l10n.resolutionModeParallel,
    'modePrimaryBackup': l10n.resolutionModePrimaryBackup,
    'currentSection': l10n.resolutionCurrentSection,
    'builtinSection': l10n.resolutionBuiltinSection,
    'builtinProtocol': l10n.resolutionBuiltinProtocol,
    'configSection': l10n.resolutionConfigSection,
    'notConfigured': l10n.resolutionNotConfigured,
    'providerCount': count(l10n.resolutionProviderCount),
    'minProviders': l10n.resolutionMinProviders,
    'singleHint': l10n.resolutionSingleHint,
    'raceHint': count(l10n.resolutionRaceHint),
    'ready': l10n.resolutionReady,
    'pending': l10n.resolutionPending,
    'sectionSingle': l10n.resolutionSectionSingle,
    'sectionSmart': l10n.resolutionSectionSmart,
    'sectionParallel': l10n.resolutionSectionParallel,
    'sectionBackup': l10n.resolutionSectionBackup,
    'noProviders': l10n.resolutionNoProviders,
    'moveUp': l10n.resolutionMoveUp,
    'moveDown': l10n.resolutionMoveDown,
    'moduleMore': l10n.hubModuleMore,
    'dns64Title': l10n.dns64Title,
    'notifModeSingle': l10n.notifModeSingle,
    'notifModeSmart': l10n.notifModeSmart,
    'notifModeParallel': l10n.notifModeParallel,
    'notifModeBackup': l10n.notifModeBackup,
    'notifRunningMode': l10n
        .notifRunningMode('{mode}', 123456789)
        .replaceAll('123456789', '{count}'),
    'notifRunningProvider': l10n.notifRunningProvider('{name}'),
    'stateRunning': l10n.stateRunning,
    'noticeInfo': l10n.errorSeverityInfo,
    'noticeSuccess': l10n.commonSuccess,
    'noticeWarning': l10n.errorSeverityWarning,
    'noticeError': l10n.errorSeverityError,
    'gotIt': l10n.commonGotIt,
  };
}

/// 启动「解析策略」Activity；传入 [modeId] 时直接进入对应模式的配置子页。
Future<void> openDnsResolution(
  BuildContext context, {
  String? modeId,
}) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(dnsPagesBridgeProvider)
      .open(
        'openResolution',
        dnsResolutionPayload(context, container, modeId: modeId),
      );
}

/// 通过路由进入「解析策略」时的宿主页：立即打开原生 Activity，返回 Flutter 后收起当前路由。
class DnsResolutionLauncherPage extends ConsumerStatefulWidget {
  const DnsResolutionLauncherPage({super.key, this.modeId});

  final String? modeId;

  @override
  ConsumerState<DnsResolutionLauncherPage> createState() =>
      _DnsResolutionLauncherPageState();
}

class _DnsResolutionLauncherPageState
    extends ConsumerState<DnsResolutionLauncherPage> {
  bool _dispatched = false;
  bool _opened = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _open());
  }

  Future<void> _open() async {
    if (_dispatched || !mounted) return;
    _dispatched = true;
    try {
      _opened = true;
      await openDnsResolution(context, modeId: widget.modeId);
    } finally {
      _dispatched = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(nativePrefsSyncProvider, (_, _) {
      if (!mounted || !_opened) return;
      _opened = false;
      if (context.canPop()) {
        context.pop();
      } else {
        context.go('/');
      }
    });
    return ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
  }
}
