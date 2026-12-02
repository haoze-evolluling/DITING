import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/app.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/data/vpn/vpn_bridge.dart';
import 'package:diting_android/pages/about/about_page.dart';
import 'package:diting_android/pages/home/dashboard/cards/network_speed_card.dart';
import 'package:diting_android/pages/home/dashboard/cards/traffic_monitor_card.dart';
import 'package:diting_android/pages/home/dashboard/dashboard_board.dart';
import 'package:diting_android/pages/home/dashboard/detail/network_speed_detail_page.dart';
import 'package:diting_android/pages/home/widgets/home_power_button.dart';
import 'package:diting_android/pages/hub/feature_hub/feature_hub_page.dart';
import 'package:diting_android/pages/settings/settings_page.dart';
import 'package:diting_android/pages/system/unknown_route_page.dart';
import 'package:diting_android/pages/tools/tools_page.dart';
import 'package:diting_android/pages/traffic/traffic_page.dart';
import 'package:diting_android/widgets/dashboard/dashboard_edit_list.dart';
import 'package:diting_android/router.dart';
import 'package:diting_android/state/appearance_providers.dart';
import 'package:diting_android/state/settings_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../support/fake_vpn_controller.dart';
import '../support/test_hooks.dart';

void main() {
  group('外壳与底栏', _appShell);
  group('路由可达性', _routeCatalog);
  group('二级页转场', _routeTransition);
  group('功能中心可见性', _featureHub);
}

