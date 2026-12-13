// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:math' as math;

import 'package:diting_android/ui/card_surface.dart';
import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/liquid_glass.dart';
import 'package:diting_android/ui/press_surface.dart';
import 'package:diting_android/ui/segmented_control_boxes.dart';
import 'package:diting_android/ui/shape.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:diting_android/ui/typography.dart';
import 'package:flutter/foundation.dart' show listEquals;
import 'package:flutter/gestures.dart';
import 'package:flutter/physics.dart';
import 'package:flutter/scheduler.dart';
import 'package:material_ui/material_ui.dart';

const double _inset = 4;
const double _height = 44;
const double _lineHeight = 20;
const double _labelPadding = 8;

/// The iOS 27 thumb measured 28 tall; every length measured under a finger is
/// carried over by the ratio of the thumbs, DITING's 36 to 28.
const double _thumbHeight = _height - 2 * _inset;
const double _ratio = _thumbHeight / 28;

const double _liftX = 12 * _ratio;
const double _liftY = 8 * _ratio;
const double _shadowBlur = 3 * _ratio;
const double _shadowOffset = 7 * _ratio;
const double _liftDistance = 25 * _ratio;
const double _unseenLift = 1 / 255;

/// How far the lens's center may go past the end segments' centers.
const double _reach = 12;

// Stiffness and damping, mass 1, in s⁻². The stretch answers the lens's speed
// in points a second with a loosely damped spring, an approximation of what
// was measured, and the width and height trade at constant area.
const double _liftK = 600;
const double _liftC = 48;
const double _followK = 500;
const double _followC = 39;
const double _slideK = 240.25;
const double _slideC = 26.35;
const double _stretchK = 162;
const double _stretchC = 7.6;
const double _stretchGain = 1.2e-4;
const double _stretchArea = 1.07;

const double _pressedLabel = 0.2;
const _dimSpring = SpringDescription(mass: 1, stiffness: 169, damping: 26);

/// The most the lens reaches above and below its control, over the flicks and
/// slides of a control of segments up to 120 wide measured at 16 ms frames,
/// when it squashes on stopping. A page leaves this above and below a
/// switcher, or a later sibling paints over the lens.
const double segmentedControlOverhangY = 10.0;

/// iOS 27's segmented control feel: the thumb lifts under a finger, follows
/// it with a constant-area stretch, and the segment under the finger is
/// chosen when it lets go.
class SegmentedControl<T> extends StatefulWidget {
  const SegmentedControl({
    super.key,
    required this.segments,
    required this.value,
    required this.onChanged,
  });

  final List<(T, String)> segments;
  final T value;

  /// Asked for the segment a tap or a release chose. The control keeps
  /// showing [value]: a parent that does not adopt the choice finds the thumb
  /// back on [value] by the next frame.
  final ValueChanged<T> onChanged;

  @override
  State<SegmentedControl<T>> createState() => _SegmentedControlState<T>();
}

class _Frame extends ChangeNotifier {
  void bump() => notifyListeners();
}

