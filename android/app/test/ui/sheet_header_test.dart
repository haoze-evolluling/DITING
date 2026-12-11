import 'package:diting_android/ui/sheet_header.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  testWidgets('透明顶栏背景不会生成黑色遮罩', (tester) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: Scaffold(
          body: FloatingHeader(
            backgroundColor: Colors.transparent,
            child: SizedBox(height: 100),
          ),
        ),
      ),
    );

    final gradient = _gradientOf(tester);
    expect(gradient.colors.every((color) => color.a == 0), isTrue);
  });

  testWidgets('不透明顶栏背景仍保留渐隐遮罩', (tester) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: Scaffold(
          body: FloatingHeader(
            backgroundColor: Colors.white,
            child: SizedBox(height: 100),
          ),
        ),
      ),
    );

    final gradient = _gradientOf(tester);
    expect(gradient.colors.first.a, closeTo(0.96, 0.001));
    expect(gradient.colors.last.a, 0);
  });
}

LinearGradient _gradientOf(WidgetTester tester) {
  final box = tester.widget<DecoratedBox>(
    find.descendant(
      of: find.byType(FloatingHeader),
      matching: find.byType(DecoratedBox),
    ),
  );
  return (box.decoration as BoxDecoration).gradient! as LinearGradient;
}
