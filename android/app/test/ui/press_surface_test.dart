import 'package:diting_android/ui/ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  Widget host(Widget child) => MaterialApp(
    // Keep the sparkle shader out of widget tests; its ink path is Android
    // only and needs a FragmentProgram.
    theme: ThemeData(platform: TargetPlatform.iOS),
    home: Scaffold(body: Center(child: child)),
  );

  testWidgets('PressSurface 响应点按，禁用时保持安静', (tester) async {
    var taps = 0;

    Widget surface({VoidCallback? onPressed}) => host(
      PressSurface(
        fill: Colors.blue,
        shape: AppShape.standard,
        onPressed: onPressed,
        child: const SizedBox(
          width: 96,
          height: 48,
          child: Center(child: Text('按压')),
        ),
      ),
    );

    await tester.pumpWidget(surface(onPressed: () => taps++));
    await tester.tap(find.text('按压'));
    await tester.pumpAndSettle();
    expect(taps, 1);

    await tester.pumpWidget(surface());
    await tester.tap(find.text('按压'));
    await tester.pumpAndSettle();
    expect(taps, 1);
  });

  testWidgets('CommonCard 使用按压表面并保留选中语义', (tester) async {
    var taps = 0;
    final semantics = tester.ensureSemantics();

    await tester.pumpWidget(
      host(
        CommonCard(
          isSelected: true,
          fillsSelection: true,
          onPressed: () => taps++,
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
          child: const Text('卡片'),
        ),
      ),
    );

    await tester.tap(find.text('卡片'));
    await tester.pumpAndSettle();
    expect(taps, 1);
    expect(
      find.byWidgetPredicate(
        (widget) => widget is Semantics && widget.properties.selected == true,
      ),
      findsOneWidget,
    );
    semantics.dispose();
  });
}
