import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/pages/appearance/wallpaper_page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  testWidgets('滑块轨道为滑块头预留内边距', (tester) async {
    await tester.pumpWidget(
      _testApp(
        Center(
          child: SizedBox(
            width: 240,
            child: CommonSlider(value: 0, onChanged: (_) {}),
          ),
        ),
      ),
    );
    await tester.pump();

    final sliderFinder = find.byType(Slider);
    final sliderRect = tester.getRect(sliderFinder);
    final renderFinder = find.byWidgetPredicate(
      (widget) => widget.runtimeType.toString() == '_SliderRenderObjectWidget',
      description: 'Slider 的轨道渲染对象',
    );
    final renderBox = tester.renderObject<RenderBox>(renderFinder);
    final theme = tester
        .widgetList<SliderTheme>(
          find.ancestor(of: sliderFinder, matching: find.byType(SliderTheme)),
        )
        .first
        .data;
    final track = theme.trackShape!
        .getPreferredRect(
          parentBox: renderBox,
          sliderTheme: theme,
          isEnabled: true,
          isDiscrete: false,
        )
        .shift(tester.getTopLeft(renderFinder));
    final thumbRadius =
        theme.thumbShape!.getPreferredSize(true, false).width / 2;

    expect(track.left - sliderRect.left, greaterThanOrEqualTo(thumbRadius));
    expect(sliderRect.right - track.right, greaterThanOrEqualTo(thumbRadius));
  });

  testWidgets('壁纸页滑块与卡片保持标准内边距', (tester) async {
    await tester.pumpWidget(
      _testApp(
        Center(
          child: SizedBox(
            width: 400,
            child: WallpaperSliderRow(
              label: '测试',
              value: 0.5,
              isCustom: false,
              onChanged: (_) {},
            ),
          ),
        ),
      ),
    );
    await tester.pump();

    final cardRect = tester.getRect(find.byType(CommonCard));
    final sliderRect = tester.getRect(find.byType(CommonSlider));

    expect(sliderRect.left - cardRect.left, 16);
    expect(cardRect.right - sliderRect.right, 16);
  });
}

Widget _testApp(Widget child) {
  return MaterialApp(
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
    home: Builder(
      builder: (context) => MeasureScope(
        measure: Measure.of(context, 1),
        child: Scaffold(body: Center(child: child)),
      ),
    ),
  );
}
