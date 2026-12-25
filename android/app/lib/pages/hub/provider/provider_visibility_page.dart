library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/dns_pages_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// 「服务显示」页已迁移为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/dnspages/`。
Map<String, Object?> providerVisibilityPayload(
  BuildContext context,
  ProviderContainer container,
) {
  final l10n = context.l10n;
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    ...dnsPagesPresetPayload(l10n),
    'title': l10n.providerVisibilityTitle,
    'protocol': l10n.providerVisibilityProtocol('{protocol}'),
    'all': l10n.providerVisibilityAll('{protocol}'),
    'none': l10n.providerVisibilityNone,
    'allOn': l10n.providerVisibilityAllOn,
    'count': l10n.providerVisibilityCount('{count}'),
  };
}

/// 启动「服务显示」Activity。
Future<void> openProviderVisibility(BuildContext context) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(dnsPagesBridgeProvider)
      .open('openVisibility', providerVisibilityPayload(context, container));
}

/// 通过路由进入「服务显示」时的宿主页：立即打开原生 Activity，返回 Flutter 后收起当前路由。
class ProviderVisibilityLauncherPage extends ConsumerStatefulWidget {
  const ProviderVisibilityLauncherPage({super.key});

  @override
  ConsumerState<ProviderVisibilityLauncherPage> createState() =>
      _ProviderVisibilityLauncherPageState();
}

class _ProviderVisibilityLauncherPageState
    extends ConsumerState<ProviderVisibilityLauncherPage> {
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
      await openProviderVisibility(context);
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
