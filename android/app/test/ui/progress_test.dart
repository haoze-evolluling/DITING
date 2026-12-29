import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/note_card.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

Widget _app(Widget child, {bool reducedMotion = false}) {
  return MaterialApp(
    theme: buildAppTheme(
      const AppThemeSpec(
        seedColor: Color(0xFF007AFF),
        brightness: Brightness.light,
      ),
    ),
    home: Builder(
      builder: (context) => MediaQuery(
        data: MediaQuery.of(context).copyWith(disableAnimations: reducedMotion),
        child: Scaffold(body: Center(child: child)),
      ),
    ),
  );
}

void main() {
  testWidgets('ProgressLine 委托 CommonLinearProgress', (tester) async {
    await tester.pumpWidget(
      _app(
        const SizedBox(
          width: 200,
          child: ProgressLine(value: 0.5, minHeight: 8, color: Colors.red),
        ),
      ),
    );
    expect(find.byType(CommonLinearProgress), findsOneWidget);
    expect(find.byType(LinearProgressIndicator), findsNothing);
    final progress = tester.widget<CommonLinearProgress>(
      find.byType(CommonLinearProgress),
    );
    expect(progress.value, 0.5);
    expect(progress.minHeight, 8);
    expect(progress.color, Colors.red);
  });

  testWidgets('减少动画时不确定进度条不持续动画', (tester) async {
    await tester.pumpWidget(
      _app(
        const SizedBox(width: 200, child: CommonLinearProgress()),
        reducedMotion: true,
      ),
    );
    await tester.pump(const Duration(milliseconds: 500));
    expect(tester.binding.hasScheduledFrame, isFalse);
  });

  testWidgets('默认不确定进度条持续动画', (tester) async {
    await tester.pumpWidget(
      _app(const SizedBox(width: 200, child: CommonLinearProgress())),
    );
    await tester.pump(const Duration(milliseconds: 500));
    expect(tester.binding.hasScheduledFrame, isTrue);
  });

  testWidgets('CommonScaffold 加载态使用 CommonLinearProgress', (tester) async {
    tester.view.physicalSize = const Size(400, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(
      MaterialApp(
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
        home: const ViewScope(
          size: Size(400, 800),
          isMobile: true,
          child: CommonScaffold(
            title: '加载',
            isLoading: true,
            body: SizedBox.shrink(),
          ),
        ),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 100));

    expect(find.byType(CommonLinearProgress), findsOneWidget);
    expect(find.byType(LinearProgressIndicator), findsNothing);
  });
}
