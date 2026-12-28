// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'dart:ui' show ImageFilter;

import 'package:diting_android/ui/liquid_glass.dart';
import 'package:diting_android/ui/sheet_navigator.dart';
import 'package:diting_android/ui/page_transition.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/physics.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/scheduler.dart';
import 'package:material_ui/material_ui.dart';

part 'bar_item_presence_layout.dart';
part 'bar_item_presence_spring.dart';

final _presenceSpring = SpringDescription.withDurationAndBounce(
  duration: const Duration(milliseconds: 416),
  bounce: 0.25,
);
const _absentScale = 1.2;
const _absentBlur = 10.0;
const _swappedGlyphScale = 0.2;

const _barItemGlass = Object();

final _titleSpring = SpringDescription.withDurationAndBounce(
  duration: const Duration(milliseconds: 330),
);

bool _sameGlyph(Widget a, Widget b) =>
    identical(a, b) ||
    (a is Icon &&
        b is Icon &&
        a.icon == b.icon &&
        a.size == b.size &&
        a.color == b.color);

class BarItemPresence extends StatefulWidget {
  const BarItemPresence({super.key, required this.child})
    : _kind = _PresenceKind.item;

  const BarItemPresence.held({super.key, required this.child})
    : _kind = _PresenceKind.held;

  const BarItemPresence.title({super.key, required this.child})
    : _kind = _PresenceKind.title;

  const BarItemPresence.foot({super.key, required this.child})
    : _kind = _PresenceKind.foot;

  final _PresenceKind _kind;

  final Widget child;

