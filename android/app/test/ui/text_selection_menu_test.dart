import 'dart:async';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/l10n/ui_strings.dart';
import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

const _desktop = TargetPlatformVariant({
  TargetPlatform.macOS,
  TargetPlatform.windows,
  TargetPlatform.linux,
});

const _mobile = TargetPlatformVariant({
  TargetPlatform.android,
  TargetPlatform.iOS,
});

Future<TextEditingController> _pumpField(
  WidgetTester tester, {
  TransitionBuilder? builder,
}) async {
  final controller = TextEditingController(text: 'alpha beta');
  addTearDown(controller.dispose);
  await tester.pumpWidget(
    _testApp(
      Center(
        child: SizedBox(
          width: 300,
          child: TextField(
            controller: controller,
            contextMenuBuilder: TextSelectionMenu.editableText,
          ),
        ),
      ),
      builder: builder,
    ),
  );
  await tester.pumpAndSettle();
  return controller;
}

Future<void> _doubleTap(WidgetTester tester, Finder finder) async {
  await tester.tap(finder);
  await tester.pump(kDoubleTapMinTime);
  await tester.tap(finder);
  await tester.pumpAndSettle();
}

Future<void> _rightClick(WidgetTester tester, Finder finder) async {
  await tester.tap(
    finder,
    buttons: kSecondaryButton,
    kind: PointerDeviceKind.mouse,
  );
  await tester.pumpAndSettle();
}

bool _toolbarShown(WidgetTester tester) => tester
    .state<EditableTextState>(find.byType(EditableText))
    .selectionOverlay!
    .toolbarIsVisible;

Finder _paneFinder(WidgetTester tester) => find
    .ancestor(of: find.text('Copy'), matching: find.byType(DecoratedBox))
    .first;

Rect _paintedMenu(WidgetTester tester) => ElasticPress.paintBoundsOf(
  tester.renderObject<RenderBox>(_paneFinder(tester)),
);

double _menuScale(WidgetTester tester) {
  final menu = _paneFinder(tester);
  return tester.getRect(menu).width / tester.getSize(menu).width;
}

Future<void> _expectAnotherMenu(
  WidgetTester tester,
  String label, {
  bool labelLeaves = true,
}) async {
  final first = ModalRoute.of(tester.element(find.text(label)))!;

  await tester.tap(find.text(label));
  await tester.pump();
  await tester.pump();
  expect(first.isActive, isFalse);

  await tester.pump(const Duration(milliseconds: 230));
  if (labelLeaves) {
    expect(find.text(label), findsNothing);
  }
  expect(_menuScale(tester), closeTo(0.2, 0.001));

  await tester.pump(const Duration(milliseconds: 80));
  expect(_menuScale(tester), inExclusiveRange(0.25, 0.95));

  await tester.pumpAndSettle();
  expect(_menuScale(tester), closeTo(1, 0.001));
  expect(ModalRoute.of(tester.element(find.text('Copy'))), isNot(same(first)));
}

List<bool> _dividers(WidgetTester tester) => [
  for (final box in tester.widgetList<ColoredBox>(
    find.descendant(
      of: find.byType(ElasticPress),
      matching: find.byType(ColoredBox),
    ),
  ))
    box.color.a > 0,
];

