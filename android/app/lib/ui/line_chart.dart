// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:math' as math;

import 'package:flutter/foundation.dart' show listEquals, protected;
import 'package:flutter/scheduler.dart';
import 'package:material_ui/material_ui.dart';

part 'line_chart_motion.dart';

class LineChart extends StatefulWidget {
  const LineChart({
    super.key,
    required this.values,
    required this.revision,
    required this.capacity,
    required this.minScale,
    required this.color,
    required this.baselineRatio,
  }) : _monotone = false,
       assert(capacity > 1),
       assert(minScale > 0);

  const LineChart.monotone({
    super.key,
    required this.values,
    required this.revision,
    required this.capacity,
    required this.minScale,
    required this.color,
  }) : _monotone = true,
       baselineRatio = 1,
       assert(capacity > 1),
       assert(minScale > 0);

  final bool _monotone;
  final List<double> values;

  /// Advances by one for each sample appended to [values]. Any other change,
  /// such as a clear, starts the chart over.
  final int revision;

  final int capacity;

  /// The least value the top stands for, so idle noise stays near the baseline.
  final double minScale;

  final Color color;

  /// Where the zero line sits, as a share of the height from the top.
  final double baselineRatio;

  /// Return null to replace the window, zero to keep it, or the appended count.
  @protected
  int? appendedSince(covariant LineChart previous) =>
      revision - previous.revision;

  @override
  State<LineChart> createState() => _LineChartState();
}

class _LineChartState extends State<LineChart> {
  late _Series _series;

  @override
  void initState() {
    super.initState();
    _series = _Series.of(widget.values, widget.capacity);
  }

  @override
  void didUpdateWidget(LineChart oldWidget) {
    super.didUpdateWidget(oldWidget);
    _series = _series.updated(
      widget.values,
      widget.capacity,
      widget.appendedSince(oldWidget),
    );
  }

  @override
  Widget build(BuildContext context) {
    return RepaintBoundary(
      child: CustomPaint(
        size: Size.infinite,
        painter: _LineChartPainter(
          heights: _series.heights,
          monotone: widget._monotone,
          capacity: widget.capacity,
          minScale: widget.minScale,
          color: widget.color,
          baselineRatio: widget.baselineRatio,
        ),
      ),
    );
  }
}

@immutable
class _Series {
  _Series._(this.values) : heights = _blur(values);

  factory _Series.of(Iterable<double> window, int capacity) {
    final length = _length(capacity);
    final count = math.min(window.length, length);
    return _Series._(
      List.filled(length, 0.0)
        ..setAll(length - count, window.skip(window.length - count)),
    );
  }

  static int _length(int capacity) => capacity + radius + 1;

  static const _sigma = 1.5;
  static final radius = (_sigma * 2.5).ceil();
  static final _kernel = [
    for (var d = 0; d <= radius; d++) math.exp(-d * d / (2 * _sigma * _sigma)),
  ];

  final List<double> values;

  final List<double> heights;

  _Series updated(Iterable<double> window, int capacity, int? appended) {
    if (appended == null ||
        _length(capacity) != values.length ||
        appended < 0 ||
        appended > window.length) {
      return _Series.of(window, capacity);
    }
    if (appended == 0) return this;
    final count = math.min(appended, values.length);
    return _Series._([
      ...values.skip(count),
      ...window.skip(window.length - count),
    ]);
  }

  static List<double> _blur(List<double> values) {
    return [for (var i = 0; i < values.length; i++) _blurAt(values, i)];
  }

  static double _blurAt(List<double> values, int i) {
    var sum = 0.0;
    var weight = 0.0;
    final from = math.max(i - radius, 0);
    final to = math.min(i + radius, values.length - 1);
    for (var j = from; j <= to; j++) {
      final w = _kernel[(j - i).abs()];
      sum += w * values[j];
      weight += w;
    }
    return sum / weight;
  }

