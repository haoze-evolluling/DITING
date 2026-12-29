import 'package:diting_android/app/bootstrap.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/pages/rules/batch_editor_page.dart';
import 'package:diting_android/state/rules_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

class _FakeRulesNotifier extends RulesNotifier {
  _FakeRulesNotifier(this._rules);

  final Map<RuleKind, List<MockRule>> _rules;

  @override
  Map<RuleKind, List<MockRule>> build() => _rules;

  @override
  void requestKind(RuleKind kind) {}

  @override
  Future<int> importRules(
    RuleKind kind,
    List<String> patterns, {
    String? target,
  }) async => patterns.length;
}

void main() {
  test('parseRuleLines 不复制或修改已有规则集合', () {
    final existing = {'dup.com'};
    final parsed = parseRuleLines(
      'dup.com\nnew.com\nnew.com\nbad#@#\n',
      existing: existing,
    );
    expect(parsed.accepted, ['new.com']);
    expect(parsed.duplicated, ['dup.com', 'new.com']);
    expect(parsed.rejected, ['bad#@#']);
    expect(existing, {'dup.com'});
  });

  testWidgets('批量编辑输入防抖后解析并识别已有重复', (tester) async {
    tester.view.physicalSize = const Size(400, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final rules = {
      for (final kind in RuleKind.values) kind: const <MockRule>[],
    };
    rules[RuleKind.block] = const [
      MockRule(
        id: 'block-1',
        pattern: 'dup.com',
        kind: RuleKind.block,
        source: RuleSource.user,
      ),
    ];
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          rulesProvider.overrideWith(() => _FakeRulesNotifier(rules)),
        ],
        child: MaterialApp(
          theme: buildAppTheme(
            const AppThemeSpec(
              seedColor: Color(0xFF007AFF),
              brightness: Brightness.light,
            ),
          ),
          localizationsDelegates: const [
            AppUiLocalizations.delegate,
            AppL10n.delegate,
            ...GlobalMaterialLocalizations.delegates,
          ],
          supportedLocales: AppL10n.supportedLocales,
          locale: const Locale('zh'),
          builder: (context, child) =>
              AppScopes(child: child ?? const SizedBox()),
          home: const BatchEditorPage(),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.enterText(
      find.byType(EditableText),
      'dup.com\nnew.com\nnew.com\nbad#@#',
    );
    await tester.pump();
    expect(find.text('bad#@#'), findsNothing);

    await tester.pump(const Duration(milliseconds: 250));
    expect(find.text('bad#@#'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
