library;

import 'dart:async';

import 'package:diting_android/data/native/log_pages_bridge.dart';
import 'package:diting_android/data/native/tab_pages_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/logs/logs_dashboard_payload.dart';
import 'package:diting_android/pages/logs/logs_subpage_payload.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:diting_android/ui/page_visibility.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// 「日志仪表盘」tab 的启动页：本页内容由原生 [LogDashboardActivity] 承载。
class LogsLauncherPage extends ConsumerStatefulWidget {
  const LogsLauncherPage({super.key});

  @override
  ConsumerState<LogsLauncherPage> createState() => _LogsLauncherPageState();
}

class _LogsLauncherPageState extends ConsumerState<LogsLauncherPage>
    with PageVisibilityMixin<LogsLauncherPage> {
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
      if (container.read(workModeProvider) != AppWorkMode.server) {
        unawaited(container.read(powerProvider.notifier).syncStatus());
      }
      final payload = await logsDashboardPayload(context, container);
      await container.read(tabPagesBridgeProvider).open(payload);
    } finally {
      _dispatching = false;
    }
  }

  @override
  Widget build(BuildContext context) =>
      ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
}

/// 独立路由 `/standalone/logs` 的启动页：打开带返回按钮的日志仪表盘 Activity。
class LogsStandaloneLauncherPage extends ConsumerStatefulWidget {
  const LogsStandaloneLauncherPage({super.key});

  @override
  ConsumerState<LogsStandaloneLauncherPage> createState() =>
      _LogsStandaloneLauncherPageState();
}

class _LogsStandaloneLauncherPageState
    extends ConsumerState<LogsStandaloneLauncherPage> {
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
    final payload = await logsDashboardPayload(context, container);
    await container.read(tabPagesBridgeProvider).open({
      ...payload,
      'standalone': true,
    });
  }

  @override
  void deactivate() {
    _opened = false;
    super.deactivate();
  }

  @override
  Widget build(BuildContext context) =>
      ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
}

/// 日志子页面（缓存表 / 竞速 / Bootstrap / 订阅拦截 / 命中排行）的启动页。
class LogsSubpageLauncherPage extends ConsumerStatefulWidget {
  const LogsSubpageLauncherPage({super.key, required this.screen});

  final String screen;

  @override
  ConsumerState<LogsSubpageLauncherPage> createState() =>
      _LogsSubpageLauncherPageState();
}

class _LogsSubpageLauncherPageState
    extends ConsumerState<LogsSubpageLauncherPage> {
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
      final container = ProviderScope.containerOf(context, listen: false);
      final payload = await logsSubpagePayload(
        context,
        container,
        widget.screen,
      );
      final method = switch (widget.screen) {
        'cache' => 'openCache',
        'race' => 'openRace',
        'bootstrap' => 'openBootstrap',
        'subscriptionStats' => 'openSubscriptionStats',
        'hitRanking' => 'openHitRanking',
        _ => '',
      };
      if (method.isEmpty) return;
      await container.read(logPagesBridgeProvider).open(method, payload);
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
