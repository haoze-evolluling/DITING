import 'package:diting_android/ui/ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  testWidgets('FloatingFootBar 为正文让出底栏空间', (tester) async {
    double? inset;

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData(platform: TargetPlatform.iOS),
        home: Scaffold(
          body: FloatingFootBar(
            body: Builder(
              builder: (context) {
                inset = BottomInsetScope.of(context);
                return const SizedBox.expand();
              },
            ),
            bar: const SizedBox(height: 48),
          ),
        ),
      ),
    );

    expect(inset, BottomInsetScope.dockedSearchInset);
  });

  testWidgets('FloatingFootBar 的按钮可点按，正文滚动时保持不动', (tester) async {
    var taps = 0;

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData(platform: TargetPlatform.iOS),
        home: Scaffold(
          body: FloatingFootBar(
            body: ListView(
              children: [
                for (var index = 0; index < 40; index++)
                  SizedBox(height: 48, child: Text('row-$index')),
              ],
            ),
            bar: SizedBox(
              height: 48,
              child: Center(
                child: TextButton(
                  onPressed: () => taps++,
                  child: const Text('保存'),
                ),
              ),
            ),
          ),
        ),
      ),
    );

    final before = tester.getTopLeft(find.text('保存'));
    await tester.drag(find.byType(ListView), const Offset(0, -260));
    await tester.pump();
    expect(tester.getTopLeft(find.text('保存')), before);

    await tester.tap(find.text('保存'));
    expect(taps, 1);
  });
}
