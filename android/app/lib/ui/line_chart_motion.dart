// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
part of 'line_chart.dart';

class ChartMotion extends ChangeNotifier {
  ChartMotion(TickerProvider vsync) {
    _ticker = vsync.createTicker(_tick);
  }

  late final Ticker _ticker;
  bool _enabled = false;
  Duration _duration = Duration.zero;
  Duration _elapsed = Duration.zero;
  Duration _origin = Duration.zero;

  Duration get elapsed => _elapsed;
  bool get settled => _elapsed == _duration;

  void update(BuildContext context) {
    _enabled =
        !MediaQuery.disableAnimationsOf(context) &&
        TickerMode.valuesOf(context).enabled;
    if (!_enabled && !settled) start(Duration.zero);
  }

  void start(Duration duration) {
    _origin = _ticker.isActive ? _origin + _elapsed : Duration.zero;
    _duration = duration;
    _elapsed = _enabled ? Duration.zero : duration;
    if (settled) {
      _ticker.stop();
    } else if (!_ticker.isActive) {
      _ticker.start();
    }
    notifyListeners();
  }

  void _tick(Duration now) {
    final elapsed = now - _origin;
    _elapsed = elapsed < _duration ? elapsed : _duration;
    if (settled) _ticker.stop();
    notifyListeners();
  }

  @override
  void dispose() {
    _ticker.dispose();
    super.dispose();
  }
}

Path monotonePath(List<Offset> points) {
  final path = Path();
  final m = points.length;
  if (m == 0) return path;
  path.moveTo(points.first.dx, points.first.dy);
  if (m == 1) return path;
  if (m == 2) {
    path.lineTo(points[1].dx, points[1].dy);
    return path;
  }

  final h = List<double>.filled(m - 1, 0);
  final d = List<double>.filled(m - 1, 0);
  for (var i = 0; i < m - 1; i++) {
    final dx = points[i + 1].dx - points[i].dx;
    h[i] = dx;
    d[i] = dx.abs() < 1e-6 ? 0 : (points[i + 1].dy - points[i].dy) / dx;
  }

  final t = List<double>.filled(m, 0);
  for (var i = 1; i < m - 1; i++) {
    if (d[i - 1] * d[i] <= 0) {
      t[i] = 0;
    } else {
      final w1 = 2 * h[i] + h[i - 1];
      final w2 = h[i] + 2 * h[i - 1];
      // Match the horizontal endpoint tangent as a neighbouring segment collapses.
      final weight = 2 * math.min(h[i - 1], h[i]) / (h[i - 1] + h[i]);
      t[i] = weight * (w1 + w2) / (w1 / d[i - 1] + w2 / d[i]);
    }
  }

  for (var i = 0; i < m - 1; i++) {
    if (d[i].abs() < 1e-9 || h[i] <= 1e-6) {
      t[i] = 0;
      t[i + 1] = 0;
    } else {
      final alpha = t[i] / d[i];
      final beta = t[i + 1] / d[i];
      final sumSq = alpha * alpha + beta * beta;
      if (sumSq > 9) {
        final tau = 3 / math.sqrt(sumSq);
        t[i] = tau * alpha * d[i];
        t[i + 1] = tau * beta * d[i];
      }
    }
  }

  for (var i = 0; i < m - 1; i++) {
    final dx = h[i];
    if (dx <= 1e-6) {
      path.lineTo(points[i + 1].dx, points[i + 1].dy);
      continue;
    }
    final minY = math.min(points[i].dy, points[i + 1].dy);
    final maxY = math.max(points[i].dy, points[i + 1].dy);
    final c1y = (points[i].dy + t[i] * dx / 3).clamp(minY, maxY);
    final c2y = (points[i + 1].dy - t[i + 1] * dx / 3).clamp(minY, maxY);
    path.segment(
      points[i].dx,
      dx,
      c1y,
      c2y,
      points[i + 1].dx,
      points[i + 1].dy,
    );
  }
  return path;
}
