library;

import 'dart:async';

import 'package:diting_android/data/native/root_pages_bridge.dart';
import 'package:diting_android/pages/tools/tools_payload.dart';
import 'package:diting_android/ui/page_visibility.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// 启动网络工具箱页面（及其子页面）的原生 Activity。
Future<void> openToolsPage(
  BuildContext context, {
  String screen = 'main',
  bool standalone = false,
}) async {
  final container = ProviderScope.containerOf(context, listen: false);
  final payload = await toolsPayload(
    context,
    container,
    screen: screen,
    standalone: standalone || screen != 'main',
  );
  await container.read(rootPagesBridgeProvider).open('openTools', payload);
}

/// 「网络工具箱」页及其子页面已迁移为独立的 Android Activity
/// （Kotlin + Jetpack Compose），界面代码见
/// `android/app/src/main/kotlin/com/haoze/diting/tools/`。
class ToolsLauncherPage extends ConsumerStatefulWidget {
  const ToolsLauncherPage({
    super.key,
    this.initialScreen = 'main',
    this.standalone = false,
  });

  final String initialScreen;
  final bool standalone;

  @override
  ConsumerState<ToolsLauncherPage> createState() => _ToolsLauncherPageState();
}

class _ToolsLauncherPageState extends ConsumerState<ToolsLauncherPage>
    with PageVisibilityMixin<ToolsLauncherPage> {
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
      await openToolsPage(
        context,
        screen: widget.initialScreen,
        standalone: widget.standalone,
      );
    } finally {
      _dispatching = false;
    }
  }

  @override
  Widget build(BuildContext context) =>
      ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
}

/// 独立路由 `/standalone/tools` 的启动页。
class ToolsStandaloneLauncherPage extends ConsumerStatefulWidget {
  const ToolsStandaloneLauncherPage({super.key});

  @override
  ConsumerState<ToolsStandaloneLauncherPage> createState() =>
      _ToolsStandaloneLauncherPageState();
}

class _ToolsStandaloneLauncherPageState
    extends ConsumerState<ToolsStandaloneLauncherPage> {
  bool _opened = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _open());
  }

  Future<void> _open() async {
    if (_opened || !mounted) return;
    _opened = true;
    unawaited(openToolsPage(context, standalone: true));
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && context.canPop()) context.pop();
    });
  }

  @override
  Widget build(BuildContext context) =>
      ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
}
