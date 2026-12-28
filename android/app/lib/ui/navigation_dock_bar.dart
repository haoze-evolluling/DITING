// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.

part of 'navigation_dock.dart';

class FloatingNavigationBar extends StatefulWidget {
  const FloatingNavigationBar({
    super.key,
    required this.destinations,
    required this.selectedIndex,
    required this.onSelected,
  });

  final List<NavigationDockDestination> destinations;
  final int selectedIndex;
  final ValueChanged<int> onSelected;

  @override
  State<FloatingNavigationBar> createState() => _FloatingNavigationBarState();
}

class _FloatingNavigationBarState extends State<FloatingNavigationBar>
    with TickerProviderStateMixin {
  late final _Spring _lens = _Spring(this, _selectedIndex.toDouble());
  late final _Spring _lift = _Spring(this, 0);
  late final _Spring _hover = _Spring(this, 0);
  late final _Spring _hoverShow = _Spring(this, 0);
  late final _Spring _swell = _Spring(this, 0);
  late final _Spring _stretch = _Spring(this, 0);
  late final _Spring _jelly = _Spring(this, 0, rest: _jellyRest);
  late final _Spring _glow = _Spring(this, 0);
  late final _Spring _glowSpread = _Spring(this, 0);
  final ValueNotifier<LiquidGlassGlow> _touchGlow = ValueNotifier(
    LiquidGlassGlow.none,
  );
  Offset _glowAt = Offset.zero;
  late final Listenable _barMotion = Listenable.merge([_swell, _stretch]);
  late final Listenable _motion = Listenable.merge([_lens, _lift, _jelly]);
  late final Listenable _hoverMotion = Listenable.merge([_hover, _hoverShow]);
  final List<_Spring> _parallax = [];
  bool _lifted = false;
  int? _pointer;
  int? _pressedIndex;
  double _pressX = 0;
  bool _dragging = false;
  bool _dropping = false;
  VelocityTracker? _tracker;
  Offset? _cursor;
  final ValueNotifier<double?> _hoverAt = ValueNotifier(null);

  int get _lastIndex => math.max(0, widget.destinations.length - 1);

  int get _selectedIndex => widget.selectedIndex.clamp(0, _lastIndex);

  bool get _hasSelection =>
      widget.destinations.isNotEmpty && widget.selectedIndex >= 0;

  _DockLayout _layout = _DockLayout.even(0, 0, 0);
  ({
    List<String> labels,
    TextStyle style,
    TextScaler scaler,
    TextDirection direction,
    Locale? locale,
  })?
  _measuredFor;
  List<({double width, double height})> _labelSizes = const [];

  // Text layout is the dear part of setting out the bar, so it runs only when
  // a label or what shapes it changes, not on every rebuild.
  List<({double width, double height})> _measureLabels(TextStyle style) {
    final key = (
      labels: [
        for (final destination in widget.destinations) destination.label,
      ],
      style: style,
      scaler: MediaQuery.textScalerOf(context),
      direction: Directionality.of(context),
      locale: Localizations.maybeLocaleOf(context),
    );
    final last = _measuredFor;
    if (last == null ||
        !listEquals(last.labels, key.labels) ||
        last.style != key.style ||
        last.scaler != key.scaler ||
        last.direction != key.direction ||
        last.locale != key.locale) {
      _measuredFor = key;
      _labelSizes = [
        for (final label in key.labels) _measureLabel(context, label, style),
      ];
    }
    return _labelSizes;
  }

  @override
  void initState() {
    super.initState();
    _lens
      ..addListener(_wobble)
      ..addListener(_dropLift);
    _lift
      ..addListener(_dropLift)
      ..addListener(_noteLift);
    _glow.addListener(_shine);
    _glowSpread.addListener(_shine);
    _hoverAt.addListener(_leanContent);
    PaintingBinding.instance.systemFonts.addListener(_remeasureLabels);
    _syncParallax();
  }

  void _remeasureLabels() => setState(() => _measuredFor = null);

  @override
  void didUpdateWidget(covariant FloatingNavigationBar oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (_pressedIndex case final index?) {
      final before = oldWidget.destinations[index];
      final after = widget.destinations.elementAtOrNull(index);
      if (before.icon != after?.icon ||
          before.filledIcon != after?.filledIcon ||
          before.label != after?.label) {
        _endPress();
      }
    }
    _syncParallax();
    _leanContent();
    final rest = _lensRest;
    if (_pressedIndex == null && _lens.target != rest) {
      _lens.springTo(rest, _travelSpring);
    }
  }

  @override
  void dispose() {
    for (final parallax in _parallax) {
      parallax.dispose();
    }
    _lens.dispose();
    _lift.dispose();
    _hover.dispose();
    _hoverShow.dispose();
    _swell.dispose();
    _stretch.dispose();
    _jelly.dispose();
    _glow.dispose();
    _glowSpread.dispose();
    _touchGlow.dispose();
    _hoverAt.dispose();
    PaintingBinding.instance.systemFonts.removeListener(_remeasureLabels);
    super.dispose();
  }

  void _wobble() {
    final velocity = _lens.velocity;
    final braking = math.max(0.0, -_lens.acceleration * velocity.sign);
    final target =
        _jellyStretch * _saturate(velocity.abs() / _jellySpeed) -
        _jellySquash * _saturate(braking / _jellyBrake);
    if (target != _jelly.target) {
      _jelly.springTo(target, _jellySpring);
    }
  }

  void _shine() {
    final glow = _glow.value;
    _touchGlow.value = LiquidGlassGlow(
      center: _glowAt,
      reach: _glowReach * (1 + _glowGrowth * _glowSpread.value),
      strength: _glowPeak * glow * glow,
      wash: _glowWash,
    );
  }

  void _syncParallax() {
    final count = widget.destinations.length;
    while (_parallax.length > count) {
      _parallax.removeLast().dispose();
    }
    while (_parallax.length < count) {
      _parallax.add(_Spring(this, 0));
    }
  }

  void _leanContent() {
    final hoverAt = _hoverAt.value;
    for (final (index, parallax) in _parallax.indexed) {
      final offset = hoverAt == null ? 0.0 : hoverAt - index;
      final target = offset.abs() > 0.5
          ? 0.0
          : offset * _hoverMagnet * _hoverParallax;
      if (target != parallax.target) {
        parallax.springTo(target, _hoverSpring);
      }
    }
  }

  void _noteLift() {
    final lifted = _lift.value > 0;
    if (lifted != _lifted) {
      setState(() => _lifted = lifted);
    }
  }

  void _dropLift() {
    if (!_dropping || _pointer != null || _lift.value < _liftSnap) {
      return;
    }
    if ((_lens.target - _lens.value).abs() > _liftRelease) {
      return;
    }
    _dropping = false;
    _lift.springTo(0, _liftSpring);
  }

  double _positionAt(Offset localPosition) {
    final width = context.size!.width;
    final dx = Directionality.of(context) == TextDirection.ltr
        ? localPosition.dx
        : width - localPosition.dx;
    final position = _layout.positionOf(dx - _barPadding);
    if (position < 0) {
      return _rubberBand(position, _overdrag);
    }
    if (position > _lastIndex) {
      return _lastIndex + _rubberBand(position - _lastIndex, _overdrag);
    }
    return position;
  }

  int _indexAt(double position) =>
      _layout.indexAt(_layout.centerAt(position)).clamp(0, _lastIndex);

  double _leanAt(double position) {
    final index = _indexAt(position);
    return index + (position - index) * _hoverMagnet;
  }

  double get _lensRest {
    final hoverAt = _hoverAt.value;
    if (hoverAt == null || _indexAt(hoverAt) != _selectedIndex) {
      return _selectedIndex.toDouble();
    }
    return _leanAt(hoverAt);
  }

  void _leanLens() {
    if (_pressedIndex != null || _indexAt(_lens.target) != _selectedIndex) {
      return;
    }
    final rest = _lensRest;
    if (_lens.target != rest) {
      _lens.springTo(rest, _hoverSpring);
    }
  }

  void _showHover() {
    final cursor = _cursor;
    if (cursor == null || _pointer != null || widget.destinations.isEmpty) {
      return;
    }
    final position = _positionAt(cursor);
    final target = _leanAt(position);
    _hoverAt.value = position;
    if (_hoverShow.target == 0 && _hoverShow.value == 0) {
      _hover.jumpTo(target);
    } else {
      _hover.springTo(target, _hoverSpring);
    }
    _hoverShow.springTo(1, _fadeSpring);
    _leanLens();
  }

  void _settleSwell(SpringDescription spring) {
    final target = _cursor == null ? 0.0 : _hoverSwell;
    if (_pointer == null && _swell.target != target) {
      _swell.springTo(target, spring);
    }
  }

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final labelStyle = AppTextRole.dockLabel.of(context);
    final labels = _measureLabels(labelStyle);
    final lineHeight = labels.fold(
      0.0,
      (height, label) => math.max(height, label.height),
    );
    final glass = LiquidGlassScope.of(context);
    final ultra =
        LiquidGlassScope.qualityOf(context) == LiquidGlassQuality.ultra;
    final wallpaperOpacity = PageBackgroundScope.opacityOf(context);
    final fill = SurfaceLevel.floatingOf(colorScheme).colorOf(colorScheme);
    final bar = _DockSurface(
      glass: glass,
      style: LiquidGlassStyle.pill(colorScheme),
      shadows: ultra ? dockGlassShadows(colorScheme) : const [],
      glow: _touchGlow,
      child: Material(
        color: glass
            ? Colors.transparent
            : wallpaperOpacity == null
            ? fill
            : fill.withValues(alpha: wallpaperOpacity),
        shape: _dockShape,
        child: Listener(
          behavior: HitTestBehavior.opaque,
          onPointerDown: _handlePointerDown,
          onPointerMove: _handlePointerMove,
          onPointerUp: _handlePointerEnd,
          onPointerCancel: _handlePointerEnd,
          child: MouseRegion(
            onHover: _handleHover,
            onExit: _handleExit,
            child: Padding(
              padding: const EdgeInsets.all(_barPadding),
              child: _FilledBoundary(
                child: LayoutBuilder(
                  builder: (context, constraints) {
                    final layout = _layout = _dockLayout(constraints.maxWidth, [
                      for (final label in labels) label.width,
                    ]);
                    double roomOf(int index) =>
                        layout.cells[index] - _labelInset * 2;
                    Rect lensRect() => layout.lensRect(
                      position: _lens.value,
                      stretch: _jelly.value,
                      height: constraints.maxHeight,
                      lift: _lift.value,
                    );
                    Widget items(_LensPart part) => Padding(
                      padding: EdgeInsets.symmetric(horizontal: layout.inset),
                      child: Row(
                        children: [
                          for (final (index, destination)
                              in widget.destinations.indexed)
                            SizedBox(
                              width: layout.cells[index],
                              child: _FloatingBarItem(
                                destination: destination,
                                selected:
                                    _hasSelection && index == _selectedIndex,
                                index: index,
                                part: part,
                                lens: _lens,
                                slots: layout,
                                jelly: _jelly,
                                parallax: _parallax[index],
                                lift: _lift,
                                labelStyle: labelStyle,
                                labelHeight: lineHeight,
                                labelOverflows:
                                    labels[index].width > roomOf(index),
                                onActivate: () => widget.onSelected(index),
                              ),
                            ),
                        ],
                      ),
                    );
                    final lensed = glass && _lifted && _hasSelection;
                    return Stack(
                      clipBehavior: Clip.none,
                      children: [
                        if (_hasSelection)
                          AnimatedBuilder(
                            animation: _motion,
                            builder: (_, _) => _Lens(
                              rect: lensRect(),
                              lift: _lift.value,
                              glass: glass,
                            ),
                          ),
                        if (_hasSelection)
                          AnimatedBuilder(
                            animation: _hoverMotion,
                            builder: (_, _) => _HoverHighlight(
                              start:
                                  layout.centerAt(_hover.value) -
                                  layout.lensAt(_hover.value) / 2,
                              width: layout.lensAt(_hover.value),
                              opacity: _hoverShow.value,
                            ),
                          ),
                        if (glass && _hasSelection)
                          AnimatedBuilder(
                            animation: _motion,
                            builder: (_, _) =>
                                _GlassLens(rect: lensRect(), lift: _lift.value),
                          ),
                        items(lensed ? _LensPart.outside : _LensPart.both),
                        if (lensed)
                          AnimatedBuilder(
                            animation: _motion,
                            builder: (_, child) => _LensContent(
                              rect: lensRect(),
                              lift: _lift.value,
                              warp: ultra,
                              child: child!,
                            ),
                            child: items(_LensPart.inside),
                          ),
                      ],
                    );
                  },
                ),
              ),
            ),
          ),
        ),
      ),
    );
    return AnimatedBuilder(
      animation: _barMotion,
      builder: (_, child) => _PressTransform(
        lift: _swell.value,
        pull: Offset(_stretch.value, 0),
        child: child,
      ),
      child: bar,
    );
  }
}

class _FilledBoundary extends StatelessWidget {
  const _FilledBoundary({required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    final filled = BarItemPresence.filledOf(context);
    final boundary = RepaintBoundary(child: child);
    if (filled == null) {
      return boundary;
    }
    return ValueListenableBuilder(
      valueListenable: filled,
      builder: (_, filled, child) => Visibility(
        visible: filled,
        maintainState: true,
        maintainAnimation: true,
        maintainSize: true,
        child: child!,
      ),
      child: boundary,
    );
  }
}
