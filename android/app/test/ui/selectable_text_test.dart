import 'dart:io';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter/foundation.dart' show defaultTargetPlatform;
import 'package:flutter/services.dart';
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

  testWidgets('长按选择后可全选并复制', (tester) async {
    final clipboard = <Object?>[];
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      SystemChannels.platform,
      (call) async {
        if (call.method == 'Clipboard.setData') {
          clipboard.add(call.arguments);
        }
        return null;
      },
    );
    addTearDown(
      () => tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
        SystemChannels.platform,
        null,
      ),
    );

    await tester.pumpWidget(_app(const AppSelectableText('alpha beta')));
    await tester.pumpAndSettle();
    await tester.longPress(find.byType(EditableText));
    await tester.pumpAndSettle();

    expect(find.text('Copy'), findsOneWidget);
    expect(find.text('Select all'), findsOneWidget);

    await tester.tap(find.text('Select all'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 230));
    await tester.pump(const Duration(milliseconds: 80));
    await tester.pumpAndSettle();

    final editable = tester.state<EditableTextState>(find.byType(EditableText));
    final value = editable.textEditingValue;
    expect(value.selection.textInside(value.text), 'alpha beta');
    expect(find.text('Copy'), findsOneWidget);
    expect(find.text('Select all'), findsNothing);

    await tester.tap(find.text('Copy'));
    await tester.pumpAndSettle();

    expect(clipboard, contains(containsPair('text', 'alpha beta')));
    expect(find.text('Copy'), findsNothing);
  }, variant: _mobile);

  test('lib 中不再直接使用 Material 可选文本', () {
    const allowed = {'lib/ui/selectable_text.dart'};
    final offenders = <String>[];
    for (final entity in Directory('lib').listSync(recursive: true)) {
      if (entity is! File || !entity.path.endsWith('.dart')) {
        continue;
      }
      final path = entity.path.replaceAll('\\', '/');
      if (allowed.contains(path)) {
        continue;
      }
      if (RegExp(r'\bSelectableText\b|\bSelectionArea\b')
          .hasMatch(entity.readAsStringSync())) {
        offenders.add(path);
      }
    }
    expect(
      offenders,
      isEmpty,
      reason: '只读可选文本请改用 AppSelectableText / AppSelectionArea',
    );
  });
}