class _SegmentedControlState<T> extends State<SegmentedControl<T>>
    with SingleTickerProviderStateMixin {
  final _frame = _Frame();
  late final Ticker _ticker = createTicker(_tick);
  Duration _elapsed = Duration.zero;

  double _x = 0;
  double _vx = 0;
  double _lift = 0;
  double _vlift = 0;
  double _stretch = 1;
  double _vstretch = 0;

  late int _target;
  double _segmentWidth = 1;
  double _width = 0;
  double _controlHeight = _height;
  bool _instant = false;
  bool _rtl = false;
  bool _glass = false;
  bool _warps = false;
  bool _dragging = false;
  double _grab = 0;
  double _finger = 0;
  List<TextPainter> _labels = const [];
  List<Object?> _labelInputs = const [];

  @override
  void initState() {
    super.initState();
    _target = _indexOf(widget.value);
  }

  int _indexOf(T value) =>
      widget.segments.indexWhere((segment) => segment.$1 == value);

  double _centerOf(int index) {
    final center = _inset + (index + 0.5) * _segmentWidth;
    return _rtl ? _width - center : center;
  }

  double get _leftmost => _centerOf(_rtl ? widget.segments.length - 1 : 0);
  double get _rightmost => _centerOf(_rtl ? 0 : widget.segments.length - 1);

  int _indexAt(double x) {
    final from = _rtl ? _width - x : x;
    return ((from - _inset) / _segmentWidth).floor().clamp(
      0,
      widget.segments.length - 1,
    );
  }

  double get _goal => _dragging ? _finger : _centerOf(math.max(_target, 0));

  double get _liftGoal =>
      _dragging || (_goal - _x).abs() > _liftDistance ? 1 : 0;

  @override
  void didUpdateWidget(SegmentedControl<T> oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (_dragging) {
      return;
    }
    final index = _indexOf(widget.value);
    if (index >= 0 && index != _target) {
      _target = index;
      _wake();
    }
    _target = index;
  }

  @override
  void dispose() {
    _ticker.dispose();
    _frame.dispose();
    _disposeLabels();
    super.dispose();
  }

  void _disposeLabels() {
    for (final label in _labels) {
      label.dispose();
    }
  }

  List<TextPainter> _labelsFor({
    required TextStyle style,
    required TextScaler scaler,
    required TextDirection direction,
    required double maxWidth,
    required int maxLines,
  }) {
    final inputs = <Object?>[
      style,
      scaler,
      direction,
      maxWidth,
      maxLines,
      for (final (_, label) in widget.segments) label,
    ];
    if (!listEquals(inputs, _labelInputs)) {
      _disposeLabels();
      _labelInputs = inputs;
      _labels = [
        for (final (_, label) in widget.segments)
          TextPainter(
            text: TextSpan(text: label, style: style),
            maxLines: maxLines,
            ellipsis: '…',
            textAlign: TextAlign.center,
            textScaler: scaler,
            textDirection: direction,
          )..layout(maxWidth: maxWidth),
      ];
    }
    return _labels;
  }

  void _wake() {
    if (_instant) {
      _rest();
      _frame.bump();
    } else if (!_ticker.isActive) {
      _elapsed = Duration.zero;
      _ticker.start();
    }
  }

  void _rest() {
    _x = _goal;
    _lift = _liftGoal;
    _stretch = 1;
    _vx = _vlift = _vstretch = 0;
  }

  void _tick(Duration elapsed) {
    final dt = ((elapsed - _elapsed).inMicroseconds / 1e6).clamp(0.0, 0.05);
    _elapsed = elapsed;
    _advance(dt);
    if (_settled()) {
      _rest();
      _ticker.stop();
    }
    _frame.bump();
  }

  void _advance(double dt) {
    if (dt <= 0) {
      return;
    }
    final steps = (dt / 0.004).ceil();
    final h = dt / steps;
    final k = _dragging ? _followK : _slideK;
    final c = _dragging ? _followC : _slideC;
    for (var i = 0; i < steps; i++) {
      _vx += (k * (_goal - _x) - c * _vx) * h;
      _x += _vx * h;
      _vlift += (_liftK * (_liftGoal - _lift) - _liftC * _vlift) * h;
      _lift += _vlift * h;
      final stretching = 1 + _stretchGain * _vx.abs() / _ratio;
      _vstretch +=
          (_stretchK * (stretching - _stretch) - _stretchC * _vstretch) * h;
      _stretch += _vstretch * h;
    }
  }

  bool _settled() =>
      (_goal - _x).abs() < 0.01 &&
      _vx.abs() < 0.05 &&
      (_liftGoal - _lift).abs() < 0.002 &&
      _vlift.abs() < 0.01 &&
      (_stretch - 1).abs() < 0.003 &&
      _vstretch.abs() < 0.03;

  double get _glassLift =>
      _glass && _lift > _unseenLift ? math.min(_lift, 1) : 0;

  Rect get _lens {
    final stretch = _stretch.clamp(0.7, 1.6);
    final lift = _lift.clamp(0.0, 1.0);
    final thumbHeight = _controlHeight - 2 * _inset;
    final width = (_segmentWidth + 2 * _liftX * lift) * stretch;
    final height =
        (thumbHeight + 2 * _liftY * lift) / math.pow(stretch, _stretchArea);
    return Rect.fromCenter(
      center: Offset(_x, _controlHeight / 2),
      width: width,
      height: height,
    );
  }

  bool _grabs(Offset position) =>
      _indexOf(widget.value) >= 0 &&
      (position.dx - _x).abs() <= _lens.width / 2;

  void _handleDown(DragDownDetails details) {
    _dragging = true;
    _grab = details.localPosition.dx - _x;
    _finger = _x;
    _wake();
  }

  void _handleUpdate(DragUpdateDetails details) {
    _finger = (details.localPosition.dx - _grab).clamp(
      _leftmost - _reach,
      _rightmost + _reach,
    );
    _wake();
  }

  void _handleEnd(DragEndDetails details) => _release(_indexAt(_finger));

  void _handleCancel() {
    if (_dragging) {
      _release(_indexOf(widget.value));
    }
  }

  void _release(int index) {
    _dragging = false;
    if (index < 0) {
      _wake();
      return;
    }
    _target = index;
    _wake();
    final option = widget.segments[index].$1;
    if (option != widget.value) {
      widget.onChanged(option);
    }
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted || _dragging) {
        return;
      }
      final held = _indexOf(widget.value);
      if (held >= 0 && held != _target) {
        _target = held;
        _wake();
      }
    });
  }

  static double _wrappedHeight(BuildContext context) =>
      2 * MediaQuery.textScalerOf(context).scale(_lineHeight) + 2 * _inset + 4;

  static bool _overflows(
    BuildContext context,
    String label,
    double segmentWidth,
  ) {
    if (!segmentWidth.isFinite) {
      return false;
    }
    final painter = TextPainter(
      text: TextSpan(text: label, style: AppTextRole.bodyStrong.of(context)),
      textDirection: Directionality.of(context),
      textScaler: MediaQuery.textScalerOf(context),
      maxLines: 1,
    )..layout();
    final width = painter.width;
    painter.dispose();
    return width > segmentWidth - 2 * _labelPadding;
  }

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    _instant = context.disableAnimations;
    _glass = LiquidGlassScope.of(context);
    _warps =
        _glass &&
        LiquidGlassScope.qualityOf(context) == LiquidGlassQuality.ultra;
    final scaler = MediaQuery.textScalerOf(context);
    final direction = Directionality.of(context);
    final count = widget.segments.length;
    final index = _indexOf(widget.value);
    final regular = AppTextRole.body
        .of(context)
        .copyWith(color: colorScheme.onSurfaceVariant);
    final chosen = AppTextRole.bodyStrong
        .of(context)
        .copyWith(color: colorScheme.onPrimary);

    return LayoutBuilder(
      builder: (context, constraints) {
        final width = constraints.maxWidth;
        final segmentWidth = (width - 2 * _inset) / count;
        final wrapped = widget.segments.any(
          (segment) => _overflows(context, segment.$2, segmentWidth),
        );
        final height = wrapped ? _wrappedHeight(context) : _height;
        final rtl = direction == TextDirection.rtl;
        _controlHeight = height;
        if (width != _width || segmentWidth != _segmentWidth || rtl != _rtl) {
          _width = width;
          _segmentWidth = segmentWidth;
          _rtl = rtl;
          if (!_ticker.isActive && !_dragging) {
            _x = _goal;
          }
        }
        final maxLines = wrapped ? 2 : 1;
        final labels = _labelsFor(
          style: chosen,
          scaler: scaler,
          direction: direction,
          maxWidth: math.max(0, segmentWidth - 2 * _labelPadding),
          maxLines: maxLines,
        );
        return SizedBox(
          height: height,
          child: RawGestureDetector(
            gestures: {
              _ThumbDrag: GestureRecognizerFactoryWithHandlers<_ThumbDrag>(
                _ThumbDrag.new,
                (drag) => drag
                  ..grabs = _grabs
                  ..dragStartBehavior = DragStartBehavior.down
                  ..onDown = _handleDown
                  ..onUpdate = _handleUpdate
                  ..onEnd = _handleEnd
                  ..onCancel = _handleCancel,
              ),
            },
            child: _stack(
              labels: labels,
              regular: regular,
              restingInk: colorScheme.onPrimary,
              glassInk: colorScheme.onSurface,
              maxLines: maxLines,
              shown: index >= 0,
            ),
          ),
        );
      },
    );
  }

  Widget _stack({
    required List<TextPainter> labels,
    required TextStyle regular,
    required Color restingInk,
    required Color glassInk,
    required int maxLines,
    required bool shown,
  }) {
    return Stack(
      clipBehavior: Clip.none,
      children: [
        const Positioned.fill(child: _Track()),
        Positioned.fill(
          child: OutsideLens(
            lens: () => shown ? _lens : null,
            shape: AppShape.full,
            repaint: _frame,
            child: RepaintBoundary(
              child: Padding(
                padding: const EdgeInsets.all(_inset),
                child: Row(
                  children: [
                    for (final (option, label) in widget.segments)
                      Expanded(
                        child: _Segment(
                          selected: option == widget.value,
                          label: label,
                          style: regular,
                          maxLines: maxLines,
                          onPressed: () => widget.onChanged(option),
                        ),
                      ),
                  ],
                ),
              ),
            ),
          ),
        ),
        if (shown)
          AnimatedBuilder(
            animation: _frame,
            builder: (context, _) {
              final lift = _glassLift;
              return Positioned.fromRect(
                rect: _lens,
                child: RepaintBoundary(
                  child: lift == 0 ? const _Thumb() : _Thumb(glassLift: lift),
                ),
              );
            },
          ),
        if (shown)
          Positioned.fill(
            child: IgnorePointer(
              child: _bent(
                CustomPaint(
                  painter: _LensLabels(
                    () => _lens,
                    () => _glassLift,
                    (restingInk, glassInk),
                    _glass,
                    labels,
                    _segmentWidth,
                    _rtl,
                    _frame,
                  ),
                ),
              ),
            ),
          ),
      ],
    );
  }

  Widget _bent(Widget labels) {
    if (!_warps) {
      return labels;
    }
    return AnimatedBuilder(
      animation: _frame,
      builder: (context, labels) {
        final lift = _glassLift;
        if (lift == 0) {
          return labels!;
        }
        return _BentLabels(
          rect: _lens,
          lift: lift,
          // The dock's bend smears a line of text into a blot at this size.
          style: LiquidGlassStyle.lensContent(context.colorScheme)
              .copyWith(refraction: 8, dispersion: 1.5, rimBlur: 1),
          ground: _trackColor(context),
          child: labels!,
        );
      },
      child: labels,
    );
  }
}

