// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:math' as math;

import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/inherited.dart';
import 'package:diting_android/ui/loading.dart';
import 'package:flutter/rendering.dart';
import 'package:material_ui/material_ui.dart';

class RefreshScrollView extends StatefulWidget {
  const RefreshScrollView({
    super.key,
    required this.controller,
    required this.padding,
    required this.semanticChildCount,
    this.scrollCacheExtent,
    this.bounces = false,
    this.onRefresh,
    this.onArmed,
    this.refreshing = false,
    this.label,
    this.refreshingLabel,
    this.glyph,
    required this.sliver,
  });

  final ScrollController controller;
  final EdgeInsets padding;
  final int semanticChildCount;
  final ScrollCacheExtent? scrollCacheExtent;
  final bool bounces;
  final Future<void> Function()? onRefresh;
  final VoidCallback? onArmed;
  final bool refreshing;
  final String? label;
  final String? refreshingLabel;
  final IconData? glyph;
  final Widget sliver;

  @override
  State<RefreshScrollView> createState() => _RefreshScrollViewState();
}

enum _Pull { dragging, armed, withdrawn }

class _RefreshScrollViewState extends State<RefreshScrollView> {
  static const _threshold = 88.0;
  _Pull? _pull;
  bool _holding = false;
  bool _active = true;

  void _settle(bool active) {
    if (_active == active) return;
    _active = active;
    _pull = null;
    if (!widget.controller.hasClients) return;
    final position = widget.controller.position;
    if (position.hasContentDimensions &&
        (position.outOfRange || position.isScrollingNotifier.value)) {
      position.jumpTo(
        position.pixels.clamp(
          position.minScrollExtent,
          position.maxScrollExtent,
        ),
      );
    }
  }

  bool get _busy => widget.refreshing || _holding;

  bool _onScroll(ScrollNotification event) {
    if (event.depth != 0) return false;
    final metrics = event.metrics;
    final pastThreshold =
        metrics.minScrollExtent - metrics.pixels >= _threshold;
    if (event is ScrollStartNotification) {
      _pull = event.dragDetails != null && !pastThreshold && !_busy && _active
          ? _Pull.dragging
          : null;
    } else if (_pull != null) {
      if (event is ScrollUpdateNotification && event.dragDetails != null) {
        if (pastThreshold) {
          if (_pull == _Pull.dragging) widget.onArmed?.call();
          _pull = _Pull.armed;
        } else if (_pull == _Pull.armed) {
          _pull = _Pull.withdrawn;
        }
      } else if (event is ScrollEndNotification ||
          event is ScrollUpdateNotification) {
        final submit = _pull == _Pull.armed;
        _pull = null;
        if (submit) _refresh();
      }
    }
    return false;
  }

