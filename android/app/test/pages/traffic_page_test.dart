import 'package:diting_android/app/bootstrap.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/data/db/app_traffic_repository.dart';
import 'package:diting_android/pages/traffic/traffic_page.dart';
import 'package:diting_android/state/traffic_providers.dart';
import 'package:diting_android/state/traffic_view_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/chip_row.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  TrafficRange today() => TrafficRange.of(TrafficPeriod.day, 0, DateTime.now());

  TrafficViewData data({
    required List<TrafficPoint> points,
    List<AppTrafficDaily> rows = const [],
  }) {
    final range = today();
    return TrafficViewData(
      range: range,
      points: points,
      ranking: TrafficSnapshot(
        rows: rows,
        startDate: range.startDate,
        endDate: range.endDate,
      ),
      selected: null,
      scopeStart: range.first,
      scopeEnd: range.last,
      hourlyMissing: false,
    );
  }

  Future<void> pumpPage(
    WidgetTester tester,
    TrafficViewData view, {
    TrafficSnapshot? allHistory,
  }) async {
    final container = ProviderContainer(
      overrides: [
        trafficViewDataProvider.overrideWith((ref) async => view),
        if (allHistory != null)
          trafficSnapshotOfProvider(TrafficWindow.all).overrideWith(
            (ref) async => allHistory,
          ),
      ],
    );
    addTearDown(container.dispose);
    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: container,
        child: MaterialApp(
          theme: buildAppTheme(
            const AppThemeSpec(
              seedColor: Color(0xFF007AFF),
              brightness: Brightness.light,
            ),
          ),
          localizationsDelegates: const [
            AppUiLocalizations.delegate,
            AppL10n.delegate,
            ...GlobalMaterialLocalizations.delegates,
          ],
          supportedLocales: AppL10n.supportedLocales,
          locale: const Locale('zh'),
          builder: (context, child) =>
              AppScopes(child: child ?? const SizedBox()),
          home: const TrafficPage(),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets('日视图无数据时仍显示概览与空态', (tester) async {
    final range = today();
    await pumpPage(
      tester,
      data(
        points: [
          for (var hour = 0; hour < 24; hour++)
            TrafficPoint(date: range.startDate, hour: hour, up: 0, down: 0),
        ],
      ),
    );
    expect(find.text('流量统计'), findsOneWidget);
    expect(
      tester.widget<Text>(find.text('流量统计')).style?.fontSize,
      AppTextRole.cardTitle.size,
    );
    expect(find.text('今天'), findsWidgets);
    expect(find.text('日'), findsOneWidget);
    expect(find.text('暂无流量数据'), findsOneWidget);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('日视图展示时段数字与应用排行', (tester) async {
    final range = today();
    await pumpPage(
      tester,
      data(
        points: [
          for (var hour = 0; hour < 24; hour++)
            TrafficPoint(
              date: range.startDate,
              hour: hour,
              up: hour == 9 ? 10 : 0,
              down: hour == 9 ? 30 : 0,
            ),
        ],
        rows: [
          AppTrafficDaily(
            date: range.startDate,
            packageName: 'com.example.app',
            appName: '示例应用',
            txBytes: 10,
            rxBytes: 30,
            updatedAt: 1,
          ),
        ],
      ),
    );
    expect(find.text('下载'), findsWidgets);
    expect(find.text('上传'), findsWidgets);
    expect(find.text('75%'), findsOneWidget);
    await tester.dragUntilVisible(
      find.text('示例应用'),
      find.byType(CustomScrollView),
      const Offset(0, -200),
    );
    await tester.pumpAndSettle();
    expect(find.text('示例应用'), findsOneWidget);
    expect(find.text('全部应用'), findsOneWidget);
    expect(find.textContaining('占比按'), findsNothing);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('点击流量统计标题打开全历史总量页', (tester) async {
    final range = today();
    final row = AppTrafficDaily(
      date: range.startDate,
      packageName: 'com.example.app',
      appName: '示例应用',
      txBytes: 10,
      rxBytes: 30,
      updatedAt: 1,
    );
    await pumpPage(
      tester,
      data(points: []),
      allHistory: TrafficSnapshot(
        rows: [row],
        startDate: range.startDate,
        endDate: range.startDate,
      ),
    );

    await tester.tap(find.text('流量统计'));
    await tester.pumpAndSettle();

    expect(find.text('总量统计'), findsOneWidget);
    expect(find.byType(SegmentedControl<TrafficPeriod>), findsNothing);
    expect(find.text('全部历史'), findsOneWidget);
    expect(find.text('40 B'), findsNWidgets(2));
    expect(find.text('示例应用'), findsOneWidget);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('全部应用页通过右上角菜单隐藏系统应用', (tester) async {
    final range = today();
    await pumpPage(
      tester,
      data(
        points: [
          for (var hour = 0; hour < 24; hour++)
            TrafficPoint(
              date: range.startDate,
              hour: hour,
              up: hour == 9 ? 10 : 0,
              down: hour == 9 ? 30 : 0,
            ),
        ],
        rows: [
          AppTrafficDaily(
            date: range.startDate,
            packageName: 'com.example.app',
            appName: '示例应用',
            txBytes: 10,
            rxBytes: 30,
            updatedAt: 1,
          ),
          AppTrafficDaily(
            date: range.startDate,
            packageName: 'com.android.systemui',
            appName: '系统界面',
            txBytes: 5,
            rxBytes: 5,
            updatedAt: 1,
          ),
        ],
      ),
    );
    await tester.dragUntilVisible(
      find.text('全部应用'),
      find.byType(CustomScrollView),
      const Offset(0, -200),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.text('全部应用'));
    await tester.pumpAndSettle();
    final chips = tester.getRect(find.byType(ChipRow));
    final firstCard = find
        .ancestor(of: find.text('示例应用'), matching: find.byType(CommonCard))
        .first;
    expect(tester.getRect(firstCard).top - chips.bottom, 12);
    expect(find.text('系统界面'), findsOneWidget);
    expect(find.text('隐藏系统应用'), findsNothing);
    await tester.tap(find.byTooltip('更多'));
    await tester.pumpAndSettle();
    expect(find.text('隐藏系统应用'), findsOneWidget);
    await tester.tap(find.text('隐藏系统应用'));
    await tester.pumpAndSettle();
    expect(find.text('系统界面'), findsNothing);
    expect(find.text('示例应用'), findsOneWidget);
    await tester.pumpWidget(const SizedBox.shrink());
  });
}
