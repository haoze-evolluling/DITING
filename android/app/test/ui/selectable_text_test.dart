import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter/foundation.dart' show defaultTargetPlatform;
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

const _mobile = TargetPlatformVariant({
  TargetPlatform.android,
  TargetPlatform.iOS,
});

const _desktop = TargetPlatformVariant({
  TargetPlatform.macOS,
  TargetPlatform.windows,
  TargetPlatform.linux,
});

ThemeData _theme() => buildAppTheme(
  const AppThemeSpec(
    seedColor: Color(0xFF007AFF),
    brightness: Brightness.light,
  ),
);

Widget _app(Widget child) => MaterialApp(
  theme: _theme(),
  locale: const Locale('en'),
  localizationsDelegates: const [
    AppUiLocalizations.delegate,
    AppL10n.delegate,
    ...GlobalMaterialLocalizations.delegates,
  ],
  supportedLocales: AppL10n.supportedLocales,
  home: Scaffold(body: Center(child: child)),
);

void main() {
  testWidgets('只读可选文本接入应用手柄、放大镜与选区色', (tester) async {
    await tester.pumpWidget(_app(const AppSelectableText('alpha beta')));
    await tester.pumpAndSettle();

    final editable = tester.widget<EditableText>(find.byType(EditableText));
    expect(editable.readOnly, isTrue);
    expect(
      editable.selectionControls,
      same(textSelectionControlsFor(defaultTargetPlatform)),
    );
    expect(editable.magnifierConfiguration, same(textLoupeConfiguration));
    expect(editable.selectionColor, textSelectionColorOf(_theme().colorScheme));
  }, variant: _mobile);

  testWidgets('选择区域接入手柄、放大镜与选区色', (tester) async {
    await tester.pumpWidget(
      _app(const AppSelectionArea(child: Text('alpha beta'))),
    );
    await tester.pumpAndSettle();

    final region = tester.widget<SelectableRegion>(
      find.byType(SelectableRegion),
    );
    expect(
      region.selectionControls,
      same(textSelectionControlsFor(defaultTargetPlatform)),
    );
    expect(region.magnifierConfiguration, same(textLoupeConfiguration));
    expect(
      DefaultSelectionStyle.of(tester.element(find.byType(Text)))
          .selectionColor,
      textSelectionColorOf(_theme().colorScheme),
    );
  }, variant: _mobile);

  testWidgets('长按只读文本显示手柄并弹出放大镜', (tester) async {
    await tester.pumpWidget(
      _app(const AppSelectableText('some words to look at')),
    );
    await tester.pumpAndSettle();

    final gesture = await tester.startGesture(
      tester.getCenter(find.byType(EditableText)),
    );
    await tester.pump(const Duration(milliseconds: 600));
    await tester.pump();

    final editable = tester.state<EditableTextState>(find.byType(EditableText));
    expect(editable.selectionOverlay?.handlesVisible, isTrue);
    expect(find.byType(TextLoupe), findsOneWidget);

    await gesture.up();
    await tester.pumpAndSettle();
  }, variant: _mobile);

  testWidgets('桌面端长按不出放大镜', (tester) async {
    await tester.pumpWidget(
      _app(const AppSelectableText('some words to look at')),
    );
    await tester.pumpAndSettle();

    final gesture = await tester.startGesture(
      tester.getCenter(find.byType(EditableText)),
    );
    await tester.pump(const Duration(milliseconds: 600));
    await tester.pump();

    expect(find.byType(TextLoupe), findsNothing);

    await gesture.up();
    await tester.pumpAndSettle();
  }, variant: _desktop);

  testWidgets('富文本可选文本保留文本样式', (tester) async {
    await tester.pumpWidget(
      _app(
        const AppSelectableText.rich(
          TextSpan(
            text: 'bold',
            style: TextStyle(fontWeight: FontWeight.bold),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    final editable = tester.widget<EditableText>(find.byType(EditableText));
    expect(editable.selectionControls, isNotNull);
    expect(find.text('bold'), findsOneWidget);
  }, variant: _mobile);
}
