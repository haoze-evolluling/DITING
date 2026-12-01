import 'package:diting_android/app/app.dart';
import 'package:diting_android/routes/hub_routes.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../support/test_hooks.dart';

void main() {
  installGlobalTestHooks();

  testWidgets('错误码支持搜索、模块筛选与详情查询', (tester) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      ProviderScope(
        overrides: appTestOverrides(),
        child: const DitingApp(initialLocation: HubPaths.errorCodes),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('错误码目录'), findsOneWidget);
    expect(find.text('DN01 · DNS 上游响应超时'), findsOneWidget);
    await tester.enterText(find.byType(TextField).first, 'DB02');
    await tester.pumpAndSettle();
    expect(find.text('DB02 · 本地数据损坏'), findsOneWidget);
    expect(find.text('DN01 · DNS 上游响应超时'), findsNothing);
    await tester.tap(find.text('DB02 · 本地数据损坏'));
    await tester.pumpAndSettle();

    expect(find.text('错误详情'), findsOneWidget);
    expect(find.text('本地数据库完整性检查未通过。'), findsOneWidget);
    expect(find.text('复制错误码'), findsOneWidget);
    expect(find.text('导出诊断报告'), findsOneWidget);
  });

  testWidgets('未注册编码有明确空状态', (tester) async {
    await tester.pumpWidget(
      ProviderScope(
        overrides: appTestOverrides(),
        child: const DitingApp(initialLocation: '${HubPaths.errorCodes}/ZZ00'),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('未注册的错误码'), findsOneWidget);
  });
}
