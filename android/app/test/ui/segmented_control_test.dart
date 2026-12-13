import 'dart:math' as math;

import 'package:diting_android/app/theme/manager.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

const _labels = ['全部', '进行中', '失败'];
const _ratio = 36 / 28;
const _liftX = 12 * _ratio;
const _liftY = 8 * _ratio;

final _control = find.byType(SegmentedControl<int>);
final _presses = find.descendant(
  of: _control,
  matching: find.byType(PressSurface),
);

Finder _thumb() => find.descendant(
  of: _control,
  matching: find.byWidgetPredicate(
    (widget) => widget.runtimeType.toString() == '_Thumb',
  ),
);

Future<void> _frames(WidgetTester tester, int milliseconds) async {
  for (var elapsed = 0; elapsed <= milliseconds; elapsed += 16) {
    await tester.pump(const Duration(milliseconds: 16));
  }
}

void main() {
  testWidgets('分段等宽，thumb 停在选中分段上', (tester) async {
    tester.view.physicalSize = const Size(400, 200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(_app(onChanged: (_) {}, value: 1));
    await tester.pumpAndSettle();

    expect(tester.getSize(_control), const Size(304, 44));
    final cell = (304 - 8) / 3;
    for (var index = 0; index < 3; index++) {
      expect(
        tester.getSize(_presses.at(index)).width,
        moreOrLessEquals(cell, epsilon: 0.01),
      );
    }
    expect(
      tester.getRect(_thumb()).left,
      moreOrLessEquals(tester.getRect(_presses.at(1)).left),
    );
    expect(tester.getSize(_thumb()).width, moreOrLessEquals(cell));
    expect(tester.getSize(_thumb()).height, 36);
  });

  testWidgets('按下 thumb 抬起并放大，松手落回原位', (tester) async {
    tester.view.physicalSize = const Size(400, 200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(_app(onChanged: (_) {}, value: 0));
    await tester.pumpAndSettle();
    final thumb = tester.getRect(_thumb());

    final gesture = await tester.startGesture(thumb.center);
    await tester.pump();
    await _frames(tester, 600);
    final lens = tester.getRect(_thumb());

    expect(lens.center.dx, moreOrLessEquals(thumb.center.dx));
    expect(
      lens.width,
      moreOrLessEquals(thumb.width + 2 * _liftX, epsilon: 0.2),
    );
    expect(
      lens.height,
      moreOrLessEquals(thumb.height + 2 * _liftY, epsilon: 0.2),
    );

    await gesture.up();
    await tester.pumpAndSettle();
    expect(tester.getRect(_thumb()).size.height, moreOrLessEquals(36));
  });

  testWidgets('拖动跟手，松手时按手指位置选中', (tester) async {
    tester.view.physicalSize = const Size(400, 200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final changes = <int>[];
    await tester.pumpWidget(_app(onChanged: changes.add, value: 0));
    await tester.pumpAndSettle();

    final start = tester.getCenter(_thumb());
    final gesture = await tester.startGesture(start);
    await gesture.moveBy(const Offset(120, 0));
    await tester.pump(const Duration(milliseconds: 16));
    expect(tester.getCenter(_thumb()).dx, lessThan(start.dx + 120));
    await _frames(tester, 1500);
    expect(tester.getCenter(_thumb()).dx, moreOrLessEquals(start.dx + 120));
    expect(tester.getCenter(_thumb()).dy, start.dy);
    expect(changes, isEmpty);

    await gesture.up();
    await tester.pump();
    expect(changes, [1]);
    await tester.pumpAndSettle();
  });

  testWidgets('拖动越界时停在可达边界，松手选中末端分段', (tester) async {
    tester.view.physicalSize = const Size(400, 200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final changes = <int>[];
    await tester.pumpWidget(_app(onChanged: changes.add, value: 0));
    await tester.pumpAndSettle();

    final gesture = await tester.startGesture(tester.getCenter(_thumb()));
    await gesture.moveBy(const Offset(500, 0));
    await _frames(tester, 1500);
    final last = tester.getCenter(_presses.at(2)).dx;
    expect(tester.getCenter(_thumb()).dx, moreOrLessEquals(last + 12));

    await gesture.up();
    await tester.pump();
    expect(changes, [2]);
    await tester.pumpAndSettle();
  });

  testWidgets('拖动不足一个分段时回弹，不选中', (tester) async {
    tester.view.physicalSize = const Size(400, 200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final changes = <int>[];
    await tester.pumpWidget(_app(onChanged: changes.add, value: 0));
    await tester.pumpAndSettle();

    final gesture = await tester.startGesture(tester.getCenter(_thumb()));
    await gesture.moveBy(const Offset(30, 0));
    await tester.pump(const Duration(milliseconds: 16));
    await gesture.up();
    await tester.pumpAndSettle();

    expect(changes, isEmpty);
    expect(tester.getRect(_thumb()), tester.getRect(_presses.at(0)));
  });

  testWidgets('从非 thumb 处拖动不移动 thumb', (tester) async {
    tester.view.physicalSize = const Size(400, 200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final changes = <int>[];
    await tester.pumpWidget(_app(onChanged: changes.add, value: 0));
    await tester.pumpAndSettle();

    final gesture = await tester.startGesture(tester.getCenter(_presses.at(2)));
    await gesture.moveBy(const Offset(-120, 0));
    await tester.pump(const Duration(milliseconds: 16));
    expect(tester.getRect(_thumb()), tester.getRect(_presses.at(0)));

    await gesture.cancel();
    await tester.pumpAndSettle();
    expect(changes, isEmpty);
  });

  testWidgets('按下其它分段时压暗标签但不抬起 thumb', (tester) async {
    tester.view.physicalSize = const Size(400, 200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(_app(onChanged: (_) {}, value: 0));
    await tester.pumpAndSettle();
    final label = find.ancestor(
      of: find.text('失败'),
      matching: find.byType(Opacity),
    );
    double opacity() => tester.widget<Opacity>(label).opacity;

    final gesture = await tester.startGesture(tester.getCenter(_presses.at(2)));
    await _frames(tester, 800);
    expect(opacity(), moreOrLessEquals(0.2, epsilon: 0.01));
    expect(tester.getSize(_thumb()).height, moreOrLessEquals(36));

    await gesture.cancel();
    await _frames(tester, 800);
    expect(opacity(), moreOrLessEquals(1, epsilon: 0.01));
  });

  testWidgets('减少动态效果时 thumb 直接落位', (tester) async {
    tester.view.physicalSize = const Size(400, 200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      _app(onChanged: (_) {}, value: 0, reducedMotion: true),
    );
    await tester.pump();
    await tester.pumpWidget(
      _app(onChanged: (_) {}, value: 2, reducedMotion: true),
    );

    expect(
      tester.getRect(_thumb()).left,
      moreOrLessEquals(tester.getRect(_presses.at(2)).left),
    );
    expect(tester.getRect(_thumb()).size.height, moreOrLessEquals(36));
  });

  testWidgets('松手即更新选中值，thumb 仍在滑向新分段', (tester) async {
    tester.view.physicalSize = const Size(400, 200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      _shell(child: const SizedBox(width: 304, child: _Host())),
    );
    await tester.pumpAndSettle();

    final gesture = await tester.startGesture(tester.getCenter(_thumb()));
    await gesture.moveBy(const Offset(70, 0));
    await tester.pump(const Duration(milliseconds: 16));
    await gesture.up();
    await tester.pump();

    final state = tester.state<_HostState>(find.byType(_Host));
    expect(state.value, 1);
    expect(
      tester.getCenter(_thumb()).dx,
      lessThan(tester.getCenter(_presses.at(1)).dx),
    );

    await tester.pumpAndSettle();
    expect(
      tester.getRect(_thumb()).left,
      moreOrLessEquals(tester.getRect(_presses.at(1)).left),
    );
  });

  testWidgets('从右到左时 thumb 停在首个分段，左拖选中下一段', (tester) async {
    tester.view.physicalSize = const Size(400, 200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final changes = <int>[];
    await tester.pumpWidget(
      _app(onChanged: changes.add, value: 0, direction: TextDirection.rtl),
    );
    await tester.pumpAndSettle();

    expect(
      tester.getRect(_thumb()).left,
      moreOrLessEquals(tester.getRect(_presses.at(0)).left),
    );
    final start = tester.getCenter(_thumb());
    final gesture = await tester.startGesture(start);
    await gesture.moveBy(const Offset(-120, 0));
    await _frames(tester, 1500);
    expect(tester.getCenter(_thumb()).dx, moreOrLessEquals(start.dx - 120));

    await gesture.up();
    await tester.pump();
    expect(changes, [1]);
    await tester.pumpAndSettle();
  });

  testWidgets('快速来回拖动时透镜上下不超出约定外溢范围', (tester) async {
    tester.view.physicalSize = const Size(800, 400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(_app(onChanged: (_) {}, value: 0));
    await tester.pumpAndSettle();
    final control = tester.getRect(_control);
    var up = 0.0;
    var down = 0.0;
    void look() {
      final lens = tester.getRect(_thumb());
      up = math.max(up, control.top - lens.top);
      down = math.max(down, lens.bottom - control.bottom);
    }

    for (final step in [30.0, 120.0]) {
      for (final toEnd in [true, false]) {
        final gesture = await tester.startGesture(tester.getCenter(_thumb()));
        final direction = toEnd ? 1.0 : -1.0;
        for (final sign in [direction, -direction]) {
          for (var index = 0; index < 40; index++) {
            await gesture.moveBy(Offset(sign * step, 0));
            await tester.pump(const Duration(milliseconds: 16));
            look();
          }
        }
        await gesture.up();
        for (var index = 0; index < 90; index++) {
          await tester.pump(const Duration(milliseconds: 16));
          look();
        }
      }
    }

    expect(up, lessThanOrEqualTo(segmentedControlOverhangY));
    expect(down, lessThanOrEqualTo(segmentedControlOverhangY));
    expect(up, greaterThan(_liftY - 4));
  });

  testWidgets('选中分段对读屏暴露选中态与按钮角色', (tester) async {
    final semantics = tester.ensureSemantics();
    await tester.pumpWidget(_app(onChanged: (_) {}, value: 1));
    await tester.pumpAndSettle();

    expect(
      tester.getSemantics(find.text('进行中')),
      isSemantics(isButton: true, isSelected: true, hasTapAction: true),
    );
    expect(
      tester.getSemantics(find.text('全部')),
      isSemantics(isButton: true, isSelected: false, hasTapAction: true),
    );
    semantics.dispose();
  });
}

class _Host extends StatefulWidget {
  const _Host();

  @override
  State<_Host> createState() => _HostState();
}

class _HostState extends State<_Host> {
  var value = 0;

  @override
  Widget build(BuildContext context) {
    return SegmentedControl<int>(
      segments: [for (final (index, label) in _labels.indexed) (index, label)],
      value: value,
      onChanged: (next) => setState(() => value = next),
    );
  }
}

Widget _app({
  required ValueChanged<int> onChanged,
  int value = 0,
  TextDirection direction = TextDirection.ltr,
  bool reducedMotion = false,
}) {
  return _shell(
    reducedMotion: reducedMotion,
    direction: direction,
    child: SizedBox(
      width: 304,
      child: SegmentedControl<int>(
        segments: [
          for (final (index, label) in _labels.indexed) (index, label),
        ],
        value: value,
        onChanged: onChanged,
      ),
    ),
  );
}

Widget _shell({
  required Widget child,
  TextDirection direction = TextDirection.ltr,
  bool reducedMotion = false,
}) {
  return MaterialApp(
    theme: buildAppTheme(
      const AppThemeSpec(
        seedColor: Color(0xFF007AFF),
        brightness: Brightness.light,
      ),
    ),
    home: MediaQuery(
      data: MediaQueryData(disableAnimations: reducedMotion),
      child: Directionality(
        textDirection: direction,
        child: Center(child: child),
      ),
    ),
  );
}
