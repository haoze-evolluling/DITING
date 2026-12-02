import 'package:diting_android/ui/ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../support/app_host.dart';

void main() {
  testWidgets('CommonTooltip 长按显示提示', (tester) async {
    await tester.pumpWidget(
      const AppHost(
        child: Center(
          child: CommonTooltip(
            message: '提示内容',
            child: SizedBox(width: 80, height: 40, child: Text('目标')),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('提示内容'), findsNothing);
    await tester.longPress(find.text('目标'));
    await tester.pumpAndSettle();
    expect(find.text('提示内容'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('CommonTooltip 空消息不建立浮层', (tester) async {
    await tester.pumpWidget(
      const AppHost(
        child: CommonTooltip(message: '', child: Text('目标')),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byType(RawTooltip), findsNothing);
    await tester.longPress(find.text('目标'));
    await tester.pumpAndSettle();
    expect(find.byType(RawTooltip), findsNothing);
  });

  testWidgets('CommonDivider 画出单像素分隔线并暴露颜色', (tester) async {
    late Color color;
    late BorderSide side;
    await tester.pumpWidget(
      AppHost(
        child: Builder(
          builder: (context) {
            color = CommonDivider.colorOf(context);
            side = CommonDivider.createBorderSide(context);
            return const SizedBox(
              width: 200,
              child: Column(children: [CommonDivider()]),
            );
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(tester.getSize(find.byType(CommonDivider)).height, 16);
    expect(
      color,
      CommonDivider.colorOf(tester.element(find.byType(CommonDivider))),
    );
    expect(side.color, color);
    expect(side.width, 0);
    expect(tester.takeException(), isNull);
  });
}
