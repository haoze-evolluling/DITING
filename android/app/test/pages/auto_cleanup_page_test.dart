import 'package:diting_android/app/app.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../support/test_hooks.dart';

void main() {
  installGlobalTestHooks();

  testWidgets('打开类别二级页面并关闭自动清理', (tester) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      ProviderScope(
        overrides: appTestOverrides(),
        child: const DitingApp(initialLocation: HubPaths.autoCleanup),
      ),
    );
    await tester.pump();
    await tester.pumpAndSettle();

    expect(find.text('DNS 请求日志'), findsOneWidget);
    await tester.tap(find.text('DNS 请求日志'));
    await tester.pumpAndSettle();

    expect(find.text('启用自动清理'), findsOneWidget);
    expect(find.text('清理周期'), findsOneWidget);
    expect(find.text('清理策略'), findsOneWidget);
    expect(find.text('删除 7 天前的记录'), findsOneWidget);
    await tester.tap(find.text('启用自动清理'));
    await tester.pumpAndSettle();

    expect(find.text('清理周期'), findsNothing);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();

    expect(find.text('已关闭'), findsWidgets);
  });

  testWidgets('修改清理间隔后立即保存并回显', (tester) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      ProviderScope(
        overrides: appTestOverrides(),
        child: const DitingApp(initialLocation: HubPaths.autoCleanup),
      ),
    );
    await tester.pump();
    await tester.pumpAndSettle();

    await tester.tap(find.text('DNS 请求日志'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('清理间隔'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField), '2');
    await tester.tap(find.text('提交'));
    await tester.pumpAndSettle();

    expect(find.text('每 2 天'), findsOneWidget);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();

    expect(find.text('每 2 天 03:00 · 删除 7 天前的记录'), findsOneWidget);
  });
}