void _appShell() {
  installGlobalTestHooks();

  Future<void> pumpApp(
    WidgetTester tester, {
    String? initialLocation,
    FakeVpnController? vpn,
    List<BottomBarDestination>? dock,
    Size size = const Size(1170, 2532),
  }) async {
    tester.view.physicalSize = size;
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          ...appTestOverrides(),
          if (vpn != null) vpnControllerProvider.overrideWithValue(vpn),
          if (dock != null) bottomBarProvider.overrideWith(() => _Dock(dock)),
        ],
        child: DitingApp(initialLocation: initialLocation),
      ),
    );
    await tester.pump();
    await tester.pumpAndSettle();
  }

  testWidgets('电源按钮经历启动中并回到运行态', (tester) async {
    final fake = FakeVpnController(delay: const Duration(milliseconds: 200))
      ..statusValue = const VpnStatus(running: true, persisted: true);
    await pumpApp(tester, vpn: fake);
    await tester.tap(find.byType(HomePowerButton));
    await tester.pump();
    expect(find.byType(CommonCircleLoading), findsOneWidget);
    await tester.pump(const Duration(seconds: 1));
    await tester.pumpAndSettle();
    expect(find.byType(CommonCircleLoading), findsNothing);
    expect(find.bySemanticsLabel('停止'), findsOneWidget);
  });

  testWidgets('底栏切页后 branch 保留状态', (tester) async {
    await pumpApp(tester);
    await tester.tap(find.text('功能中心'));
    await tester.pumpAndSettle();
    expect(
      find.descendant(
        of: find.byType(FeatureHubPage),
        matching: find.text(_featureCategories.first.title),
      ),
      findsWidgets,
    );
    await tester.tap(find.text('首页'));
    await tester.pumpAndSettle();
    expect(find.text('谛听 · 普通'), findsOneWidget);
  });

  testWidgets('切换 tab 期间新旧两页同时在场', (tester) async {
    await pumpApp(tester);
    expect(find.byType(DashboardBoard), findsOneWidget);
    expect(find.byType(FeatureHubPage), findsNothing);

    await tester.tap(find.text('功能中心'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 90));

    expect(find.byType(FeatureHubPage), findsOneWidget);
    expect(find.byType(DashboardBoard), findsOneWidget);

    await tester.pumpAndSettle();
    expect(find.byType(FeatureHubPage), findsOneWidget);
    expect(find.byType(DashboardBoard), findsNothing);
  });

  testWidgets('切换界面语言后功能中心文案立即跟随', (tester) async {
    await pumpApp(tester);
    await tester.tap(find.text('功能中心'));
    await tester.pumpAndSettle();
    expect(find.text('DNS 解析'), findsWidgets);

    ProviderScope.containerOf(tester.element(find.byType(FeatureHubPage)))
        .read(languageModeProvider.notifier)
        .select(AppLanguageMode.english);
    await tester.pumpAndSettle();

    expect(find.text('DNS resolution'), findsWidgets);
    expect(find.text('DNS resolvers'), findsWidgets);
    expect(find.text('DNS 解析'), findsNothing);
  });

  testWidgets('浮层（面板）在 scopes 之上可弹出', (tester) async {
    await pumpApp(tester);
    await tester.tap(find.text('解析服务商'));
    await tester.pumpAndSettle();
    expect(find.text('选择解析服务商'), findsOneWidget);
    await tester.tap(find.text('腾讯云 DNSPod').first);
    await tester.pumpAndSettle();
    expect(find.text('选择解析服务商'), findsNothing);
  });

  testWidgets('浮条高度不截断页面的滚动视口', (tester) async {
    await pumpApp(tester, initialLocation: Routes.settings);
    final screenHeight =
        tester.view.physicalSize.height / tester.view.devicePixelRatio;
    final list = find.descendant(
      of: find.byType(PageBody),
      matching: find.byType(ListView),
    );
    expect(tester.getRect(list).bottom, screenHeight);
  });

  testWidgets('系统手势区不会让浮条多让一次位', (tester) async {
    tester.view.padding = const FakeViewPadding(bottom: 48);
    tester.view.viewPadding = const FakeViewPadding(bottom: 48);
    await pumpApp(tester, initialLocation: Routes.settings);
    final screenHeight =
        tester.view.physicalSize.height / tester.view.devicePixelRatio;
    final dock = find.byType(NavigationDock);
    final inset = NavigationDock.insetOf(tester.element(dock));
    expect(tester.getRect(dock).bottom, screenHeight);
    expect(
      tester.getRect(find.byType(FloatingNavigationBar)).top,
      screenHeight - (inset - dockContentGap),
    );
  });

  testWidgets('备用底栏的自带 SafeArea 不会吃掉预留间隙', (tester) async {
    tester.view.padding = const FakeViewPadding(bottom: 48);
    tester.view.viewPadding = const FakeViewPadding(bottom: 48);
    await pumpApp(
      tester,
      initialLocation: Routes.settings,
      dock: const [
        BottomBarDestination.home,
        BottomBarDestination.featureHub,
        BottomBarDestination.logDashboard,
        BottomBarDestination.appTraffic,
        BottomBarDestination.settings,
      ],
    );
    final screenHeight =
        tester.view.physicalSize.height / tester.view.devicePixelRatio;
    expect(find.byType(NavigationBar), findsOneWidget);
    final reserve = DockInsetScope.of(
      tester.element(find.byType(PageBody).first),
    );
    final barTop = tester.getRect(find.byType(NavigationBar)).top;
    expect(barTop - (screenHeight - reserve), moreOrLessEquals(dockContentGap));
  });

  testWidgets('订阅页读真实表：无旧库时是空状态而不是 mock 订阅', (tester) async {
    await pumpApp(tester, initialLocation: Routes.subscriptions);
    expect(find.text('AdGuard 基础'), findsNothing);
    expect(find.text('EasyList China'), findsNothing);
    expect(find.text('还没有订阅'), findsOneWidget);
    expect(find.textContaining('解析并写入规则库'), findsWidgets);
    expect(find.textContaining('后续版本接入'), findsNothing);
  });

  group('底栏点击落到正确的 tab', () {
    const userDock = [
      BottomBarDestination.home,
      BottomBarDestination.featureHub,
      BottomBarDestination.networkTools,
      BottomBarDestination.settings,
    ];

    testWidgets('四个底栏项各自打开自己的页面', (tester) async {
      await pumpApp(tester, dock: userDock);
      const expectations = {
        '功能中心': FeatureHubPage,
        '网络工具': ToolsPage,
        '设置': SettingsPage,
      };
      for (final entry in expectations.entries) {
        await tester.tap(find.text(entry.key).last);
        await tester.pumpAndSettle();
        expect(
          find.byType(entry.value),
          findsOneWidget,
          reason: '点「${entry.key}」应打开 ${entry.value}',
        );
      }
    });

    testWidgets('功能中心里指向其它 tab 的卡片以全屏页打开并给出返回键', (tester) async {
      await pumpApp(tester, initialLocation: Routes.hub, dock: userDock);
      final card = find.descendant(
        of: find.byType(FeatureHubPage),
        matching: find.text('网络工具'),
      );
      await tester.scrollUntilVisible(
        card,
        400,
        scrollable: find.byType(Scrollable).first,
      );
      await tester.pumpAndSettle();
      await tester.tap(card);
      await tester.pumpAndSettle();
      expect(find.byType(ToolsPage), findsOneWidget);
      expect(find.byType(NavigationDock), findsNothing);
      expect(find.byType(BackButton), findsOneWidget);
      await tester.tap(find.byType(BackButton));
      await tester.pumpAndSettle();
      expect(find.byType(NavigationDock), findsOneWidget);
      expect(find.byType(ToolsPage), findsNothing);
      expect(find.text('功能中心'), findsWidgets);
    });

    testWidgets('网络工具入口以全屏二级页打开并可返回', (tester) async {
      await pumpApp(tester, initialLocation: Routes.tools);
      await tester.tap(find.text('Ping 测试'));
      await tester.pumpAndSettle();
      expect(find.byType(PingTestPage), findsOneWidget);
      expect(find.byType(NavigationDock), findsNothing);
      expect(find.byType(BackButton), findsOneWidget);
      await tester.tap(find.byType(BackButton));
      await tester.pumpAndSettle();
      expect(find.byType(ToolsPage), findsOneWidget);
    });

    testWidgets('首页网络速度卡进入网速详情后可返回并切回其它 tab', (tester) async {
      await pumpApp(tester, dock: userDock);
      final detail = find.descendant(
        of: find.byType(NetworkSpeedCard),
        matching: find.byTooltip('详情'),
      );
      await tester.drag(find.byType(Scrollable).first, const Offset(0, -300));
      await tester.pumpAndSettle();
      await tester.tap(detail);
      await tester.pumpAndSettle();
      expect(find.byType(NetworkSpeedDetailPage), findsOneWidget);
      expect(find.byType(TrafficPage), findsNothing);
      expect(find.byType(NavigationDock), findsNothing);
      expect(find.byType(BackButton), findsOneWidget);
      await tester.tap(find.byType(BackButton));
      await tester.pumpAndSettle();
      expect(find.byType(NetworkSpeedDetailPage), findsNothing);
      await tester.tap(find.text('设置').last);
      await tester.pumpAndSettle();
      expect(find.byType(SettingsPage), findsOneWidget);
    });

    testWidgets('分支页面的清除弹窗取消后仍停留在流量统计', (tester) async {
      await pumpApp(tester, initialLocation: Routes.traffic, dock: userDock);
      await tester.tap(find.byTooltip('清除历史'));
      await tester.pumpAndSettle();
      expect(find.text('清除全部流量记录？'), findsOneWidget);
      await tester.tap(find.text('取消'));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      expect(find.text('清除全部流量记录？'), findsNothing);
      expect(find.byType(TrafficPage), findsOneWidget);
      expect(find.byType(NavigationDock), findsOneWidget);
    });

    testWidgets('日志仪表盘的流量监控以全屏页打开并给出返回键', (tester) async {
      await pumpApp(tester, initialLocation: Routes.logs, dock: userDock);
      final detail = find.descendant(
        of: find.byType(TrafficMonitorCard),
        matching: find.byTooltip('详情'),
      );
      await tester.ensureVisible(detail);
      await tester.pumpAndSettle();
      await tester.tap(detail);
      await tester.pumpAndSettle();
      expect(find.byType(TrafficPage), findsOneWidget);
      expect(find.byType(NavigationDock), findsNothing);
      await tester.tap(find.byType(BackButton));
      await tester.pumpAndSettle();
      expect(find.byType(TrafficPage), findsNothing);
      expect(find.byType(NavigationDock), findsOneWidget);
    });

    testWidgets('日志仪表盘编辑模式可移除卡片，完成后卡片不再显示', (tester) async {
      await pumpApp(tester, initialLocation: Routes.logs, dock: userDock);
      expect(find.text('请求日志仪表盘'), findsOneWidget);
      await tester.tap(find.byTooltip('编辑仪表盘'));
      await tester.pumpAndSettle();
      await tester.tap(find.byType(DashboardRemoveBadge).first);
      await tester.pumpAndSettle();
      await tester.tap(find.byTooltip('完成'));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      expect(find.text('请求日志仪表盘'), findsNothing);
      expect(find.text('流量监控'), findsOneWidget);
    });

    testWidgets('当前页不在底栏里时底栏不点亮任何一项', (tester) async {
      await pumpApp(tester, initialLocation: Routes.traffic, dock: userDock);
      final dock = tester.widget<NavigationDock>(find.byType(NavigationDock));
      expect(dock.selectedIndex, -1);
    });

    testWidgets('宽屏备用底栏也不点亮任何一项', (tester) async {
      await pumpApp(
        tester,
        initialLocation: Routes.traffic,
        dock: userDock,
        size: const Size(3840, 2400),
      );
      expect(find.byType(NavigationDock), findsNothing);
      final bar = find.byType(NavigationBar);
      expect(bar, findsOneWidget);
      final theme = tester.widget<NavigationBarTheme>(
        find.ancestor(of: bar, matching: find.byType(NavigationBarTheme)).first,
      );
      final scheme = Theme.of(tester.element(bar)).colorScheme;
      const selected = {WidgetState.selected};
      expect(theme.data.indicatorColor, Colors.transparent);
      expect(
        theme.data.iconTheme?.resolve(selected)?.color,
        scheme.onSurfaceVariant,
      );
      expect(
        theme.data.labelTextStyle?.resolve(selected)?.color,
        scheme.onSurfaceVariant,
      );
    });
  });
}

