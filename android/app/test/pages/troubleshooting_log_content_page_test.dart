import 'package:diting_android/app/bootstrap.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/data/native/troubleshooting_log_bridge.dart';
import 'package:diting_android/pages/hub/troubleshooting/troubleshooting_log_content_page.dart';
import 'package:diting_android/state/troubleshooting_log_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  test('小日志保持单块原文', () {
    const text = 'line 1\nline 2\n';
    expect(splitLogContentChunks(text), [text]);
  });

  test('大日志按行分块且拼接还原原文', () {
    final lines = [
      for (var index = 0; index < 1000; index++) 'line $index ${'x' * 40}',
    ];
    final text = lines.join('\n');
    final chunks = splitLogContentChunks(text, maxChars: 600, maxLines: 20);
    expect(chunks.length, greaterThan(1));
    expect(chunks.join('\n'), text);
    for (final chunk in chunks) {
      expect(chunk.length, lessThanOrEqualTo(600));
      expect('\n'.allMatches(chunk).length + 1, lessThanOrEqualTo(20));
    }
  });

  test('超长单行按字符上限切分', () {
    final text = 'x' * 1500;
    final chunks = splitLogContentChunks(text, maxChars: 600);
    expect(chunks.length, 3);
    expect(chunks.join(), text);
    expect(chunks.every((chunk) => chunk.length <= 600), isTrue);
  });

  testWidgets('大日志只构建视口内的文本块', (tester) async {
    tester.view.physicalSize = const Size(400, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final content = [
      for (var index = 0; index < 4000; index++) 'line $index ${'x' * 40}',
    ].join('\n');
    final chunks = splitLogContentChunks(content);
    expect(chunks.length, greaterThan(10));

    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          troubleshootingLogBridgeProvider.overrideWithValue(
            _FakeLogBridge(content),
          ),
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
          home: const TroubleshootingLogContentPage(
            kind: TroubleshootLogKind.runtime,
            name: 'runtime.log',
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(tester.takeException(), isNull);
    final built = find.byType(AppSelectableText).evaluate().length;
    expect(built, greaterThan(0));
    expect(built, lessThan(chunks.length));
  });

  testWidgets('截断提示与短日志保持显示', (tester) async {
    tester.view.physicalSize = const Size(400, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          troubleshootingLogBridgeProvider.overrideWithValue(
            _FakeLogBridge('line 1\nline 2'),
          ),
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
          home: const TroubleshootingLogContentPage(
            kind: TroubleshootLogKind.runtime,
            name: 'runtime.log',
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(tester.takeException(), isNull);
    expect(find.text('line 1\nline 2'), findsOneWidget);
    expect(find.textContaining('内容过长'), findsOneWidget);
  });
}

class _FakeLogBridge extends TroubleshootingLogBridge {
  _FakeLogBridge(this.content);

  final String content;

  @override
  Future<TroubleshootLogRead> readByName({
    required TroubleshootLogKind kind,
    required String name,
  }) async {
    return TroubleshootLogRead(content: content, truncated: true);
  }

  @override
  Future<bool> shareByName({
    required TroubleshootLogKind kind,
    required String name,
  }) async {
    return true;
  }
}
