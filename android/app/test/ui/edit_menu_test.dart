import 'package:diting_android/ui/ui.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../support/app_host.dart';

EditMenuRoute _route(
  ValueNotifier<List<CommonPopupMenuItem>> items,
  ValueNotifier<Rect> selection,
) {
  return EditMenuRoute(barrierLabel: '关闭', items: items, selection: selection);
}

Widget _host(GlobalKey<NavigatorState> navigator) {
  return AppHost(
    child: Navigator(
      key: navigator,
      onGenerateRoute: (_) => MaterialPageRoute<void>(
        builder: (_) => const Scaffold(body: SizedBox.expand()),
      ),
    ),
  );
}

void main() {
  testWidgets('选中文字旁展开菜单并运行条目', (tester) async {
    final navigator = GlobalKey<NavigatorState>();
    tester.view.physicalSize = const Size(411, 891);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(_host(navigator));
    await tester.pumpAndSettle();

    var pressed = 0;
    final items = ValueNotifier<List<CommonPopupMenuItem>>([
      CommonPopupMenuItem(
        label: '复制',
        glyph: TablerIcons.copy,
        onPressed: () => pressed++,
      ),
      CommonPopupMenuItem(label: '粘贴', onPressed: () {}),
    ]);
    addTearDown(items.dispose);
    final selection = ValueNotifier(Rect.fromLTWH(120, 320, 80, 20));
    addTearDown(selection.dispose);

    navigator.currentState!.push(_route(items, selection));
    await tester.pumpAndSettle();

    expect(find.text('复制'), findsOneWidget);
    expect(find.text('粘贴'), findsOneWidget);
    final bar = tester.getRect(find.text('复制'));
    expect(bar.center.dy, greaterThan(320));
    expect(bar.center.dx, closeTo(160, 80));

    await tester.tap(find.text('复制'));
    await tester.pump();
    expect(pressed, 1);
    expect(find.text('复制'), findsOneWidget);

    navigator.currentState!.pop();
    await tester.pumpAndSettle();
    expect(find.text('复制'), findsNothing);
    expect(tester.takeException(), isNull);
  });

  testWidgets('条目放不下时展开为卡片', (tester) async {
    final navigator = GlobalKey<NavigatorState>();
    tester.view.physicalSize = const Size(411, 891);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(_host(navigator));
    await tester.pumpAndSettle();

    final items = ValueNotifier<List<CommonPopupMenuItem>>([
      for (var index = 0; index < 6; index++)
        CommonPopupMenuItem(
          label: '第$index个操作',
          glyph: TablerIcons.copy,
          onPressed: () {},
        ),
    ]);
    addTearDown(items.dispose);
    final selection = ValueNotifier(Rect.fromLTWH(150, 320, 60, 20));
    addTearDown(selection.dispose);

    navigator.currentState!.push(_route(items, selection));
    await tester.pumpAndSettle();

    expect(find.byIcon(TablerIcons.chevron_right), findsOneWidget);
    await tester.tap(find.byIcon(TablerIcons.chevron_right));
    await tester.pumpAndSettle();

    for (var index = 0; index < 6; index++) {
      expect(find.text('第$index个操作'), findsWidgets);
    }
    expect(find.byIcon(TablerIcons.chevron_right), findsNothing);
    expect(tester.takeException(), isNull);
  });

  testWidgets('文本框选中后打开编辑菜单并执行复制', (tester) async {
    String? copied;
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      SystemChannels.platform,
      (call) async {
        if (call.method == 'Clipboard.setData') {
          copied = (call.arguments as Map)['text'] as String?;
        }
        return null;
      },
    );
    addTearDown(
      () => tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
        SystemChannels.platform,
        null,
      ),
    );
    final controller = TextEditingController(text: 'hello world');
    addTearDown(controller.dispose);
    await tester.pumpWidget(
      AppHost(
        child: Scaffold(
          body: Padding(
            padding: const EdgeInsets.all(24),
            child: TextField(
              controller: controller,
              contextMenuBuilder: TextSelectionMenu.editableText,
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    final point =
        tester.getTopLeft(find.byType(EditableText)) + const Offset(30, 10);
    await tester.tapAt(point);
    await tester.pump(const Duration(milliseconds: 50));
    await tester.tapAt(point);
    await tester.pumpAndSettle();

    expect(find.text('复制'), findsOneWidget);
    expect(find.text('全选'), findsOneWidget);

    await tester.tap(find.text('复制'));
    await tester.pumpAndSettle();
    expect(find.text('复制'), findsNothing);
    expect(copied, 'hello');
    expect(tester.takeException(), isNull);
  });
}
