// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:math';

import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:material_ui/material_ui.dart';

/// Shares of a whole as one pill, each segment as wide as its part, on the
/// track alone while no part comes to a whole percent of it.
class ProportionBar extends StatelessWidget {
  const ProportionBar({
    super.key,
    required this.segments,
    this.height = 8,
    this.gap = 2,
  });

  /// How tall the bar draws, and the gap it leaves between two segments.
  final double height;
  final double gap;

  final List<({int value, Color color})> segments;

  @override
  Widget build(BuildContext context) {
    final duration = context.motionDuration(const Duration(milliseconds: 240));
    final total = segments.fold(
      0,
      (sum, segment) => sum + max(0, segment.value),
    );
    // Whole percents, so the drift between two polls does not replay the
    // animation every time.
    final percents = [
      for (final segment in segments)
        total == 0
            ? 0.0
            : (max(0, segment.value) * 100 / total).roundToDouble(),
    ];
    return ClipRSuperellipse(
      borderRadius: BorderRadius.circular(height / 2),
      child: SizedBox(
        height: height,
        child: percents.every((percent) => percent == 0)
            ? ColoredBox(
                color: SurfaceLevel.inset.colorOf(context.colorScheme),
              )
            : Row(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  for (final (index, segment) in segments.indexed) ...[
                    if (index > 0)
                      AnimatedContainer(
                        duration: duration,
                        curve: Curves.easeOutCubic,
                        width:
                            percents[index] > 0 &&
                                percents.take(index).any((shown) => shown > 0)
                            ? gap
                            : 0,
                      ),
                    TweenAnimationBuilder<double>(
                      tween: Tween(end: percents[index]),
                      duration: duration,
                      curve: Curves.easeOutCubic,
                      builder: (_, percent, child) => Expanded(
                        flex: (percent * 100).round(),
                        child: child!,
                      ),
                      child: ColoredBox(color: segment.color),
                    ),
                  ],
                ],
              ),
      ),
    );
  }
}