  /// Catmull-Rom slopes, clamped so no control point and no curve dips below 0.
  static List<double> slopesOf(List<double> values) {
    final last = values.length - 1;
    return [
      for (var i = 0; i <= last; i++)
        i == 0 || i == last
            ? 0.0
            : ((values[i + 1] - values[i - 1]) / 2).clamp(
                -3 * values[i],
                3 * values[i],
              ),
    ];
  }
}

class _LineChartPainter extends CustomPainter {
  _LineChartPainter({
    required List<double> heights,
    required this.monotone,
    required this.capacity,
    required this.minScale,
    required this.color,
    required this.baselineRatio,
  }) : heights = monotone ? _normalized(heights, minScale) : heights,
       _stroke = chartStroke(color, _strokeWidth),
       _fill = Paint()..color = color.withValues(alpha: color.a * 0.14);

  final List<double> heights;
  final bool monotone;
  final int capacity;
  final Color color;
  final Paint _stroke;
  final Paint _fill;
  final double minScale;
  final double baselineRatio;

  static List<double> _normalized(List<double> heights, double minScale) {
    final top = heights.fold(minScale, math.max);
    return [for (final height in heights) height / top];
  }

  @override
  void paint(Canvas canvas, Size size) {
    final step = _step(size, capacity);
    final baseline = size.height * baselineRatio;
    final firstX = _sampleX(size, step, heights.length - 1);
    if (monotone) {
      if (size.width <= 0 || size.height <= _strokeWidth) return;
      final points = [
        for (var i = 0; i < heights.length; i++)
          Offset(
            _sampleX(size, step, heights.length - 1 - i),
            baseline - heights[i] * (baseline - _strokeWidth),
          ),
      ];
      _drawArea(canvas, size, monotonePath(points), firstX, size.width);
      return;
    }

    final slopes = _Series.slopesOf(heights);

    var x = firstX;
    var y = -heights[0];
    final curve = Path()..moveTo(x, y);
    for (var i = 1; i < heights.length; i++) {
      final nextX = x + step;
      final nextY = -heights[i];
      curve.segment(
        x,
        step,
        y - slopes[i - 1] / 3,
        nextY + slopes[i] / 3,
        nextX,
        nextY,
      );
      x = nextX;
      y = nextY;
    }
    final top = math.max(minScale, -curve.getBounds().top);
    final yScale = (baseline - _strokeWidth) / top;
    final line = curve.transform(
      (Matrix4.identity()
            ..translateByDouble(0, baseline, 0, 1)
            ..scaleByDouble(1, yScale, 1, 1))
          .storage,
    );
    _drawArea(canvas, size, line, firstX, x);
  }

  void _drawArea(
    Canvas canvas,
    Size size,
    Path line,
    double left,
    double right,
  ) {
    final area = Path.from(line)
      ..lineTo(right, size.height)
      ..lineTo(left, size.height)
      ..close();
    canvas
      ..save()
      ..clipRect(Offset.zero & size)
      ..drawPath(area, _fill)
      ..drawPath(line, _stroke)
      ..restore();
  }

  @override
  bool shouldRepaint(_LineChartPainter oldDelegate) {
    if (oldDelegate.monotone != monotone ||
        oldDelegate.capacity != capacity ||
        (!monotone && oldDelegate.minScale != minScale) ||
        oldDelegate.color != color ||
        oldDelegate.baselineRatio != baselineRatio) {
      return true;
    }
    return monotone
        ? !listEquals(oldDelegate.heights, heights)
        : oldDelegate.heights != heights;
  }
}

const _strokeWidth = 2.0;

double _step(Size size, int capacity) => size.width / (capacity - 1);

double _sampleX(Size size, double step, int age) => size.width - age * step;

extension on Path {
  void segment(
    double x,
    double dx,
    double y1,
    double y2,
    double endX,
    double endY,
  ) {
    cubicTo(x + dx / 3, y1, endX - dx / 3, y2, endX, endY);
  }
}

Paint chartStroke(Color color, double width) => Paint()
  ..color = color
  ..strokeWidth = width
  ..strokeCap = StrokeCap.round
  ..strokeJoin = StrokeJoin.round
  ..style = PaintingStyle.stroke;
