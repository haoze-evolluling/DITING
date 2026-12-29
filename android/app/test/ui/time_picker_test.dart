import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

Widget _app({required Future<void> Function(BuildContext) onOpen}) {
  return MaterialApp(
    theme: buildAppTheme(
      const AppThemeSpec(
        seedColor: Color(0xFF007AFF),
        brightness: Brightness.light,
      ),
    ),
    home: Builder(
      builder: (context) => Scaffold(
        body: Center(
          child: TextButton(
            onPressed: () => onOpen(context),
            child: const Text('open'),
          ),
        ),
      ),
    ),
  );
}

void main() {
  testWidgets('时间选择器回显初始时间并返回确认结果', (tester) async {
    tester.view.physicalSize = const Size(400, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    int? result;
    await tester.pumpWidget(
      _app(
        onOpen: (context) async {
          result = await showCommonTimePicker(
            context: context,
            initialMinutes: 9 * 60 + 5,
            title: '选择时间',
            confirmLabel: '确定',
            cancelLabel: '取消',
          );
        },
      ),
    );
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();

    expect(find.text('选择时间'), findsOneWidget);
    expect(find.text('09'), findsOneWidget);
    expect(find.text('05'), findsOneWidget);

    await tester.tap(find.text('确定'));
    await tester.pumpAndSettle();
    expect(result, 9 * 60 + 5);
  });

  testWidgets('取消时间选择返回 null', (tester) async {
    tester.view.physicalSize = const Size(400, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    var called = false;
    int? result;
    await tester.pumpWidget(
      _app(
        onOpen: (context) async {
          called = true;
          result = await showCommonTimePicker(
            context: context,
            initialMinutes: 23 * 60 + 59,
            title: '选择时间',
            confirmLabel: '确定',
            cancelLabel: '取消',
          );
        },
      ),
    );
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();

    expect(find.text('23'), findsOneWidget);
    expect(find.text('59'), findsOneWidget);

    await tester.tap(find.text('取消'));
    await tester.pumpAndSettle();
    expect(called, isTrue);
    expect(result, isNull);
  });

  testWidgets('滚动滚轮后确认返回新的时间', (tester) async {
    tester.view.physicalSize = const Size(400, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    int? result;
    await tester.pumpWidget(
      _app(
        onOpen: (context) async {
          result = await showCommonTimePicker(
            context: context,
            initialMinutes: 9 * 60 + 5,
            title: '选择时间',
            confirmLabel: '确定',
            cancelLabel: '取消',
          );
        },
      ),
    );
    await tester.tap(find.text('open'));
    await tester.pumpAndSettle();

    final wheels = find.byType(ListWheelScrollView);
    expect(wheels, findsNWidgets(2));
    await tester.drag(wheels.first, const Offset(0, -44));
    await tester.pumpAndSettle();

    await tester.tap(find.text('确定'));
    await tester.pumpAndSettle();
    expect(result, 10 * 60 + 5);
  });
}