class _Dock extends BottomBarNotifier {
  _Dock(this._dock);

  final List<BottomBarDestination> _dock;

  @override
  List<BottomBarDestination> build() => _dock;
}

void _routeCatalog() {
  installGlobalTestHooks();

  Future<void> pumpAt(WidgetTester tester, String location) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      ProviderScope(
        overrides: appTestOverrides(),
        child: DitingApp(initialLocation: location),
      ),
    );
    await tester.pump();
    await tester.pumpAndSettle();
  }

  void expectReached(WidgetTester tester, String route, String label) {
    expect(tester.takeException(), isNull, reason: '$label ($route) 构建抛异常');
    expect(
      find.byType(UnknownRoutePage),
      findsNothing,
      reason: '$label ($route) 没有注册：落到了未知路由兜底页',
    );
  }

  group('功能中心卡片可达', () {
    testWidgets('每张卡片的 route 都能构建', (tester) async {
      final routes = <String>{
        for (final category in _featureCategories)
          for (final card in category.cards) card.route,
      };
      expect(routes, isNotEmpty);

      for (final route in routes) {
        await pumpAt(tester, route);
        expectReached(tester, route, '功能中心卡片');
      }
    });
  });

  group('兜底页', () {
    testWidgets('未注册的路径落到 UnknownRoutePage', (tester) async {
      await pumpAt(tester, '/definitely/not/a/route');
      expect(find.byType(UnknownRoutePage), findsOneWidget);
      expect(find.text('/definitely/not/a/route'), findsOneWidget);
    });
  });
}

