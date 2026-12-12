import 'package:diting_android/ui/ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../support/app_host.dart';

void main() {
  testWidgets('液态玻璃开启时分组标题可正常布局', (tester) async {
    await tester.pumpWidget(
      AppHost(
        child: LiquidGlassScope(
          enabled: true,
          child: Scaffold(
            body: ListView(
              children: [
                generateSection(
                  title: '反馈',
                  items: [
                    ListItem(
                      leading: const Icon(TablerIcons.device_desktop),
                      title: const Text('纯黑'),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('反馈'), findsOneWidget);
    expect(find.byType(LiquidGlass), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