class _ThumbDrag extends HorizontalDragGestureRecognizer {
  bool Function(Offset position) grabs = (_) => false;

  @override
  void addAllowedPointer(PointerDownEvent event) {
    if (grabs(event.localPosition)) {
      super.addAllowedPointer(event);
    }
  }
}

class _Segment extends StatefulWidget {
  const _Segment({
    required this.selected,
    required this.label,
    required this.style,
    required this.maxLines,
    required this.onPressed,
  });

  final bool selected;
  final String label;
  final TextStyle style;
  final int maxLines;
  final VoidCallback onPressed;

  @override
  State<_Segment> createState() => _SegmentState();
}

class _SegmentState extends State<_Segment>
    with SingleTickerProviderStateMixin {
  late final AnimationController _opacity = AnimationController.unbounded(
    vsync: this,
    value: 1,
  );

  @override
  void dispose() {
    _opacity.dispose();
    super.dispose();
  }

  void _fadeTo(double target) {
    if (!mounted) {
      return;
    }
    if (context.disableAnimations) {
      _opacity.value = target;
      return;
    }
    _opacity.animateWith(
      SpringSimulation(
        _dimSpring,
        _opacity.value,
        target,
        _opacity.velocity,
        tolerance: const Tolerance(distance: 1e-3, velocity: 1e-2),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final selected = widget.selected;
    return Listener(
      behavior: HitTestBehavior.translucent,
      onPointerDown: (_) {
        if (!selected) {
          _fadeTo(_pressedLabel);
        }
      },
      onPointerUp: (_) => _fadeTo(1),
      onPointerCancel: (_) => _fadeTo(1),
      child: Semantics(
        selected: selected,
        button: true,
        child: PressSurface(
          fill: const Color(0x00000000),
          shape: AppShape.full,
          look: PressLook.none,
          ringStandsOff: selected,
          selected: selected,
          childFills: true,
          // A null onPressed would unfocus the selected segment.
          onPressed: selected ? () {} : widget.onPressed,
          child: Center(
            child: AnimatedBuilder(
              animation: _opacity,
              builder: (context, child) => Opacity(
                opacity: _opacity.value.clamp(0.0, 1.0),
                child: child,
              ),
              child: Text(
                widget.label,
                maxLines: widget.maxLines,
                textAlign: TextAlign.center,
                overflow: TextOverflow.ellipsis,
                style: widget.style,
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _LensLabels extends CustomPainter {
  _LensLabels(
    this.lens,
    this.glassLift,
    this.inks,
    this.glass,
    this.labels,
    this.segmentWidth,
    this.rtl,
    Listenable repaint,
  ) : super(repaint: repaint);

  final Rect Function() lens;
  final double Function() glassLift;
  final (Color, Color) inks;
  final bool glass;
  final List<TextPainter> labels;
  final double segmentWidth;
  final bool rtl;

  @override
  void paint(Canvas canvas, Size size) {
    canvas
      ..save()
      ..clipPath(AppShape.full.getOuterPath(lens()));
    final color = Color.lerp(inks.$1, inks.$2, glassLift())!;
    for (final (index, label) in labels.indexed) {
      final span = label.text! as TextSpan;
      if (span.style!.color != color) {
        label.text = TextSpan(
          text: span.text,
          style: span.style!.copyWith(color: color),
        );
      }
      final center = _inset + (index + 0.5) * segmentWidth;
      final left = (rtl ? size.width - center : center) - label.width / 2;
      label.paint(canvas, Offset(left, (size.height - label.height) / 2));
    }
    canvas.restore();
  }

  @override
  bool shouldRepaint(_LensLabels oldDelegate) =>
      oldDelegate.inks != inks ||
      oldDelegate.glass != glass ||
      oldDelegate.labels != labels ||
      oldDelegate.segmentWidth != segmentWidth ||
      oldDelegate.rtl != rtl;
}

class _BentLabels extends StatelessWidget {
  const _BentLabels({
    required this.rect,
    required this.lift,
    required this.style,
    required this.ground,
    required this.child,
  });

  final Rect rect;
  final double lift;
  final LiquidGlassStyle style;
  final Color ground;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return ClipPath(
      clipper: _LensClip(rect),
      clipBehavior: Clip.antiAliasWithSaveLayer,
      child: Stack(
        clipBehavior: Clip.none,
        children: [
          Positioned.fill(child: child),
          Positioned.fromRect(
            rect: rect,
            child: LiquidGlass(
              style: style.copyWith(ground: ground).scale(lift),
            ),
          ),
        ],
      ),
    );
  }
}

class _LensClip extends CustomClipper<Path> {
  const _LensClip(this.rect);

  final Rect rect;

  @override
  Path getClip(Size size) => AppShape.full.getOuterPath(rect);

  @override
  bool shouldReclip(_LensClip oldClipper) => rect != oldClipper.rect;
}

Color _trackColor(BuildContext context) =>
    context.raisedSurfaceLevel.colorOf(context.colorScheme);

class _Track extends StatelessWidget {
  const _Track();

  @override
  Widget build(BuildContext context) {
    return DecoratedBox(
      decoration: ShapeDecoration(
        color: _trackColor(context),
        shape: AppShape.full,
      ),
    );
  }
}

class _Thumb extends StatelessWidget {
  const _Thumb({this.glassLift = 0});

  final double glassLift;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final fill = DecoratedBox(
      decoration: ShapeDecoration(
        color: colorScheme.primary.withValues(alpha: 1 - glassLift),
        shape: AppShape.full,
      ),
    );
    if (glassLift == 0) {
      return IgnorePointer(child: fill);
    }
    return IgnorePointer(
      child: LiquidGlass(
        // The lens's parting of colors shows as blotches where the track's
        // edges bend around its corners.
        style: LiquidGlassStyle.lens(colorScheme)
            .copyWith(dispersion: 0)
            .scale(glassLift),
        // The pane casts it only outside itself; a decoration's fills the
        // whole shape and shows through the clear lens as a grey smudge.
        shadows: [
          BoxShadow(
            color: colorScheme.shadow.withValues(alpha: 0.06 * glassLift),
            blurRadius: _shadowBlur,
            offset: const Offset(0, _shadowOffset),
          ),
        ],
        child: fill,
      ),
    );
  }
}
