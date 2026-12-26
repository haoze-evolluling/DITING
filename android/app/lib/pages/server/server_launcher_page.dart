library;

import 'package:diting_android/data/native/root_pages_bridge.dart';
import 'package:diting_android/pages/server/server_payload.dart';
import 'package:diting_android/ui/page_visibility.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

/// 「服务器」模式首页与服务器设置页已迁移为独立的 Android Activity
/// （Kotlin + Jetpack Compose），界面代码见
/// `android/app/src/main/kotlin/com/haoze/diting/server/`。
class ServerLauncherPage extends ConsumerStatefulWidget {
  const ServerLauncherPage({
    super.key,
    this.initialScreen = 'home',
    this.standalone = false,
  });

  final String initialScreen;
  final bool standalone;

  @override
  ConsumerState<ServerLauncherPage> createState() => _ServerLauncherPageState();
}

class _ServerLauncherPageState extends ConsumerState<ServerLauncherPage>
    with PageVisibilityMixin<ServerLauncherPage> {
  bool _dispatching = false;

  @override
  void onPageVisibilityChanged(bool visible) {
    if (!visible) return;
    WidgetsBinding.instance.addPostFrameCallback((_) => _open());
  }

  Future<void> _open() async {
    if (_dispatching || !mounted) return;
    _dispatching = true;
    try {
      final container = ProviderScope.containerOf(context, listen: false);
      final payload = await serverPagePayload(
        context,
        container,
        screen: widget.initialScreen,
        standalone: widget.standalone || widget.initialScreen != 'home',
      );
      await container.read(rootPagesBridgeProvider).open('openServer', payload);
    } finally {
      _dispatching = false;
    }
  }

  @override
  Widget build(BuildContext context) =>
      ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
}

/// 独立路由 `/server/settings` 的启动页。
class ServerSettingsLauncherPage extends ConsumerStatefulWidget {
  const ServerSettingsLauncherPage({super.key});

  @override
  ConsumerState<ServerSettingsLauncherPage> createState() =>
      _ServerSettingsLauncherPageState();
}

class _ServerSettingsLauncherPageState
    extends ConsumerState<ServerSettingsLauncherPage> {
  bool _opened = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _open());
  }

  Future<void> _open() async {
    if (_opened || !mounted) return;
    _opened = true;
    final container = ProviderScope.containerOf(context, listen: false);
    final payload = await serverPagePayload(
      context,
      container,
      screen: 'settings',
      standalone: true,
    );
    await container.read(rootPagesBridgeProvider).open('openServer', payload);
  }

  @override
  Widget build(BuildContext context) =>
      ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
}

/// 启动服务器页面（首页 / 设置页）的原生 Activity。
Future<void> openServerPage(
  BuildContext context, {
  String screen = 'home',
  bool standalone = false,
}) async {
  final container = ProviderScope.containerOf(context, listen: false);
  final payload = await serverPagePayload(
    context,
    container,
    screen: screen,
    standalone: standalone || screen != 'home',
  );
  await container.read(rootPagesBridgeProvider).open('openServer', payload);
}
