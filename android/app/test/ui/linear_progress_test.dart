import 'package:diting_android/ui/ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  testWidgets('CommonLinearProgress 按比例填充并报告百分比', (tester) async {
    final semantics = tester.ensureSemantics();

    await tester.pumpWidget(
      const MaterialApp(
        home: Center(
          child: SizedBox(
            width: 200,
            child: CommonLinearProgress(value: 0.42),
          ),
        ),
      ),
    );

    expect(
      tester.getSemantics(find.byType(CommonLinearProgress)),
      matchesSemantics(value: '42%'),
    );
    expect(tester.takeException(), isNull);

    semantics.dispose();
  });

  testWidgets('CommonLinearProgress 不确定态持续运行', (tester) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: Center(
          child: SizedBox(
            width: 200,
            child: CommonLinearProgress(),
          ),
        ),
      ),
    );

    await tester.pump(const Duration(milliseconds: 900));
    expect(tester.takeException(), isNull);

    // 换掉不确定态，避免测试结束时仍有重复动画。
    await tester.pumpWidget(
      const MaterialApp(
        home: Center(
          child: SizedBox(
            width: 200,
            child: CommonLinearProgress(value: 1),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
  });
}
