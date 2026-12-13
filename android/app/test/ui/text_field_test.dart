import 'dart:io';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter/foundation.dart' show defaultTargetPlatform;
import 'package:flutter/gestures.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

const _seed = Color(0xFF007AFF);

ThemeData _theme() => buildAppTheme(
  const AppThemeSpec(seedColor: _seed, brightness: Brightness.light),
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

EditableText _editable(WidgetTester tester) =>
    tester.widget<EditableText>(find.byType(EditableText));

void _expectSensitive(EditableText editable) {
  expect(editable.autocorrect, isFalse);
  expect(editable.enableSuggestions, isFalse);
  expect(editable.enableIMEPersonalizedLearning, isFalse);
  expect(editable.smartDashesType, SmartDashesType.disabled);
  expect(editable.smartQuotesType, SmartQuotesType.disabled);
}

void main() {
  testWidgets('AppTextField 接入应用手柄、放大镜与菜单', (tester) async {
    final controller = TextEditingController(text: 'alpha beta');
    addTearDown(controller.dispose);
    await tester.pumpWidget(_app(AppTextField(controller: controller)));
    await tester.pumpAndSettle();
    await tester.tap(find.byType(EditableText));
    await tester.pump();

    final editable = _editable(tester);
    expect(
      editable.selectionControls,
      same(textSelectionControlsFor(defaultTargetPlatform)),
    );
    expect(editable.magnifierConfiguration, same(textLoupeConfiguration));
    expect(editable.selectionColor, textSelectionColorOf(_theme().colorScheme));

    await tester.tap(find.byType(EditableText));
    await tester.pump(kDoubleTapMinTime);
    await tester.tap(find.byType(EditableText));
    await tester.pumpAndSettle();

    expect(find.byType(ElasticPress), findsOneWidget);
    expect(find.byType(TextSelectionToolbar), findsNothing);
  }, variant: const TargetPlatformVariant({TargetPlatform.android}));

  testWidgets('AppTextFormField 接入应用手柄与放大镜', (tester) async {
    final controller = TextEditingController(text: 'alpha beta');
    addTearDown(controller.dispose);
    await tester.pumpWidget(_app(AppTextFormField(controller: controller)));
    await tester.pumpAndSettle();

    final editable = _editable(tester);
    expect(
      editable.selectionControls,
      same(textSelectionControlsFor(defaultTargetPlatform)),
    );
    expect(editable.magnifierConfiguration, same(textLoupeConfiguration));
    expect(editable.autocorrect, isTrue);
    expect(editable.enableSuggestions, isTrue);
  }, variant: const TargetPlatformVariant({TargetPlatform.android}));

  testWidgets('敏感输入框关闭自动纠错、建议与键盘学习', (tester) async {
    final controller = TextEditingController();
    addTearDown(controller.dispose);
    await tester.pumpWidget(
      _app(AppTextField(controller: controller, sensitive: true)),
    );
    await tester.pumpAndSettle();

    _expectSensitive(_editable(tester));
  }, variant: const TargetPlatformVariant({TargetPlatform.android}));

  testWidgets('敏感表单输入框关闭自动纠错、建议与键盘学习', (tester) async {
    final controller = TextEditingController();
    addTearDown(controller.dispose);
    await tester.pumpWidget(
      _app(AppTextFormField(controller: controller, sensitive: true)),
    );
    await tester.pumpAndSettle();

    _expectSensitive(_editable(tester));
  }, variant: const TargetPlatformVariant({TargetPlatform.android}));

  testWidgets('密码输入框关闭键盘辅助并可切换可见性', (tester) async {
    final controller = TextEditingController(text: 'secret');
    addTearDown(controller.dispose);
    await tester.pumpWidget(_app(SecretTextFormField(controller: controller)));
    await tester.pumpAndSettle();

    expect(_editable(tester).obscureText, isTrue);
    _expectSensitive(_editable(tester));

    await tester.tap(find.byIcon(TablerIcons.eye));
    await tester.pumpAndSettle();

    expect(_editable(tester).obscureText, isFalse);
  }, variant: const TargetPlatformVariant({TargetPlatform.android}));

  testWidgets('搜索框接入应用手柄并保持输入回调', (tester) async {
    var changed = '';
    await tester.pumpWidget(
      _app(SearchField(onChanged: (value) => changed = value)),
    );
    await tester.pumpAndSettle();

    expect(
      _editable(tester).selectionControls,
      same(textSelectionControlsFor(defaultTargetPlatform)),
    );

    await tester.enterText(find.byType(EditableText), 'proxy');
    expect(changed, 'proxy');
  }, variant: const TargetPlatformVariant({TargetPlatform.android}));

  testWidgets('输入与提交回调保持正常', (tester) async {
    var changed = '';
    var submitted = '';
    final controller = TextEditingController();
    addTearDown(controller.dispose);
    await tester.pumpWidget(
      _app(
        AppTextField(
          controller: controller,
          textInputAction: TextInputAction.done,
          onChanged: (value) => changed = value,
          onSubmitted: (value) => submitted = value,
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(EditableText), 'alpha');
    expect(changed, 'alpha');

    await tester.testTextInput.receiveAction(TextInputAction.done);
    expect(submitted, 'alpha');
  }, variant: const TargetPlatformVariant({TargetPlatform.android}));

  test('规则、表单与订阅页面使用应用输入框', () {
    const roots = [
      'lib/pages/rules',
      'lib/pages/forms',
      'lib/pages/subscriptions',
      'lib/pages/hub/rules',
      'lib/pages/hub/subscription',
      'lib/ui/input.dart',
      'lib/ui/search_field.dart',
    ];
    final pattern = RegExp(r'\bText(?:Form)?Field\(');
    final offenders = <String>[];
    for (final root in roots) {
      final files = FileSystemEntity.isDirectorySync(root)
          ? Directory(root)
                .listSync(recursive: true)
                .whereType<File>()
                .where((file) => file.path.endsWith('.dart'))
          : [File(root)];
      for (final file in files) {
        for (final line in file.readAsLinesSync()) {
          if (line.contains('AppTextField(') ||
              line.contains('AppTextFormField(')) {
            continue;
          }
          if (pattern.hasMatch(line)) {
            offenders.add('${file.path}: ${line.trim()}');
          }
        }
      }
    }
    expect(offenders, isEmpty, reason: '请改用 AppTextField / AppTextFormField');
  });
}