  Future<void> _refresh({bool fromSemantics = false}) async {
    final refresh = widget.onRefresh;
    if (refresh == null || _busy) return;
    if (fromSemantics) widget.onArmed?.call();
    setState(() => _holding = true);
    try {
      await refresh();
    } finally {
      if (mounted) setState(() => _holding = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final enabled = widget.onRefresh != null;
    if (!enabled) _pull = null;
    final label = widget.label;
    final padding = widget.padding;
    final view = Semantics(
      customSemanticsActions: !enabled || label == null
          ? null
          : {
              CustomSemanticsAction(label: label): () =>
                  _refresh(fromSemantics: true),
            },
      child: Listener(
        // An accepted drag rebounds identically on release and cancellation.
        onPointerCancel: (_) => _pull = null,
        child: CustomScrollView(
          controller: widget.controller,
          physics: enabled || widget.bounces
              ? const AlwaysScrollableScrollPhysics(
                  parent: BouncingScrollPhysics(),
                )
              : null,
          scrollCacheExtent: widget.scrollCacheExtent,
          semanticChildCount: widget.semanticChildCount,
          slivers: [
            if (enabled)
              SliverPadding(
                padding: EdgeInsets.only(top: padding.top),
                sliver: Builder(
                  builder: (context) {
                    _settle(PageActivityScope.isActiveOf(context));
                    return SliverRefresh(
                      active: _active,
                      held: _holding,
                      visible: _holding || !widget.refreshing,
                      label: _holding ? widget.refreshingLabel ?? label : label,
                      glyph: widget.glyph,
                    );
                  },
                ),
              ),
            SliverPadding(
              key: const ValueKey('content'),
              padding: enabled ? padding.copyWith(top: 0) : padding,
              sliver: widget.sliver,
            ),
          ],
        ),
      ),
    );
    return NotificationListener<ScrollNotification>(
      onNotification: enabled ? _onScroll : null,
      child: view,
    );
  }
}

class SliverRefresh extends SingleChildRenderObjectWidget {
  SliverRefresh({
    super.key,
    required this.active,
    required this.held,
    required bool visible,
    String? label,
    IconData? glyph,
  }) : super(
         child: LayoutBuilder(
           builder: (context, constraints) {
             if (!visible || constraints.maxHeight == 0) {
               return const SizedBox.shrink();
             }
             final progress =
                 (constraints.maxHeight / _RefreshScrollViewState._threshold)
                     .clamp(0.0, 1.0);
             return Center(
               child: Semantics(
                 label: label,
                 liveRegion: held,
                 child: _RefreshIndicator(glyph, progress, held),
               ),
             );
           },
         ),
       );

  final bool active;
  final bool held;

  @override
  RenderSliver createRenderObject(BuildContext context) =>
      RenderSliverRefresh(held);

  @override
  void updateRenderObject(
    BuildContext context,
    covariant RenderSliverRefresh renderObject,
  ) {
    renderObject.setHolding(held, active: active);
  }
}

class RenderSliverRefresh extends RenderSliverSingleBoxAdapter {
  RenderSliverRefresh(this._held);

  bool _held;
  double _extent = 0;

  bool _activeAtChange = true;

  void setHolding(bool value, {required bool active}) {
    if (_held == value) return;
    _held = value;
    _activeAtChange = active;
    markNeedsLayout();
  }

  @override
  void performLayout() {
    final extent = _held ? 72.0 : 0.0;
    // Keep the following grid anchored when the refresh row enters or leaves.
    if (_extent != extent) {
      final delta = extent - _extent;
      _extent = extent;
      // A kept page can lay out this change only when its tickers resume.
      final correction = _activeAtChange
          ? delta
          : delta.clamp(-constraints.scrollOffset, 0.0);
      if (correction != 0) {
        geometry = SliverGeometry(scrollOffsetCorrection: correction);
        return;
      }
    }
    final pull = math.max(0.0, -constraints.overlap);
    final height = extent + pull;
    final remaining = math.max(0.0, height - constraints.scrollOffset);
    final available = math.min(
      constraints.viewportMainAxisExtent,
      constraints.remainingPaintExtent + pull,
    );
    final paintExtent = math.min(remaining, available);
    child!.layout(
      constraints.asBoxConstraints(maxExtent: remaining == 0 ? 0 : height),
    );
    geometry = SliverGeometry(
      scrollExtent: extent,
      paintOrigin: -pull,
      paintExtent: paintExtent,
      hasVisualOverflow: paintExtent > 0 && paintExtent < height,
      maxPaintExtent: height,
      layoutExtent: calculatePaintOffset(constraints, from: 0, to: extent),
    );
    setChildParentData(child!, constraints, geometry!);
  }
}

class _RefreshIndicator extends StatefulWidget {
  const _RefreshIndicator(this.glyph, this.progress, this.held);

  final IconData? glyph;
  final double progress;
  final bool held;

  bool get armed => !held && progress == 1;

  @override
  State<_RefreshIndicator> createState() => _RefreshIndicatorState();
}

class _RefreshIndicatorState extends State<_RefreshIndicator>
    with SingleTickerProviderStateMixin {
  static const _loop = Duration(milliseconds: 1000);

  late final _motion = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 320),
  );

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _animate();
  }

  @override
  void didUpdateWidget(_RefreshIndicator oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.held != oldWidget.held || widget.armed != oldWidget.armed) {
      _animate();
    }
  }

  void _animate() {
    if (context.disableAnimations) {
      _motion.value = 1;
    } else if (widget.glyph == null) {
      if (_motion.isAnimating) _motion.stop();
    } else if (widget.held) {
      _motion
        ..value = 1
        ..repeat(period: _loop);
    } else if (widget.armed) {
      _motion.forward(from: 0);
    } else if (_motion.isAnimating) {
      _motion.value = 1;
    }
  }

  @override
  void dispose() {
    _motion.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final colors = context.colorScheme;
    if (widget.glyph == null) {
      final color = widget.held || widget.armed
          ? colors.primary
          : colors.onSurfaceVariant;
      if (widget.held) {
        return SizedBox.square(
          dimension: 64,
          child: Center(child: CommonCircleLoading(size: 40, color: color)),
        );
      }
      return SizedBox.square(
        dimension: 64,
        child: Center(
          child: CustomPaint(
            size: const Size.square(40),
            painter: _PullRingPainter(
              color: color,
              progress: widget.armed ? 1 : widget.progress,
              pull: true,
              pulse: 0,
              angle: 0,
            ),
          ),
        ),
      );
    }
    return RepaintBoundary(
      child: SizedBox.square(
        dimension: 40,
        child: AnimatedBuilder(
          animation: _motion,
          builder: (context, _) {
            final hold = widget.held;
            final pull = !hold && !widget.armed;
            final t = _motion.value;
            final color = pull ? colors.onSurfaceVariant : colors.primary;
            final pulse = hold
                ? 1.0
                : math.sin(math.pi * math.min(1, t * 1.6));
            final angle = hold ? t * 2 * math.pi : 0.0;
            return Stack(
              alignment: Alignment.center,
              children: [
                CustomPaint(
                  size: const Size.square(40),
                  painter: _PullRingPainter(
                    color: color,
                    progress: widget.progress,
                    pull: pull,
                    pulse: pulse,
                    angle: angle,
                  ),
                ),
                Transform.scale(
                  scale: hold ? 1 : 1 + 0.1 * pulse,
                  child: Opacity(
                    opacity: pull ? 0.35 + 0.65 * widget.progress : 1,
                    child: Icon(widget.glyph, size: 24, color: color),
                  ),
                ),
              ],
            );
          },
        ),
      ),
    );
  }
}

