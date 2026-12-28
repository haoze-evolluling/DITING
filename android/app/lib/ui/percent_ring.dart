// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'dart:math' as math;

import 'package:flutter/widgets.dart';

class PercentRingPainter extends CustomPainter {
  const PercentRingPainter({
    required this.value,
    required this.on,
    required this.off,
    this.strokeScale = 1,
  });

  static const _count = 60;

  final double value;
  final Color on;
  final Color off;
  final double strokeScale;

  @override
  void paint(Canvas canvas, Size size) {
    final center = size.center(Offset.zero);
    final scale = size.shortestSide / 132;
    final outer = size.shortestSide / 2 - 4 * scale;
    final lit = (value.clamp(0.0, 1.0) * _count).round();
    final paint = Paint()
      ..strokeWidth = 2.4 * scale * strokeScale
      ..strokeCap = StrokeCap.round;
    for (var i = 0; i < _count; i++) {
      final angle = i / _count * math.pi * 2 - math.pi / 2;
      final inner = outer - (i % 5 == 0 ? 13 : 8) * scale;
      final direction = Offset(math.cos(angle), math.sin(angle));
      paint.color = i < lit ? on : off;
      canvas.drawLine(
        center + direction * outer,
        center + direction * inner,
        paint,
      );
    }
  }

  @override
  bool shouldRepaint(PercentRingPainter oldDelegate) =>
      oldDelegate.value != value ||
      oldDelegate.on != on ||
      oldDelegate.off != off ||
      oldDelegate.strokeScale != strokeScale;
}
