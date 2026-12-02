import 'package:diting_android/ui/ui.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

import '../support/app_host.dart';

double _presenceOf(WidgetTester tester, String tooltip) =>
    BarItemPresence.of(
      tester.element(find.byTooltip(tooltip, skipOffstage: false)),
    )?.value ??
    1;

Widget _page({
  required String title,
  String? tooltip,
  Widget? body,
  VoidCallback? onPush,
}) {
  return CommonScaffold(
    title: title,
    iconActions: [
      if (tooltip != null)
        IconButtonData(
          glyph: TablerIcons.refresh,
          tooltip: tooltip,
          onPressed: () {},
        ),
    ],
    body:
        body ??
        Center(
          child: Builder(
            builder: (context) => TextButton(
              onPressed:
                  onPush ??
                  () => Navigator.of(context).push(
                    CardPageRoute<void>(
                      builder: (_) => _page(title: 'Page', tooltip: 'Sync1'),
                    ),
                  ),
              child: const Text('Push'),
            ),
          ),
        ),
  );
}

Widget _app({String? homeTooltip}) {
  return AppHost(
    child: Navigator(
      onGenerateRoute: (settings) => MaterialPageRoute<void>(
        settings: settings,
        builder: (_) => _page(
          title: 'Home',
          tooltip: homeTooltip,
          body: Center(
            child: Builder(
              builder: (context) => TextButton(
                onPressed: () => Navigator.of(context).push(
                  CardPageRoute<void>(
                    builder: (_) => _page(title: 'Page', tooltip: 'Sync1'),
                  ),
                ),
                child: const Text('Push'),
              ),
            ),
          ),
        ),
      ),
    ),
  );
}

void main() {
  testWidgets('推入时新页的栏按钮从落点浮现', (tester) async {
    await tester.pumpWidget(_app());
    await tester.pumpAndSettle();
    await tester.tap(find.text('Push'));
    await tester.pumpAndSettle();
    final rest = tester.getRect(find.byTooltip('Sync1'));
    Navigator.of(tester.element(find.byTooltip('Sync1'))).pop();
    await tester.pumpAndSettle();

    await tester.tap(find.text('Push'));
    await tester.pump();
    await tester.pump();
    expect(_presenceOf(tester, 'Sync1'), 0);
    expect(tester.getCenter(find.byTooltip('Sync1')), rest.center);

    await tester.pump(const Duration(milliseconds: 100));
    expect(_presenceOf(tester, 'Sync1'), inExclusiveRange(0, 1));
    expect(tester.getCenter(find.byTooltip('Sync1')), rest.center);

    await tester.pumpAndSettle();
    expect(_presenceOf(tester, 'Sync1'), 1);
    expect(tester.getRect(find.byTooltip('Sync1')), rest);
    expect(tester.takeException(), isNull);
  });

  testWidgets('底部浮动栏随页面推入留在原位', (tester) async {
    Widget foot(String name, Widget body) => FloatingFootBar(
      bar: Tooltip(
        message: name,
        child: const SizedBox(width: 200, height: 48),
      ),
      body: body,
    );
    await tester.pumpWidget(
      AppHost(
        child: Navigator(
          onGenerateRoute: (settings) => MaterialPageRoute<void>(
            settings: settings,
            builder: (_) => foot(
              'Below',
              Center(
                child: Builder(
                  builder: (context) => TextButton(
                    onPressed: () => Navigator.of(context).push(
                      CardPageRoute<void>(
                        builder: (_) => foot('Page', const SizedBox.expand()),
                      ),
                    ),
                    child: const Text('Push'),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    final rest = tester.getRect(find.byTooltip('Below'));

    await tester.tap(find.text('Push'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 16));
    await tester.pumpAndSettle();
    expect(_presenceOf(tester, 'Page'), 1);
    expect(tester.getRect(find.byTooltip('Page')), rest);
    expect(tester.takeException(), isNull);
  });

  testWidgets('held 栏位向外提供 filled 与 presence', (tester) async {
    ValueListenable<bool>? filled;
    await tester.pumpWidget(
      AppHost(
        child: BarItemPresence.held(
          child: Builder(
            builder: (context) {
              filled = BarItemPresence.filledOf(context);
              return const SizedBox(width: 200, height: 60);
            },
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(filled, isNotNull);
    expect(filled!.value, isTrue);
    final presence = BarItemPresence.of(tester.element(find.byType(SizedBox)));
    expect(presence?.value, 1);
  });

  testWidgets('栏位之外的 filledOf 为空', (tester) async {
    ValueListenable<bool>? filled;
    await tester.pumpWidget(
      AppHost(
        child: Builder(
          builder: (context) {
            filled = BarItemPresence.filledOf(context);
            return const SizedBox.shrink();
          },
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(filled, isNull);
  });
}
