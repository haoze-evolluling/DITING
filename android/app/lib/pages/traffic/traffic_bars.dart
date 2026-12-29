part of 'traffic_page.dart';

class _TrafficChart extends StatelessWidget {
  const _TrafficChart({
    required this.range,
    required this.points,
    required this.selected,
    required this.onSelect,
    required this.hourlyMissing,
  });

  static const height = 132.0;

  final TrafficRange range;
  final List<TrafficPoint> points;
  final int? selected;
  final ValueChanged<int?> onSelect;
  final bool hourlyMissing;

  static double _spacingOf(TrafficPeriod period) =>
      period == TrafficPeriod.week ? 14 : 3;

  @override
  Widget build(BuildContext context) {
    if (hourlyMissing) {
      return SizedBox(
        height: height,
        child: Center(
          child: Text(
            context.l10n.trafficNoHourlyData,
            textAlign: TextAlign.center,
            style: AppTextRole.caption.of(context),
          ),
        ),
      );
    }
    final peak = points.fold(0, (value, point) => math.max(value, point.total));
    final spacing = _spacingOf(range.period);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          spacing: 8,
          children: [
            Text(
              dashboardTraffic(peak),
              style: AppTextRole.caption
                  .of(context)
                  .copyWith(color: context.colorScheme.onSurfaceVariant),
            ),
            Expanded(
              child: Divider(
                height: 1,
                color: CommonDivider.subtleColorOf(context),
              ),
            ),
          ],
        ),
        const SizedBox(height: 8),
        SizedBox(
          height: height,
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            spacing: spacing,
            children: [
              for (final (index, point) in points.indexed)
                Expanded(
                  child: _BarTap(
                    range: range,
                    point: point,
                    index: index,
                    peak: peak,
                    height: height,
                    selected: selected,
                    onSelect: onSelect,
                  ),
                ),
            ],
          ),
        ),
        const SizedBox(height: 6),
        Row(
          spacing: spacing,
          children: [
            for (var index = 0; index < points.length; index++)
              Expanded(
                child: _AxisLabel(text: _axisLabel(context, range, index)),
              ),
          ],
        ),
      ],
    );
  }
}

class _BarTap extends StatelessWidget {
  const _BarTap({
    required this.range,
    required this.point,
    required this.index,
    required this.peak,
    required this.height,
    required this.selected,
    required this.onSelect,
  });

  final TrafficRange range;
  final TrafficPoint point;
  final int index;
  final int peak;
  final double height;
  final int? selected;
  final ValueChanged<int?> onSelect;

  @override
  Widget build(BuildContext context) {
    final bar = _TrafficBar(
      point: point,
      peak: peak,
      height: height,
      selected: selected,
      index: index,
    );
    final empty = point.total == 0;
    return Semantics(
      button: !empty,
      selected: selected == index,
      label:
          '${_barTitle(context, range, index)}, '
          '${dashboardTraffic(point.total)}',
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: empty ? null : () => onSelect(index),
        child: bar,
      ),
    );
  }
}

class _TrafficBar extends StatelessWidget {
  const _TrafficBar({
    required this.point,
    required this.peak,
    required this.height,
    required this.selected,
    required this.index,
  });

  final TrafficPoint point;
  final int peak;
  final double height;
  final int? selected;
  final int index;

  @override
  Widget build(BuildContext context) {
    final totalHeight = point.total == 0
        ? 0.0
        : math.max(3.0, height * point.total / peak);
    final downHeight = point.down == 0
        ? 0.0
        : math.min(
            totalHeight,
            math.max(2.0, totalHeight * point.down / point.total),
          );
    final upHeight = totalHeight - downHeight;
    final alpha = selected == null || selected == index ? 1.0 : 0.35;
    final down = context.colorScheme.primary.withValues(alpha: alpha);
    final up = DashboardColors.of(context).series2.withValues(alpha: alpha);
    return Align(
      alignment: Alignment.bottomCenter,
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 28),
        child: SizedBox(
          height: totalHeight,
          child: ClipRSuperellipse(
            borderRadius: AppRadius.all(4),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (upHeight > 0)
                  ColoredBox(
                    color: up,
                    child: SizedBox(height: upHeight),
                  ),
                if (downHeight > 0)
                  ColoredBox(
                    color: down,
                    child: SizedBox(height: downHeight),
                  ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _AxisLabel extends StatelessWidget {
  const _AxisLabel({required this.text});

  final String text;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      height: 14,
      child: OverflowBox(
        minWidth: 0,
        maxWidth: 40,
        child: Text(
          text,
          maxLines: 1,
          softWrap: false,
          style: AppTextRole.caption
              .of(context)
              .copyWith(color: context.colorScheme.onSurfaceVariant),
        ),
      ),
    );
  }
}

class _TrafficRing extends StatelessWidget {
  const _TrafficRing({required this.percent});

  final int percent;

  @override
  Widget build(BuildContext context) {
    final colors = context.colorScheme;
    return Semantics(
      label: context.l10n.trafficDownShare('$percent%'),
      child: ExcludeSemantics(
        child: SizedBox.square(
          dimension: 64,
          child: CustomPaint(
            painter: _TrafficRingPainter(
              share: percent / 100,
              active: colors.primary,
              track: DashboardColors.of(context).series2,
            ),
            child: Center(
              child: Text(
                '$percent%',
                style: AppTextRole.badge
                    .of(context)
                    .copyWith(color: colors.onSurface),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _TrafficRingPainter extends CustomPainter {
  const _TrafficRingPainter({
    required this.share,
    required this.active,
    required this.track,
  });

  static const _stroke = 7.0;

  final double share;
  final Color active;
  final Color track;

  @override
  void paint(Canvas canvas, Size size) {
    final radius = (size.shortestSide - _stroke) / 2;
    final circle = Rect.fromCircle(
      center: size.center(Offset.zero),
      radius: radius,
    );
    final paint = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = _stroke
      ..strokeCap = StrokeCap.round;
    final full = share >= 1;
    canvas.drawOval(circle, paint..color = full ? active : track);
    if (!full && share > 0) {
      final cap = _stroke / 2 / radius;
      canvas.drawArc(
        circle,
        cap - math.pi / 2,
        math.max(0.001, 2 * math.pi * share - 2 * cap),
        false,
        paint..color = active,
      );
    }
  }

  @override
  bool shouldRepaint(_TrafficRingPainter oldDelegate) =>
      oldDelegate.share != share ||
      oldDelegate.active != active ||
      oldDelegate.track != track;
}
