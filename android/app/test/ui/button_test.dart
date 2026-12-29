import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/dashboard/dashboard_edit_list.dart';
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
    locale: const Locale('zh'),
    supportedLocales: AppL10n.supportedLocales,
    localizationsDelegates: const [
      AppUiLocalizations.delegate,
      AppL10n.delegate,
      ...GlobalMaterialLocalizations.delegates,
    ],
    home: Scaffold(body: Center(child: child)),
  );
}

void main() {
  testWidgets('TonalButton 描边变体保持 48 高度并可点击', (tester) async {
    tester.view.physicalSize = const Size(400, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    var taps = 0;
    await tester.pumpWidget(
      _app(
        SizedBox(
          width: 320,
          height: 48,
          child: TonalButton(
            variant: TonalButtonVariant.outlined,
            size: TonalButtonSize.bar,
            glyph: TablerIcons.plus,
            label: '添加卡片',
            onPressed: () => taps++,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    final button = find.byType(TonalButton);
    expect(tester.getSize(button).height, 48);
    expect(tester.getSize(button).width, 320);
    expect(find.byType(OutlinedButton), findsNothing);
    expect(
      find.byWidgetPredicate((widget) => widget is FilledButton),
      findsOneWidget,
    );

    await tester.tap(button);
    await tester.pumpAndSettle();
    expect(taps, 1);
  });

  testWidgets('TonalButton 描边变体禁用时不可点击', (tester) async {
    await tester.pumpWidget(
      _app(
        const TonalButton(
          variant: TonalButtonVariant.outlined,
          label: '禁用',
          onPressed: null,
        ),
      ),
    );
    await tester.pumpAndSettle();

    final filled = tester.widget<FilledButton>(
      find.byWidgetPredicate((widget) => widget is FilledButton),
    );
    expect(filled.onPressed, isNull);
  });

  testWidgets('TonalButton 危险变体可点击并保留禁用态', (tester) async {
    var taps = 0;
    await tester.pumpWidget(
      _app(
        Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TonalButton(
              variant: TonalButtonVariant.destructive,
              glyph: TablerIcons.trash,
              label: '删除',
              onPressed: () => taps++,
            ),
            const TonalButton(
              variant: TonalButtonVariant.destructive,
              label: '禁用',
              onPressed: null,
            ),
          ],
        ),
      ),
    );
    await tester.pumpAndSettle();

    final buttons = find.byType(TonalButton);
    expect(buttons, findsNWidgets(2));
    final enabled = tester.widget<FilledButton>(
      find.descendant(
        of: buttons.first,
        matching: find.byWidgetPredicate((widget) => widget is FilledButton),
      ),
    );
    expect(enabled.onPressed, isNotNull);
    await tester.tap(buttons.first);
    await tester.pumpAndSettle();
    expect(taps, 1);

    final disabled = tester.widget<FilledButton>(
      find.descendant(
        of: buttons.last,
        matching: find.byWidgetPredicate((widget) => widget is FilledButton),
      ),
    );
    expect(disabled.onPressed, isNull);
  });

  testWidgets('DashboardEditList 添加卡片按钮使用设计系统描边按钮', (tester) async {
    tester.view.physicalSize = const Size(400, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    var added = 0;
    await tester.pumpWidget(
      _app(
        DashboardEditList<int>(
          items: const [1],
          hint: const SizedBox.shrink(),
          onReorder: (_, _) {},
          onRemove: (_) {},
          itemBuilder: (_, _) => const SizedBox(height: 40),
          onAdd: () => added++,
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byType(OutlinedButton), findsNothing);
    final button = find.byType(TonalButton);
    expect(button, findsOneWidget);
    expect(tester.getSize(button).height, 48);
    expect(tester.getSize(button).width, 400);

    await tester.tap(button);
    await tester.pumpAndSettle();
    expect(added, 1);
  });
}
