import 'package:diting_android/app/app.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../support/test_hooks.dart';

void main() {
  installGlobalTestHooks();

  testWidgets('按类别打开策略弹窗并关闭自动清理', (tester) async {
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
    await tester.tap(find.text('启用自动清理'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('保存'));
    await tester.pumpAndSettle();

    expect(find.text('已关闭'), findsWidgets);
  });
}
