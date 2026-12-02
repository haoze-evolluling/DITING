import 'package:diting_android/ui/ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  testWidgets('列表页从被点按的整行展开，返回后回到列表', (tester) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(
      ViewScope(
        size: const Size(390, 844),
        isMobile: true,
        child: MaterialApp(
          home: Scaffold(
            body: ListView(
              children: [
                ListItem.next(
                  title: const Text('打开'),
                  widget: const Scaffold(body: Center(child: Text('详情'))),
                ),
              ],
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('打开'));
    await tester.pumpAndSettle();
    expect(find.text('详情'), findsOneWidget);

    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();

    expect(find.text('打开'), findsOneWidget);
    expect(find.text('详情'), findsNothing);
  });
}