class _PullRingPainter extends CustomPainter {
  const _PullRingPainter({
    required this.color,
    required this.progress,
    required this.pull,
    required this.pulse,
    required this.angle,
  });

  final Color color;
  final double progress;
  final bool pull;
  final double pulse;
  final double angle;

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    final stroke = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1.15
      ..strokeCap = StrokeCap.round;
    if (pull) {
      final ring = Rect.fromCircle(center: center, radius: 16);
      canvas.drawCircle(
        center,
        16,
        stroke..color = color.withValues(alpha: 0.12),
      );
      canvas.drawArc(
        ring,
        -math.pi / 2,
        2 * math.pi * progress,
        false,
        stroke..color = color,
      );
      return;
    }
    final radius = 13 + pulse;
    final ring = Rect.fromCircle(center: center, radius: radius);
    stroke.color = color.withValues(alpha: pulse * 0.55);
    canvas.drawArc(ring, angle - 0.35, 0.7, false, stroke);
    canvas.drawArc(ring, angle + math.pi - 0.35, 0.7, false, stroke);
  }

  @override
  bool shouldRepaint(_PullRingPainter oldDelegate) =>
      oldDelegate.color != color ||
      oldDelegate.progress != progress ||
      oldDelegate.pull != pull ||
      oldDelegate.pulse != pulse ||
      oldDelegate.angle != angle;
}
