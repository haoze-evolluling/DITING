import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

Widget _app(Widget child) {
  return MaterialApp(
    theme: buildAppTheme(
      const AppThemeSpec(
        seedColor: Color(0xFF007AFF),
        brightness: Brightness.light,
      ),
    ),
    home: Scaffold(body: Center(child: child)),
  );
}

void main() {
  testWidgets('PopupSelectButton 点击目标不小于 48dp 且可打开菜单', (tester) async {
    tester.view.physicalSize = const Size(400, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    var value = 1;
    await tester.pumpWidget(
      _app(
        StatefulBuilder(
          builder: (context, setState) => PopupSelectButton<int>(
            value: value,
            semanticLabel: '类型',
            items: const [(1, 'A'), (28, 'AAAA')],
            onChanged: (next) => setState(() => value = next),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    final button = find.byType(PopupSelectButton<int>);
    final size = tester.getSize(button);
    expect(size.height, greaterThanOrEqualTo(48));
    expect(size.width, greaterThanOrEqualTo(48));
    expect(
      find.descendant(of: button, matching: find.byType(InkWell)),
      findsNothing,
    );

    await tester.tap(button);
    await tester.pumpAndSettle();
    expect(find.text('AAAA'), findsOneWidget);

    await tester.tap(find.text('AAAA'));
    await tester.pumpAndSettle();
    expect(value, 28);
  });
}
