import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

const _seed = Color(0xFF007AFF);

void main() {
  test('选区底色浅色 0.2、深色 0.35', () {
    final light = ColorScheme.fromSeed(seedColor: _seed);
    final dark = ColorScheme.fromSeed(
      seedColor: _seed,
      brightness: Brightness.dark,
    );

    expect(textSelectionColorOf(light), light.primary.withValues(alpha: 0.2));
    expect(textSelectionColorOf(dark), dark.primary.withValues(alpha: 0.35));
  });

  test('应用主题使用选区底色与光标色', () {
    final theme = buildAppTheme(
      const AppThemeSpec(seedColor: _seed, brightness: Brightness.light),
    );

    expect(
      theme.textSelectionTheme.selectionColor,
      textSelectionColorOf(theme.colorScheme),
    );
    expect(theme.textSelectionTheme.cursorColor, theme.colorScheme.primary);
  });

  test('触摸端手柄尺寸与锚点', () {
    final controls = textSelectionControlsFor(TargetPlatform.android);

    expect(controls, isA<TextSelectionHandleControls>());
    expect(controls.getHandleSize(20), const Size(16.5, 33.5));
    expect(
      controls.getHandleAnchor(TextSelectionHandleType.left, 20),
      const Offset(8.25, 33.5),
    );
    expect(
      controls.getHandleAnchor(TextSelectionHandleType.right, 20),
      const Offset(8.25, 20),
    );
    expect(
      controls.getHandleAnchor(TextSelectionHandleType.collapsed, 20),
      const Offset(8.25, 26.75),
    );
  });

  test('桌面端手柄为空且锚点在原点', () {
    final controls = textSelectionControlsFor(TargetPlatform.windows);

    expect(controls, isA<TextSelectionHandleControls>());
    expect(controls.getHandleSize(20), Size.zero);
    expect(
      controls.getHandleAnchor(TextSelectionHandleType.left, 20),
      Offset.zero,
    );
  });

  testWidgets('触摸端左右手柄朝向不同', (tester) async {
    final controls = textSelectionControlsFor(TargetPlatform.android);
    late BuildContext context;
    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData(colorScheme: ColorScheme.fromSeed(seedColor: _seed)),
        home: Builder(
          builder: (inner) {
            context = inner;
            return const SizedBox();
          },
        ),
      ),
    );

    final left = controls.buildHandle(
      context,
      TextSelectionHandleType.left,
      20,
    );
    final right = controls.buildHandle(
      context,
      TextSelectionHandleType.right,
      20,
    );
    final collapsed = controls.buildHandle(
      context,
      TextSelectionHandleType.collapsed,
      20,
    );

    expect(left, isNot(isA<Transform>()));
    expect(
      right,
      isA<Transform>().having(
        (transform) => transform.transform.entry(0, 0),
        'cos(angle)',
        closeTo(-1, 1e-9),
      ),
    );
    expect(
      collapsed,
      isA<SizedBox>().having((box) => box.width, 'width', 16.5),
    );
  });

  testWidgets('触摸端手柄按 16.5×33.5 绘制', (tester) async {
    final controls = textSelectionControlsFor(TargetPlatform.android);
    late BuildContext context;
    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData(colorScheme: ColorScheme.fromSeed(seedColor: _seed)),
        home: Builder(
          builder: (inner) {
            context = inner;
            return const SizedBox();
          },
        ),
      ),
    );

    final handle = controls.buildHandle(
      context,
      TextSelectionHandleType.left,
      20,
    );

    expect(
      handle,
      isA<SizedBox>()
          .having((box) => box.width, 'width', 16.5)
          .having((box) => box.height, 'height', 33.5)
          .having((box) => box.child, 'child', isA<CustomPaint>()),
    );
  });
}
