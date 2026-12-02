// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
part of 'bar_item_presence.dart';

/// SwiftUI's swell of a glass container that changes its glyph.
final _pulseUp = SpringSimulation(
  SpringDescription.withDurationAndBounce(
    duration: const Duration(milliseconds: 292),
    bounce: 0.5,
  ),
  0,
  1,
  0,
);
final _pulseDownAcross = SpringSimulation(
  SpringDescription.withDurationAndBounce(
    duration: const Duration(milliseconds: 416),
    bounce: 0.5,
  ),
  0,
  1,
  0,
);
final _pulseDownDown = SpringSimulation(
  SpringDescription.withDurationAndBounce(
    duration: const Duration(milliseconds: 416),
    bounce: 0.416,
  ),
  0,
  1,
  0,
);
const _pulseAcrossLag = 0.142;
const _pulseDownLag = 0.113;
const _pulseSwell = 0.2;
const _pulseLength = Duration(milliseconds: 900);

double _springAt(Simulation spring, double time) =>
    time <= 0 ? 0 : spring.x(time);

({double across, double down}) _pulseAt(double progress) {
  final time =
      progress * _pulseLength.inMicroseconds / Duration.microsecondsPerSecond;
  final up = _springAt(_pulseUp, time);
  return (
    across:
        1 +
        _pulseSwell *
            (up - _springAt(_pulseDownAcross, time - _pulseAcrossLag)),
    down:
        1 +
        _pulseSwell * (up - _springAt(_pulseDownDown, time - _pulseDownLag)),
  );
}

class _PresenceScope extends InheritedWidget {
  const _PresenceScope({
    required this.presence,
    required this.swap,
    required this.swapped,
    required this.filled,
    required super.child,
  });

  final Animation<double> presence;
  final Animation<double> swap;
  final Widget? swapped;
  final ValueListenable<bool> filled;

  @override
  bool updateShouldNotify(_PresenceScope oldWidget) =>
      presence != oldWidget.presence ||
      swap != oldWidget.swap ||
      swapped != oldWidget.swapped ||
      filled != oldWidget.filled;
}

/// The glyph of a bar item, growing out of the glyph it swaps in its
/// container as that one shrinks away.
class BarItemGlyph extends StatefulWidget {
  const BarItemGlyph({super.key, required this.child});

  final Widget child;

  @override
  State<BarItemGlyph> createState() => _BarItemGlyphState();
}

class _BarItemGlyphState extends State<BarItemGlyph> {
  final _own = GlobalKey();

  @override
  Widget build(BuildContext context) {
    final own = KeyedSubtree(key: _own, child: widget.child);
    final scope = context.dependOnInheritedWidgetOfExactType<_PresenceScope>();
    if (scope == null) {
      return own;
    }
    final blurs =
        LiquidGlassScope.of(context) &&
        LiquidGlassScope.qualityOf(context) == LiquidGlassQuality.ultra;
    final swapped = scope.swapped;
    if (swapped == null) {
      if (!blurs) {
        return own;
      }
      return AnimatedBuilder(
        animation: scope.presence,
        builder: (_, child) => _blurAbsent(scope.presence.value, child!),
        child: own,
      );
    }
    return AnimatedBuilder(
      animation: scope.swap,
      builder: (_, child) => Stack(
        alignment: Alignment.center,
        children: [
          _GlyphSwap(shown: 1 - scope.swap.value, blurs: blurs, child: swapped),
          _GlyphSwap(shown: scope.swap.value, blurs: blurs, child: child!),
        ],
      ),
      child: own,
    );
  }
}

Widget _blurAbsent(double shown, Widget child) {
  final sigma = _absentBlur * clampDouble(1 - shown, 0, 1);
  return ImageFiltered(
    enabled: sigma > 0,
    imageFilter: ImageFilter.blur(sigmaX: sigma, sigmaY: sigma),
    child: child,
  );
}

class _GlyphSwap extends StatelessWidget {
  const _GlyphSwap({
    required this.shown,
    required this.blurs,
    required this.child,
  });

  final double shown;
  final bool blurs;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Opacity(
      opacity: clampDouble(shown, 0, 1),
      child: Transform.scale(
        scale: _swappedGlyphScale + (1 - _swappedGlyphScale) * shown,
        child: blurs ? _blurAbsent(shown, child) : child,
      ),
    );
  }
}

