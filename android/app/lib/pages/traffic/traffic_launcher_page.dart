library;

import 'package:diting_android/data/native/root_pages_bridge.dart';
import 'package:diting_android/pages/traffic/traffic_payload.dart';
import 'package:diting_android/ui/page_visibility.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

/// 「应用流量」页（含流量总量 / 全部记录子页）已迁移为独立的 Android Activity
/// （Kotlin + Jetpack Compose），界面代码见
/// `android/app/src/main/kotlin/com/haoze/diting/traffic/`。
class TrafficLauncherPage extends ConsumerStatefulWidget {
  const TrafficLauncherPage({super.key, this.standalone = false});

  final bool standalone;

  @override
  ConsumerState<TrafficLauncherPage> createState() =>
      _TrafficLauncherPageState();
}

class _TrafficLauncherPageState extends ConsumerState<TrafficLauncherPage>
    with PageVisibilityMixin<TrafficLauncherPage> {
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
      final payload = await trafficPayload(
        context,
        container,
        screen: 'main',
        standalone: widget.standalone,
      );
      await container
          .read(rootPagesBridgeProvider)
          .open('openTraffic', payload);
    } finally {
      _dispatching = false;
    }
  }

  @override
  Widget build(BuildContext context) =>
      ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
}

/// 独立路由 `/standalone/traffic` 的启动页。
class TrafficStandaloneLauncherPage extends ConsumerStatefulWidget {
  const TrafficStandaloneLauncherPage({super.key});

  @override
  ConsumerState<TrafficStandaloneLauncherPage> createState() =>
      _TrafficStandaloneLauncherPageState();
}

class _TrafficStandaloneLauncherPageState
    extends ConsumerState<TrafficStandaloneLauncherPage> {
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
    final payload = await trafficPayload(
      context,
      container,
      screen: 'main',
      standalone: true,
    );
    await container.read(rootPagesBridgeProvider).open('openTraffic', payload);
  }

  @override
  Widget build(BuildContext context) =>
      ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
}
