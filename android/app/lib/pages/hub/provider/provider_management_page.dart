library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/dns_pages_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// 「解析服务商（服务商管理 / 服务商编辑）」已迁移为独立的 Android Activity
/// （Kotlin + Jetpack Compose），界面代码见
/// `android/app/src/main/kotlin/com/haoze/diting/dnspages/`。
///
/// Flutter 侧只负责把主题快照、本地化文案与预设服务商清单下发给原生；
/// 服务商目录、选择状态与解析策略参数均由原生侧直接读写 SharedPreferences。
Map<String, Object?> dnsProviderManagementPayload(
  BuildContext context,
  ProviderContainer container,
) {
  final l10n = context.l10n;
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    ...dnsPagesPresetPayload(l10n),
    'title': l10n.providerMgmtTitle,
    'addTooltip': l10n.providerMgmtAdd,
    'current': l10n.providerMgmtCurrent,
    'notConfigured': l10n.resolutionNotConfigured,
    'custom': l10n.providerMgmtCustom,
    'builtin': l10n.providerMgmtBuiltin,
    'emptyCustom': l10n.providerMgmtEmptyCustom,
    'emptyCustomSubtitle': l10n.providerMgmtEmptyCustomSubtitle,
    'moduleMore': l10n.hubModuleMore,
    'bootstrap': l10n.hubBootstrap,
    'deleteTitle': l10n.providerMgmtDeleteTitle,
    'deleteBody': l10n.providerMgmtDeleteBody('{name}'),
    'cancel': l10n.uiCancel,
    'delete': l10n.commonDelete,
    'edit': l10n.commonEdit,
    'addTitle': l10n.providerMgmtAdd,
    'editTitle': l10n.providerMgmtEditTitle,
    'protocol': l10n.obsProtocol,
    'name': l10n.commonName,
    'dohAddressLabel': l10n.providerMgmtDohAddressLabel,
    'addressLabel': l10n.providerMgmtAddressLabel,
    'portLabel': l10n.providerMgmtPortLabel,
    'nameRequired': l10n.providerMgmtNameRequired,
    'dohRequired': l10n.providerMgmtDohRequired,
    'addressRequired': l10n.providerMgmtAddressRequired,
    'portRange': l10n.providerMgmtPortRange,
    'probeTooltip': l10n.providerMgmtProbeTooltip,
    'probeOk': l10n
        .providerMgmtProbeOk(123456789)
        .replaceAll('123456789', '{ms}'),
    'probeFailed': l10n.providerMgmtProbeFailed('{message}'),
    'probeNoResponse': l10n.providerMgmtProbeNoResponse,
    'unsupported': l10n.dnsLatencyUnsupported,
    'save': l10n.commonSave,
  };
}

/// 启动「解析服务商」Activity。
Future<void> openDnsProviderManagement(BuildContext context) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(dnsPagesBridgeProvider)
      .open('openProviders', dnsProviderManagementPayload(context, container));
}

/// 通过路由进入「解析服务商」时的宿主页：立即打开原生 Activity，返回 Flutter 后收起当前路由。
class DnsProviderManagementLauncherPage extends ConsumerStatefulWidget {
  const DnsProviderManagementLauncherPage({super.key});

  @override
  ConsumerState<DnsProviderManagementLauncherPage> createState() =>
      _DnsProviderManagementLauncherPageState();
}

class _DnsProviderManagementLauncherPageState
    extends ConsumerState<DnsProviderManagementLauncherPage> {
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
      await openDnsProviderManagement(context);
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