class _Presence extends SingleChildRenderObjectWidget {
  const _Presence({
    required this.presence,
    required this.pulse,
    required this.scales,
    super.child,
  });

  final Animation<double> presence;
  final Animation<double> pulse;
  final bool scales;

  @override
  RenderObject createRenderObject(BuildContext context) =>
      _RenderPresence(presence, pulse, scales: scales);

  @override
  void updateRenderObject(BuildContext context, _RenderPresence renderObject) {
    renderObject
      ..presence = presence
      ..pulse = pulse
      ..scales = scales;
  }
}

/// Paints its child as it is once fully present, so a bar at rest keeps no
/// layer of its own.
class _RenderPresence extends RenderProxyBox {
  _RenderPresence(this._presence, this._pulse, {required bool scales})
    : _scales = scales;

  bool _scales;
  set scales(bool value) {
    if (value != _scales) {
      _scales = value;
      markNeedsPaint();
    }
  }

  Animation<double> _presence;
  set presence(Animation<double> value) {
    if (identical(value, _presence)) {
      return;
    }
    if (attached) {
      _presence.removeListener(_handlePresence);
      value.addListener(_handlePresence);
    }
    _presence = value;
    _handlePresence();
  }

  Animation<double> _pulse;
  set pulse(Animation<double> value) {
    if (identical(value, _pulse)) {
      return;
    }
    if (attached) {
      _pulse.removeListener(_handlePresence);
      value.addListener(_handlePresence);
    }
    _pulse = value;
    _handlePresence();
  }

  final _transformLayer = LayerHandle<TransformLayer>();
  late bool _present = _isPresent;
  late bool _absent = _isAbsent;

  bool get _isPresent =>
      _presence.value == 1 && (_pulse.value == 0 || _pulse.value == 1);

  bool get _isAbsent => _presence.value <= 0;

  var painted = false;

  void _handlePresence() {
    final present = _isPresent;
    if (present != _present) {
      _present = present;
      markNeedsCompositingBitsUpdate();
    }
    final absent = _isAbsent;
    if (absent != _absent) {
      _absent = absent;
      markNeedsSemanticsUpdate();
    }
    markNeedsPaint();
  }

  @override
  bool get alwaysNeedsCompositing => child != null && !_present;

  Matrix4 get _transform {
    final scale = _scales
        ? _absentScale - (_absentScale - 1) * _presence.value
        : 1.0;
    final pulse = _pulseAt(_pulse.value);
    final center = size.center(Offset.zero);
    return Matrix4.translationValues(center.dx, center.dy, 0)
      ..scaleByDouble(scale * pulse.across, scale * pulse.down, 1, 1)
      ..translateByDouble(-center.dx, -center.dy, 0, 1);
  }

  @override
  void attach(PipelineOwner owner) {
    super.attach(owner);
    _presence.addListener(_handlePresence);
    _pulse.addListener(_handlePresence);
    _handlePresence();
  }

  @override
  void detach() {
    _presence.removeListener(_handlePresence);
    _pulse.removeListener(_handlePresence);
    super.detach();
  }

  @override
  void dispose() {
    _transformLayer.layer = null;
    super.dispose();
  }

  @override
  void visitChildrenForSemantics(RenderObjectVisitor visitor) {
    if (!_absent) {
      super.visitChildrenForSemantics(visitor);
    }
  }

  @override
  void paint(PaintingContext context, Offset offset) {
    final child = this.child;
    painted = child != null;
    if (child == null || _present) {
      _transformLayer.layer = null;
      super.paint(context, offset);
      return;
    }
    final alpha = Color.getAlphaFromOpacity(clampDouble(_presence.value, 0, 1));
    if (alpha == 0) {
      painted = false;
      _transformLayer.layer = null;
      return;
    }
    _transformLayer.layer = context.pushTransform(
      needsCompositing,
      offset,
      _transform,
      (context, offset) => LiquidGlassFade.push(
        context,
        offset,
        alpha,
        (context, offset) => context.paintChild(child, offset),
      ),
      oldLayer: _transformLayer.layer,
    );
  }

  @override
  void applyPaintTransform(RenderBox child, Matrix4 transform) {
    if (!_present) {
      transform.multiply(_transform);
    }
  }

  @override
  bool hitTestChildren(BoxHitTestResult result, {required Offset position}) {
    return result.addWithPaintTransform(
      transform: _present ? null : _transform,
      position: position,
      hitTest: (result, position) =>
          super.hitTestChildren(result, position: position),
    );
  }
}
