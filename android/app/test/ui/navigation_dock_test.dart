import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

const _labels = ['首页与订阅', '日志', '设置', '关于'];
const _fiveLabels = ['首页', '订阅', '日志', '流量', '设置'];

final _items = find.byWidgetPredicate(
  (widget) => widget.runtimeType.toString() == '_FloatingBarItem',
);

List<NavigationDockDestination> _destinations(List<String> labels) => [
  for (final label in labels)
    NavigationDockDestination(icon: Icons.circle, label: label),
];

Future<void> _pumpDock(
  WidgetTester tester, {
  required List<String> labels,
  ValueChanged<int>? onSelected,
  Size size = const Size(320, 640),
}) async {
  tester.view.physicalSize = size;
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  await tester.pumpWidget(
    _shell(
      Scaffold(
        body: const SizedBox.expand(),
        bottomNavigationBar: NavigationDock(
          destinations: _destinations(labels),
          selectedIndex: 0,
          onSelected: onSelected ?? (_) {},
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

List<Rect> _itemRects(WidgetTester tester, int count) => [
  for (var index = 0; index < count; index++) tester.getRect(_items.at(index)),
];

Widget _shell(Widget child) {
  return MaterialApp(
    theme: buildAppTheme(
      AppThemeSpec(
        seedColor: const Color(0xFF007AFF),
        brightness: Brightness.light,
      ),
    ),
    home: child,
  );
}

void main() {
  test('标题较宽的目的项分到更宽的 cell', () {
    final lenses = NavigationDock.restingLensesOf(300, const [50, 20, 20, 20]);

    expect(lenses, hasLength(4));
    expect(lenses.first.start, moreOrLessEquals(4, epsilon: 0.001));
    expect(
      lenses.last.start + lenses.last.width,
      moreOrLessEquals(296, epsilon: 0.001),
    );
    expect(lenses[0].width, greaterThan(lenses[1].width));
    expect(lenses[0].width, moreOrLessEquals(86.788, epsilon: 0.01));
    expect(lenses[1].width, moreOrLessEquals(76.654, epsilon: 0.01));
  });

  testWidgets('点按 cell 边缘按实际 cell 命中', (tester) async {
    final changes = <int>[];
    await _pumpDock(tester, labels: _labels, onSelected: changes.add);
    final rects = _itemRects(tester, _labels.length);

    await tester.tapAt(Offset(rects[0].right - 1, rects[0].center.dy));
    await tester.pumpAndSettle();
    expect(changes, isEmpty);

    await tester.tapAt(Offset(rects[0].right + 1, rects[1].center.dy));
    await tester.pumpAndSettle();
    expect(changes, [1]);
  });

  testWidgets('窄屏五个目的项排成一行且互不重叠', (tester) async {
    await _pumpDock(tester, labels: _fiveLabels);
    expect(_items, findsNWidgets(5));
    final bar = tester.getRect(find.byType(FloatingNavigationBar));
    final rects = _itemRects(tester, _fiveLabels.length);

    for (var index = 1; index < rects.length; index++) {
      expect(
        rects[index].left,
        greaterThanOrEqualTo(rects[index - 1].right - 0.01),
      );
      expect(rects[index].center.dy, moreOrLessEquals(rects.first.center.dy));
    }
    expect(rects.first.left, greaterThanOrEqualTo(bar.left));
    expect(rects.last.right, lessThanOrEqualTo(bar.right));
  });

  testWidgets('五个目的项在宽屏停在最宽手机宽度', (tester) async {
    await _pumpDock(tester, labels: _fiveLabels, size: const Size(800, 800));

    expect(
      tester.getSize(find.byType(FloatingNavigationBar)).width,
      moreOrLessEquals(398, epsilon: 0.01),
    );
  });

  testWidgets('拖过多个 cell 后松手选中手指下的目的项', (tester) async {
    final changes = <int>[];
    await _pumpDock(tester, labels: _labels, onSelected: changes.add);
    final rects = _itemRects(tester, _labels.length);

    final gesture = await tester.startGesture(rects[0].center);
    await tester.pump(const Duration(milliseconds: 16));
    await gesture.moveTo(rects[2].center);
    await tester.pump(const Duration(milliseconds: 16));
    for (var elapsed = 0; elapsed < 400; elapsed += 16) {
      await tester.pump(const Duration(milliseconds: 16));
    }
    await tester.pump(const Duration(milliseconds: 200));
    await gesture.up();
    await tester.pump();

    expect(changes, [2]);
    await tester.pumpAndSettle();
  });
}
