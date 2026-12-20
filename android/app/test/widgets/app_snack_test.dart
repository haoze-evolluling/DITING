import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

Widget _app(Widget child) => MaterialApp(
  theme: buildAppTheme(
    const AppThemeSpec(
      seedColor: Color(0xFF007AFF),
      brightness: Brightness.light,
    ),
  ),
  locale: const Locale('zh'),
  localizationsDelegates: const [
    AppUiLocalizations.delegate,
    AppL10n.delegate,
    ...GlobalMaterialLocalizations.delegates,
  ],
  supportedLocales: AppL10n.supportedLocales,
  builder: (_, child) =>
      BannerHost(stacked: false, topInset: 0, child: child!),
  home: Scaffold(body: child),
);

void main() {
  group('横幅宽度阈值', () {
    test('汉字按两格、半角按一格计', () {
      expect(appTextDisplayWidth('已保存'), 6);
      expect(appTextDisplayWidth('Saved'), 5);
      expect(appTextDisplayWidth('已保存 Saved'), 12);
      expect(appTextDisplayWidth('⚠️'), 2);
    });

    test('恰好 15 格仍走横幅，超过则不走', () {
      expect(appTextFitsBanner('一二三四五六七'), isTrue);
      expect(appTextFitsBanner('一二三四五六七八'), isFalse);
      expect(appTextFitsBanner('123456789012345'), isTrue);
      expect(appTextFitsBanner('1234567890123456'), isFalse);
    });
  });

  group('长文案改走模态框', () {
    const longMessage = '已保存到 DITING-Root-CA.crt，可在「加密与凭据 → 安装证书」里选中它';

    testWidgets('短文案仍以横幅呈现', (tester) async {
      await tester.pumpWidget(
        _app(
          Builder(
            builder: (context) => TextButton(
              onPressed: () => showAppSnack(context, '已保存'),
              child: const Text('run'),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text('run'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 50));

      expect(find.text('已保存'), findsOneWidget);
      expect(find.byType(CommonDialog), findsNothing);
    });

    testWidgets('长文案弹出带标题的模态框', (tester) async {
      await tester.pumpWidget(
        _app(
          Builder(
            builder: (context) => TextButton(
              onPressed: () =>
                  showAppSnack(context, longMessage, duration: Duration.zero),
              child: const Text('run'),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text('run'));
      await tester.pumpAndSettle();

      expect(find.byType(CommonDialog), findsOneWidget);
      expect(find.text('提示'), findsOneWidget);
      expect(find.text(longMessage), findsOneWidget);

      await tester.tap(find.text('知道了'));
      await tester.pumpAndSettle();
      expect(find.byType(CommonDialog), findsNothing);
    });

    testWidgets('带回调的长文案提供「查看」并执行回调', (tester) async {
      var tapped = 0;
      await tester.pumpWidget(
        _app(
          Builder(
            builder: (context) => TextButton(
              onPressed: () => showAppBanner(
                context,
                longMessage,
                level: BannerLevel.warning,
                onTap: () => tapped++,
              ),
              child: const Text('run'),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text('run'));
      await tester.pumpAndSettle();

      expect(find.text('警告'), findsOneWidget);
      await tester.tap(find.text('查看'));
      await tester.pumpAndSettle();
      expect(tapped, 1);
      expect(find.byType(CommonDialog), findsNothing);
    });
  });
}