void main() {
  testWidgets('触摸选中打开编辑菜单', (tester) async {
    await _pumpField(tester);

    await _doubleTap(tester, find.byType(TextField));

    expect(find.byType(CommonPopupMenu), findsNothing);
    expect(find.text('Copy'), findsOneWidget);
  }, variant: _mobile);

  testWidgets('全选后菜单关闭并在新选区重开', (tester) async {
    final controller = await _pumpField(tester);
    await _doubleTap(tester, find.byType(TextField));

    await _expectAnotherMenu(tester, 'Select all');

    expect(controller.selection.textInside(controller.text), 'alpha beta');
    expect(find.text('Copy'), findsOneWidget);
    expect(find.text('Select all'), findsNothing);
    expect(_toolbarShown(tester), isTrue);
  }, variant: _mobile);

  testWidgets('按住菜单会整体放大并跟随外拉', (tester) async {
    await _pumpField(tester);
    await _doubleTap(tester, find.byType(TextField));
    final rest = _paintedMenu(tester);

    final press = await tester.startGesture(
      tester.getCenter(find.text('Copy')),
    );
    await tester.pumpAndSettle();
    final held = _paintedMenu(tester);

    expect(held.width, closeTo(rest.width + 16, 0.1));
    expect(held.height / rest.height, closeTo(held.width / rest.width, 1e-3));
    expect((held.center - rest.center).distance, lessThan(0.1));

    await press.moveBy(const Offset(0, 200));
    await tester.pumpAndSettle();

    expect(
      _paintedMenu(tester).center.dy - rest.center.dy,
      inInclusiveRange(0.5, 1),
    );

    await press.cancel();
    await tester.pumpAndSettle();

    expect(_paintedMenu(tester), rectMoreOrLessEquals(rest, epsilon: 0.1));
  }, variant: _mobile);

  testWidgets('展开后的卡片按住不放大', (tester) async {
    tester.view.physicalSize = const Size(180, 600);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await _pumpField(tester);
    await _doubleTap(tester, find.byType(TextField));
    await tester.tap(find.byIcon(TablerIcons.chevron_right));
    await tester.pumpAndSettle();
    final rest = _paintedMenu(tester);

    final press = await tester.startGesture(
      tester.getCenter(find.text('Select all')),
    );
    await tester.pumpAndSettle();

    expect(_paintedMenu(tester), rectMoreOrLessEquals(rest, epsilon: 0.1));

    await press.cancel();
    await tester.pumpAndSettle();
  }, variant: _mobile);

  testWidgets('按住菜单项隐藏两侧分隔线', (tester) async {
    await _pumpField(tester);
    await _doubleTap(tester, find.byType(TextField));
    final rest = _dividers(tester);
    expect(rest, everyElement(isTrue));

    final press = await tester.startGesture(
      tester.getCenter(find.text('Copy')),
    );
    await tester.pump(kPressTimeout);
    await tester.pumpAndSettle();

    expect(_dividers(tester), [false, false, ...rest.skip(2)]);

    await press.cancel();
    await tester.pumpAndSettle();

    expect(_dividers(tester), rest);
  }, variant: _mobile);

  testWidgets('光标处提供选择单词', (tester) async {
    final controller = await _pumpField(tester);
    await tester.tap(find.byType(TextField));
    await tester.pumpAndSettle();
    controller.selection = const TextSelection.collapsed(offset: 2);
    await tester.pump();
    tester.state<EditableTextState>(find.byType(EditableText)).showToolbar();
    await tester.pumpAndSettle();

    await tester.tap(find.text('Select'));
    await tester.pumpAndSettle();

    expect(controller.selection.textInside(controller.text), 'alpha');
    expect(find.text('Copy'), findsOneWidget);
  }, variant: _mobile);

  testWidgets('等待重开的菜单不响应点击', (tester) async {
    final navigator = GlobalKey<NavigatorState>();
    var picked = 0;
    final items = ValueNotifier([
      CommonPopupMenuItem(label: 'Paste', onPressed: () => picked++),
    ]);
    final selection = ValueNotifier(const Rect.fromLTWH(180, 200, 40, 20));
    addTearDown(items.dispose);
    addTearDown(selection.dispose);
    await tester.pumpWidget(
      _testApp(const SizedBox.expand(), navigatorKey: navigator),
    );
    await tester.pumpAndSettle();
    unawaited(
      navigator.currentState!.push(
        EditMenuRoute(
          barrierLabel: 'close',
          items: items,
          selection: selection,
          follows: true,
        ),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 100));

    await tester.tapAt(tester.getCenter(find.text('Paste')));
    await tester.pumpAndSettle();

    expect(picked, 0);
  });

  testWidgets('桌面右键打开弹出菜单', (tester) async {
    final controller = await _pumpField(tester);

    await _rightClick(tester, find.byType(TextField));

    expect(find.byType(CommonPopupMenu), findsOneWidget);

    await tester.tap(find.text('Select all'));
    await tester.pumpAndSettle();

    expect(controller.selection.textInside(controller.text), 'alpha beta');
    expect(find.byType(CommonPopupMenu), findsNothing);
  }, variant: _desktop);

  testWidgets('选择区域全选后重开菜单', (tester) async {
    await tester.pumpWidget(
      _testApp(
        SelectionArea(
          contextMenuBuilder: TextSelectionMenu.selectableRegion,
          child: const Text('alpha beta'),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.longPress(find.text('alpha beta'));
    await tester.pumpAndSettle();

    await _expectAnotherMenu(tester, 'Select all', labelLeaves: false);

    expect(find.text('Copy'), findsOneWidget);
  }, variant: _mobile);

  testWidgets('右到左时发光跟随按住项', (tester) async {
    tester.view.physicalSize = const Size(280, 600);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final navigator = GlobalKey<NavigatorState>();
    final items = ValueNotifier([
      for (final label in ['Copy', 'Paste', 'Select all'])
        CommonPopupMenuItem(label: label, onPressed: () {}),
    ]);
    final selection = ValueNotifier(const Rect.fromLTWH(120, 200, 40, 20));
    addTearDown(items.dispose);
    addTearDown(selection.dispose);
    await tester.pumpWidget(
      _testApp(
        const SizedBox.expand(),
        navigatorKey: navigator,
        builder: (context, child) => Directionality(
          textDirection: TextDirection.rtl,
          child: LiquidGlassScope(
            enabled: true,
            quality: LiquidGlassQuality.standard,
            child: child!,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    unawaited(
      navigator.currentState!.push(
        EditMenuRoute(
          barrierLabel: 'close',
          items: items,
          selection: selection,
        ),
      ),
    );
    await tester.pumpAndSettle();

    final pane = tester.getRect(find.byType(LiquidGlass));
    final held = tester.getCenter(find.text('Paste'));
    final press = await tester.startGesture(held);
    await tester.pump(kPressTimeout);
    await tester.pumpAndSettle();

    final glow = tester.widget<LiquidGlass>(find.byType(LiquidGlass)).glow!;
    expect(glow.center.dx, closeTo(held.dx - pane.left, 0.5));

    await press.cancel();
    await tester.pumpAndSettle();
  }, variant: _mobile);
}

Widget _testApp(
  Widget child, {
  GlobalKey<NavigatorState>? navigatorKey,
  TransitionBuilder? builder,
}) {
  return MaterialApp(
    navigatorKey: navigatorKey,
    theme: buildAppTheme(
      const AppThemeSpec(
        seedColor: Color(0xFF007AFF),
        brightness: Brightness.light,
      ),
    ),
    locale: const Locale('en'),
    localizationsDelegates: const [
      AppUiLocalizations.delegate,
      AppL10n.delegate,
      ...GlobalMaterialLocalizations.delegates,
    ],
    supportedLocales: AppL10n.supportedLocales,
    builder: builder,
    home: Builder(
      builder: (context) => MeasureScope(
        measure: Measure.of(context, 1),
        child: Scaffold(body: Center(child: child)),
      ),
    ),
  );
}