void _routeTransition() {
  installGlobalTestHooks();

  testWidgets('二级页 push 出来的是带转场的全屏页', (tester) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      ProviderScope(overrides: appTestOverrides(), child: const DitingApp()),
    );
    await tester.pump();
    await tester.pumpAndSettle();

    GoRouter.of(tester.element(find.byType(NavigationDock).first))
        .push(Routes.about);
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 16));

    expect(find.byType(AboutPage), findsOneWidget);
    final route = ModalRoute.of(tester.element(find.byType(AboutPage)));
    expect(route, isNotNull);
    expect(
      route!.transitionDuration,
      greaterThan(Duration.zero),
      reason: '没有转场时长 = go_router 退化成 `NoTransitionPage`，页面是硬切的',
    );

    expect(route.animation!.value, lessThan(1.0));
    final midX = tester.getTopLeft(find.byType(AboutPage)).dx;
    await tester.pumpAndSettle();
    final settledX = tester.getTopLeft(find.byType(AboutPage)).dx;
    expect(
      midX,
      isNot(closeTo(settledX, 0.5)),
      reason: '转场期间页面的横向位置必须和落位后不同，否则动画没生效',
    );
    expect(route.animation!.value, 1.0);

    expect(
      find.byWidgetPredicate((widget) => widget is NoTransitionPage),
      findsNothing,
      reason:
          '路由用了 `builder:` 而不是 `pageBuilder`：go_router 的 '
          '`isMaterialApp` 认不出 material_ui 的 MaterialApp，会退化成无转场页',
    );
  });
}

final _zh = lookupAppL10n(const Locale('zh'));
final _featureCategories = mockFeatureCategories(_zh);

void _featureHub() {
  test('隐藏卡片后分类为空时整类消失，固定卡始终保留', () {
    final hidden = {
      for (final card in _featureCategories.first.cards)
        if (card.featureKey != null) card.featureKey!,
    };
    final categories = visibleFeatureCategories(hiddenKeys: hidden, l10n: _zh);
    expect(categories.any((category) => category.title == 'DNS 解析'), isFalse);
    expect(categories.length, _featureCategories.length - 1);

    final allHidden = {
      for (final card in _featureCategories.expand(
        (category) => category.cards,
      ))
        if (card.featureKey != null) card.featureKey!,
    };
    final onlyFixed = visibleFeatureCategories(
      hiddenKeys: allHidden,
      l10n: _zh,
    );
    expect(onlyFixed.length, 1);
    expect(onlyFixed.single.cards.single.title, '隐藏功能');
  });
}
