import 'package:diting_android/app/app.dart';
import 'package:diting_android/data/server/server_client.dart';
import 'package:diting_android/data/server/server_runtime_models.dart';
import 'package:diting_android/routes/branches.dart';
import 'package:diting_android/routes/feature_routes.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../support/fake_server_client.dart';
import '../support/test_hooks.dart';

void main() {
  installGlobalTestHooks();

  Future<void> pumpServer(
    WidgetTester tester,
    String route, {
    ServerClient? client,
    Size size = const Size(412, 915),
    bool server = true,
  }) async {
    tester.view.physicalSize = size * 2;
    tester.view.devicePixelRatio = 2;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          ...appTestOverrides(serverClient: client),
          if (server) workModeProvider.overrideWith(_ServerMode.new),
        ],
        child: DitingApp(initialLocation: route),
      ),
    );
    await tester.pump();
    await tester.pumpAndSettle();
  }

  testWidgets('服务器模式的配置中心复用普通功能中心', (tester) async {
    await pumpServer(tester, Routes.hub);

    expect(find.text('功能中心'), findsWidgets);
    expect(find.text('DNS 解析'), findsWidgets);
    expect(find.text('解析服务商'), findsWidgets);
    expect(find.text('解析策略'), findsOneWidget);
    expect(find.text('服务器设置'), findsOneWidget);
    expect(find.text('配置中心'), findsNothing);
  });

  testWidgets('普通模式不显示服务器设置模块', (tester) async {
    await pumpServer(tester, Routes.hub, server: false);

    expect(find.text('解析服务商'), findsWidgets);
    expect(find.text('服务器设置'), findsNothing);
  });

  testWidgets('服务器模式的日志页复用普通日志仪表盘', (tester) async {
    await pumpServer(tester, Routes.logs);

    expect(find.text('日志仪表盘'), findsWidgets);
    expect(find.text('清空查询日志'), findsNothing);
  });

  testWidgets('服务器模式的其他设置只保留普通设置内容', (tester) async {
    await pumpServer(tester, Routes.settings);

    expect(find.text('其他设置'), findsOneWidget);
    expect(find.text('监听'), findsNothing);
    expect(find.text('Root 模式'), findsNothing);
  });

  testWidgets('功能中心的服务器设置模块包含监听与启动保活', (tester) async {
    await pumpServer(tester, Routes.hub);

    await tester.tap(find.text('服务器设置'));
    await tester.pumpAndSettle();

    expect(find.text('监听'), findsOneWidget);
    expect(find.text('Root 模式'), findsOneWidget);

    final scrollable = find.byType(Scrollable).first;
    await tester.scrollUntilVisible(
      find.text('启动与保活'),
      320,
      scrollable: scrollable,
    );
    expect(find.text('开机自启动'), findsOneWidget);
    expect(find.text('异常退出自动重启'), findsOneWidget);
  });

  testWidgets('服务器设置模块修改 Root 模式会写回监听配置', (tester) async {
    final client = FakeServerClient();
    await pumpServer(tester, ServerPaths.settings, client: client);

    await tester.tap(find.text('Root 模式'));
    await tester.pumpAndSettle();

    final saved = await client.getConfig();
    expect(saved.listen.root, isFalse);
  });

  testWidgets('服务器首页保留运行状态，快捷入口跳转普通页面', (tester) async {
    final client = FakeServerClient(
      status: ServerStatus(
        running: true,
        root: false,
        port: 1053,
        addresses: const ['192.168.1.23:1053'],
        startedAt: DateTime.now().subtract(const Duration(minutes: 75)),
      ),
      stats: const ServerStats(
        queries: 1200,
        blocked: 240,
        cached: 600,
        forwarded: 960,
        averageResponseMs: 8,
        blockedRate: 0.2,
        cacheHitRate: 0.5,
      ),
    );
    await pumpServer(tester, Routes.home, client: client);

    expect(find.text('谛听 · DNS 服务'), findsOneWidget);
    expect(find.text('运行状态'), findsOneWidget);
    expect(find.text('正在监听'), findsOneWidget);
    expect(find.text('快捷操作'), findsOneWidget);

    await tester.tap(find.text('调度与缓存'));
    await tester.pumpAndSettle();
    expect(find.text('解析模式'), findsWidgets);
  });

  testWidgets('服务器首页状态卡进入服务器设置模块', (tester) async {
    await pumpServer(tester, Routes.home);

    await tester.tap(find.text('运行状态'));
    await tester.pumpAndSettle();

    expect(find.text('服务器设置'), findsWidgets);
    expect(find.text('监听'), findsOneWidget);
    expect(find.text('Root 模式'), findsOneWidget);
  });

  testWidgets('服务器模式的订阅页面复用普通实现', (tester) async {
    await pumpServer(tester, Routes.subscriptions);
    expect(find.text('订阅'), findsWidgets);
  });

  testWidgets('服务器首页仍保留工作模式切换入口', (tester) async {
    await pumpServer(tester, Routes.home);

    expect(find.byTooltip('切换工作模式'), findsOneWidget);
  });
}

class _ServerMode extends WorkModeNotifier {
  @override
  AppWorkMode build() => AppWorkMode.server;
}