  static Animation<double>? of(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<_PresenceScope>()?.presence;

  static ValueListenable<bool>? filledOf(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<_PresenceScope>()?.filled;

  @override
  State<BarItemPresence> createState() => _BarItemPresenceState();
}

class _BarItemPresenceState extends State<BarItemPresence>
    with TickerProviderStateMixin {
  static final _live = <_BarItemPresenceState>{};
  static var _pairingScheduled = false;

  final _itemKey = GlobalKey();
  final _overlay = OverlayPortalController();
  late final _presence = AnimationController.unbounded(vsync: this)
    ..addStatusListener(_handlePresenceStatus);
  late final _swap = AnimationController.unbounded(vsync: this, value: 1)
    ..addStatusListener(_handleSwapStatus);
  late final _pulse = AnimationController(vsync: this, duration: _pulseLength)
    ..addStatusListener(_handlePresenceStatus);
  Widget? _swapped;
  ValueListenable<BarItemsMotion>? _motion;
  Animation<double>? _covering;
  final _filled = ValueNotifier(true);
  CardRouteMixin<Object?>? _route;
  Listenable? _routeMotion;
  double? _target;

  Rect? _rest;
  Size? _slotSize;
  BoxConstraints? _slotConstraints;
  var _overRoutes = false;
  var _liftScheduled = false;
  var _remeasureScheduled = false;

  var _tracking = false;

  bool get _materializes => widget._kind == _PresenceKind.item;

  BarItemsMotion get _now => switch ((widget._kind, _motion?.value)) {
    (_, null) ||
    (
      _PresenceKind.title || _PresenceKind.foot,
      (lifted: false, moving: _, shown: _, tracking: _),
    ) => (lifted: false, moving: false, shown: true, tracking: null),
    (
      _PresenceKind.held,
      (lifted: true, moving: _, :final shown, :final tracking),
    ) =>
      (
        lifted: true,
        moving: false,
        shown: shown,
        tracking: tracking ?? (shown ? null : 1 - (_covering?.value ?? 0)),
      ),
    (_PresenceKind.held, _) => (
      lifted: false,
      moving: false,
      shown: true,
      tracking: null,
    ),
    (_PresenceKind.title || _PresenceKind.foot, final motion?) => (
      lifted: true,
      moving: false,
      shown: motion.shown,
      tracking: motion.tracking,
    ),
    (_PresenceKind.item, final motion?) => motion,
  };

  @override
  void initState() {
    super.initState();
    _live.add(this);
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (!TickerMode.valuesOf(context).enabled) {
      _finishMotion();
    }
    final route = switch (ModalRoute.of(context)) {
      final CardRouteMixin<Object?> route => route,
      _ => null,
    };
    if (identical(route, _route) && _target != null) {
      return;
    }
    _motion?.removeListener(_handleMotion);
    _covering?.removeListener(_handleMotion);
    _route = route;
    _routeMotion = route == null
        ? null
        : Listenable.merge([
            for (final carrier in routesCarrying(context)) ...[
              carrier.animation,
              carrier.secondaryAnimation,
            ],
          ]);
    _motion = route?.barItems?..addListener(_handleMotion);
    if (widget._kind == _PresenceKind.held) {
      _covering = route?.secondaryAnimation?..addListener(_handleMotion);
    }
    if (_target == null) {
      final now = _now;
      _target = now.shown && !now.lifted ? 1 : 0;
      _presence.value = _target!;
    }
    _handleMotion();
  }

  @override
  void didUpdateWidget(BarItemPresence oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (_rest != null) {
      _scheduleRemeasure();
    }
  }

  @override
  void dispose() {
    _live.remove(this);
    _motion?.removeListener(_handleMotion);
    _covering?.removeListener(_handleMotion);
    _filled.dispose();
    _presence.dispose();
    _swap.dispose();
    _pulse.dispose();
    super.dispose();
  }

  void _finishMotion() {
    if (_presence.isAnimating) {
      _presence.value = _target!;
    }
    if (_swap.isAnimating || _pulse.isAnimating) {
      _endSwap();
    }
    _updateLift();
  }

  void _handleMotion() {
    final now = _now;
    _filled.value = !now.lifted || now.shown || _motion?.value.tracking != null;
    if (now.tracking case final tracking?) {
      _tracking = true;
      _presence.value = tracking;
      _updateLift();
      return;
    }
    final target = now.shown ? 1.0 : 0.0;
    if (_tracking || target != _target) {
      _tracking = false;
      _target = target;
      _settle(target);
    }
    _updateLift();
  }

  void _handlePresenceStatus(AnimationStatus _) => _updateLift();

  void _handleSwapStatus(AnimationStatus _) {
    if (!_swap.isAnimating && _swapped != null) {
      setState(() => _swapped = null);
    }
    _updateLift();
  }

  void _settle(double target) {
    if (widget._kind == _PresenceKind.held) {
      _presence.value = target;
      return;
    }
    final moving = _presence.isAnimating;
    final from = _presence.value;
    if (!moving && from == target) {
      return;
    }
    _presence.animateWith(
      SpringSimulation(
        widget._kind == _PresenceKind.item ? _presenceSpring : _titleSpring,
        from,
        target,
        moving ? _presence.velocity : 0,
        snapToEnd: true,
      ),
    );
    _schedulePairing();
  }

  static void _schedulePairing() {
    if (_pairingScheduled) {
      return;
    }
    _pairingScheduled = true;
    SchedulerBinding.instance.addPostFrameCallback((_) {
      _pairingScheduled = false;
      for (final arriving in _live.where((item) => item._arriving).toList()) {
        for (final leaving in _live) {
          if (arriving._sharesSlotWith(leaving)) {
            arriving._takeOver(leaving);
            break;
          }
        }
      }
    });
  }

  bool get _arriving =>
      mounted &&
      _materializes &&
      _target == 1 &&
      _presence.value <= 0.1 &&
      _swapped == null;

  bool get _leaving =>
      mounted && _materializes && _target == 0 && _presence.value >= 0.9;

  bool _sharesSlotWith(_BarItemPresenceState other) {
    final route = _route;
    final otherRoute = other._route;
    if (!other._leaving ||
        route == null ||
        otherRoute == null ||
        identical(route, otherRoute) ||
        !identical(route.navigator, otherRoute.navigator)) {
      return false;
    }
    final rest = _restIn(null);
    final otherRest = other._restIn(null);
    return rest != null &&
        otherRest != null &&
        (rest.topLeft - otherRest.topLeft).distance < 0.5 &&
        (rest.bottomRight - otherRest.bottomRight).distance < 0.5;
  }

  void _takeOver(_BarItemPresenceState leaving) {
    final glyph = _glyph();
    final leavingGlyph = leaving._glyph();
    if (glyph == null || leavingGlyph == null) {
      return;
    }
    final swapped = leaving._swap.isAnimating ? leaving._swap.value : null;
    final pulsed = leaving._pulse.isAnimating ? leaving._pulse.value : null;
    leaving._handOver();
    if (!_sameGlyph(glyph, leavingGlyph)) {
      final from = swapped == null ? 0.0 : 1 - swapped;
      _swap.animateWith(
        SpringSimulation(_presenceSpring, from, 1, 0, snapToEnd: true),
      );
      _pulse.forward(from: pulsed ?? 0);
      setState(() => _swapped = leavingGlyph);
    }
    _presence.value = 1;
    _updateLift();
  }

  void _handOver() {
    _endSwap();
    _presence.value = 0;
    _updateLift();
  }

  void _endSwap() {
    _swap.value = 1;
    _pulse.reset();
    if (_swapped != null) {
      setState(() => _swapped = null);
    }
  }

  Widget? _glyph() {
    final found = <Widget>[];
    void visit(Element element) {
      if (element.widget case BarItemGlyph(:final child)) {
        found.add(child);
      } else {
        element.visitChildren(visit);
      }
    }

    (_itemKey.currentContext as Element?)?.visitChildren(visit);
    return found.length == 1 ? found.single : null;
  }

  RenderObject? get _overlayBox => Overlay.maybeOf(
    context,
    rootOverlay: _overRoutes,
  )?.context.findRenderObject();

  bool get _lifts =>
      _now.lifted ||
      _now.moving ||
      _presence.isAnimating ||
      _swap.isAnimating ||
      _pulse.isAnimating ||
      _tracking;

  void _updateLift() {
    if (!mounted) {
      return;
    }
    final lifts = _lifts;
    if (lifts == (_rest != null)) {
      return;
    }
    if (SchedulerBinding.instance.schedulerPhase ==
        SchedulerPhase.persistentCallbacks) {
      if (!_liftScheduled) {
        _liftScheduled = true;
        SchedulerBinding.instance.addPostFrameCallback((_) {
          _liftScheduled = false;
          _updateLift();
        });
      }
      return;
    }
    if (lifts) {
      _lift();
    } else {
      _setRest(null);
    }
  }

  Rect? _restIn(RenderObject? ancestor) => _placeIn(ancestor)?.rect;

  _Placement? _placeIn(RenderObject? ancestor) {
    final box = context.findRenderObject() as RenderBox?;
    if (box == null || !box.hasSize || !box.attached) {
      return null;
    }
    final rest = MatrixUtils.transformRect(
      measureAtRest(() => box.getTransformTo(ancestor)),
      Offset.zero & box.size,
    );
    if (!rest.isFinite || rest.isEmpty) {
      return null;
    }
    return (rect: rest, scale: rest.width / box.size.width);
  }

  void _lift() {
    final overRoutes = !(_route?.secondaryAnimation?.isDismissed ?? true);
    final rest = _restIn(
      Overlay.of(context, rootOverlay: overRoutes).context.findRenderObject(),
    );
    if (rest == null) {
      return;
    }
    _overRoutes = overRoutes;
    final shownInSlot = switch (_itemKey.currentContext
        ?.findRenderObject()
        ?.parent) {
      final _RenderPresence presence => presence.painted,
      _ => true,
    };
    _setRest(rest);
    if (shownInSlot) {
      _route?.retakeSnapshot();
    }
  }

  void _setRest(Rect? rest) {
    setState(() {
      _rest = rest;
      _slotSize = rest == null
          ? null
          : (context.findRenderObject()! as RenderBox).size;
    });
    if (rest == null) {
      _overlay.hide();
    } else {
      _overlay.show();
    }
  }

  void _handleLiftedSize(Size size) {
    if (size == _slotSize) {
      return;
    }
    _slotSize = size;
    SchedulerBinding.instance.addPostFrameCallback((_) {
      if (mounted && _rest != null) {
        setState(() {});
        _scheduleRemeasure();
      }
    });
  }

  void _scheduleRemeasure() {
    if (_remeasureScheduled) {
      return;
    }
    _remeasureScheduled = true;
    SchedulerBinding.instance.addPostFrameCallback((_) {
      _remeasureScheduled = false;
      if (!mounted || _rest == null) {
        return;
      }
      final rest = _restIn(_overlayBox);
      if (rest != null && rest != _rest) {
        setState(() => _rest = rest);
      }
    });
  }

  Widget _present(Widget child) {
    final presence = _presence.view;
    return _PresenceScope(
      presence: presence,
      swap: _swap.view,
      swapped: _swapped,
      filled: _filled,
      child: _Presence(
        presence: presence,
        pulse: _pulse.view,
        scales: widget._kind == _PresenceKind.item,
        child: child,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final item = KeyedSubtree(
      key: _itemKey,
      child: widget._kind == _PresenceKind.held
          ? widget.child
          : LiquidGlassGroup(shared: _barItemGlass, child: widget.child),
    );
    final rest = _rest;
    return OverlayPortal(
      controller: _overlay,
      overlayLocation: _overRoutes
          ? OverlayChildLocation.rootOverlay
          : OverlayChildLocation.nearestOverlay,
      overlayChildBuilder: (context) {
        final lifted = Positioned.fill(
          child: _LiftedItem(
            rest: _slotSize ?? Size.zero,
            locate: () => _placeIn(_overlayBox),
            follow: _routeMotion,
            slot: _slotConstraints,
            onSize: _handleLiftedSize,
            child: RepaintBoundary(
              child: ListenableBuilder(
                listenable: _motion ?? const AlwaysStoppedAnimation(0),
                builder: (_, child) => IgnorePointer(
                  ignoring: !_now.shown || !(_route?.isCurrent ?? true),
                  child: child,
                ),
                child: _present(item),
              ),
            ),
          ),
        );
        return _overRoutes ? Overlay.wrap(child: lifted) : lifted;
      },
      child: _SlotProbe(
        onLayout: (constraints) => _slotConstraints = constraints,
        child: rest == null
            ? _present(item)
            : SizedBox.fromSize(size: _slotSize),
      ),
    );
  }
}

enum _PresenceKind { item, held, title, foot }
