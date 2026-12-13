import 'dart:async';

import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter/foundation.dart'
    show ValueNotifier, debugDefaultTargetPlatformOverride;
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

const _loupeSize = Size(115, 85);
const _loupeEdgeInset = 8.0 + 115 / 2;

MagnifierInfo _infoAt(double x) => MagnifierInfo(
  globalGesturePosition: Offset(x, 100),
  caretRect: Rect.fromLTWH(x, 90, 0, 20),
  fieldBounds: const Rect.fromLTWH(0, 0, 800, 600),
  currentLineBoundaries: const Rect.fromLTWH(0, 90, 800, 20),
);

Widget _host() => MaterialApp(
  theme: buildAppTheme(
    const AppThemeSpec(
      seedColor: Color(0xFF007AFF),
      brightness: Brightness.light,
    ),
  ),
  home: const Scaffold(body: SizedBox()),
);

ValueNotifier<MagnifierInfo> _notifier(double x) {
  final info = ValueNotifier(_infoAt(x));
  addTearDown(info.dispose);
  return info;
}

void main() {
  testWidgets('桌面端不提供放大镜', (tester) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.windows;
    addTearDown(() => debugDefaultTargetPlatformOverride = null);
    await tester.pumpWidget(_host());

    final built = textLoupeConfiguration.magnifierBuilder(
      tester.element(find.byType(SizedBox)),
      MagnifierController(),
      _notifier(100),
    );

    expect(built, isNull);
  });

  testWidgets('移动端放大镜为 115×85 并跟随手指', (tester) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.android;
    addTearDown(() => debugDefaultTargetPlatformOverride = null);
    await tester.pumpWidget(_host());
    final controller = MagnifierController();
    final info = _notifier(100);

    unawaited(
      controller.show(
        context: tester.element(find.byType(SizedBox)),
        builder: (_) => TextLoupe(controller: controller, magnifierInfo: info),
      ),
    );
    await tester.pumpAndSettle();

    expect(controller.shown, isTrue);
    final size = tester.widget<RawMagnifier>(find.byType(RawMagnifier)).size;
    expect(size.width, closeTo(_loupeSize.width, 0.5));
    expect(size.height, closeTo(_loupeSize.height, 0.5));
    final first = tester.getCenter(find.byType(RawMagnifier));
    expect(first.dx, closeTo(100, 0.5));

    info.value = _infoAt(200);
    await tester.pumpAndSettle();
    expect(tester.getCenter(find.byType(RawMagnifier)).dx, closeTo(200, 0.5));

    info.value = _infoAt(0);
    await tester.pumpAndSettle();
    expect(
      tester.getCenter(find.byType(RawMagnifier)).dx,
      closeTo(_loupeEdgeInset, 0.5),
    );

    unawaited(controller.hide());
    await tester.pumpAndSettle();
    expect(controller.overlayEntry, isNull);
    expect(find.byType(RawMagnifier), findsNothing);
  });

  testWidgets('放大镜出现与收回均带缩放动画', (tester) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.android;
    addTearDown(() => debugDefaultTargetPlatformOverride = null);
    await tester.pumpWidget(_host());
    final controller = MagnifierController();
    final info = _notifier(100);

    unawaited(
      controller.show(
        context: tester.element(find.byType(SizedBox)),
        builder: (_) => TextLoupe(controller: controller, magnifierInfo: info),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 16));

    expect(
      tester.widget<RawMagnifier>(find.byType(RawMagnifier)).size.width,
      lessThan(_loupeSize.width),
    );

    await tester.pumpAndSettle();
    expect(
      tester.widget<RawMagnifier>(find.byType(RawMagnifier)).size.width,
      closeTo(_loupeSize.width, 0.5),
    );

    unawaited(controller.hide());
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 80));
    expect(
      tester.widget<RawMagnifier>(find.byType(RawMagnifier)).size.width,
      lessThan(_loupeSize.width),
    );

    await tester.pumpAndSettle();
    expect(find.byType(RawMagnifier), findsNothing);
  });
}
