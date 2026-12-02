// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/inherited.dart';
import 'package:diting_android/ui/liquid_glass.dart';
import 'package:diting_android/ui/navigation_dock.dart';
import 'package:diting_android/ui/navigator.dart';
import 'package:diting_android/ui/page_transition.dart';
import 'package:diting_android/ui/shape.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/physics.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/scheduler.dart';
import 'package:material_ui/material_ui.dart';

part 'foot_bar_a.dart';

/// The spring SwiftUI uses to move a page's foot bar in and out of a push.
final _footSpring = SpringDescription.withDurationAndBounce(
  duration: const Duration(milliseconds: 330),
);

/// Floats [bar] over the foot of [body] as a sheet's docked search floats,
/// in the dock's fill and shadow or its glass, and lets [body] scroll clear
/// of it.
class FloatingFootBar extends StatelessWidget {
  const FloatingFootBar({super.key, required this.bar, required this.body});

  final Widget bar;
  final Widget body;

  static const _margin = BottomInsetScope.dockedSearchMargin;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final level = SurfaceLevel.floatingOf(colorScheme);
    final content = SurfaceScope(
      level: level,
      child: ConstrainedBox(
        constraints: const BoxConstraints(
          minHeight: BottomInsetScope.dockedSearchHeight,
        ),
        child: bar,
      ),
    );
    return Stack(
      fit: StackFit.expand,
      children: [
        BottomInsetScope(
          inset:
              BottomInsetScope.of(context) + BottomInsetScope.dockedSearchInset,
          child: body,
        ),
        Align(
          alignment: Alignment.bottomCenter,
          child: _FootBarPresence(
            child: Padding(
              padding: EdgeInsets.fromLTRB(
                _margin,
                0,
                _margin,
                _margin + context.bottomInset,
              ),
              child: LiquidGlassScope.of(context)
                  ? LiquidGlass(
                      style: LiquidGlassStyle.pill(colorScheme),
                      child: content,
                    )
                  : DecoratedBox(
                      decoration: ShapeDecoration(
                        color: level.colorOf(colorScheme),
                        shape: AppShape.all(AppCorner.full),
                        shadows: dockShadows(colorScheme),
                      ),
                      child: content,
                    ),
            ),
          ),
        ),
      ],
    );
  }
}

/// Lifts foot glass above a page while the page moves, as iOS's tab bar rides
/// a push but rests out of a zoom, and springs it in and out with the page.
class _FootBarPresence extends StatefulWidget {
  const _FootBarPresence({required this.child});

  final Widget child;

  @override
  State<_FootBarPresence> createState() => _FootBarPresenceState();
}

class _FootBarPresenceState extends State<_FootBarPresence>
    with TickerProviderStateMixin {
  final _overlay = OverlayPortalController();
  final _itemKey = GlobalKey();
  late final _presence = AnimationController.unbounded(vsync: this);
  CardRouteMixin<Object?>? _route;
  ValueListenable<BarItemsMotion>? _motion;
  Listenable? _routeMotion;
  double? _target;
  Rect? _rest;
  Size? _slotSize;
  BoxConstraints? _slotConstraints;
  var _overRoutes = false;
  var _liftScheduled = false;
  var _remeasureScheduled = false;
  var _tracking = false;

  /// A foot bar rests until its page rises, then follows that page's bar
  /// motion: shown at rest, tracking a drag, and fading with a zoom.
  BarItemsMotion get _now {
    final motion = _motion?.value;
    if (motion == null || !motion.lifted) {
      return (lifted: false, moving: false, shown: true, tracking: null);
    }
    return (
      lifted: true,
      moving: false,
      shown: motion.shown,
      tracking: motion.tracking,
    );
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    // A page that goes off stage freezes a fade where nothing shows it.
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
    _route = route;
    // A sheet carrying the page moves it too, as when it closes mid-push.
    _routeMotion = route == null
        ? null
        : Listenable.merge([
            for (final carrier in routesCarrying(context)) ...[
              carrier.animation,
              carrier.secondaryAnimation,
            ],
          ]);
    _motion = route?.barItems?..addListener(_handleMotion);
    if (_target == null) {
      final now = _now;
      _target = now.shown && !now.lifted ? 1 : 0;
      _presence.value = _target!;
    }
    _handleMotion();
  }

  @override
  void dispose() {
    _motion?.removeListener(_handleMotion);
    _presence.dispose();
    super.dispose();
  }

  void _finishMotion() {
    if (_presence.isAnimating) {
      _presence.value = _target!;
    }
    _updateLift();
  }

  void _handleMotion() {
    final now = _now;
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

  void _settle(double target) {
    final moving = _presence.isAnimating;
    final from = _presence.value;
    if (!moving && from == target) {
      return;
    }
    _presence.animateWith(
      SpringSimulation(
        _footSpring,
        from,
        target,
        moving ? _presence.velocity : 0,
        snapToEnd: true,
      ),
    );
  }

  bool get _lifts =>
      _now.lifted || _now.moving || _presence.isAnimating || _tracking;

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

  /// Where the item rests, in [ancestor]'s coordinates or the screen's; a page
  /// kept alive off screen, as a tab's is, has its transform zeroed.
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
    _setRest(rest);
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

  /// Content that changes size while lifted resizes the slot it left, which
  /// moves where it rests a frame later.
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

  RenderObject? get _overlayBox => Overlay.maybeOf(
    context,
    rootOverlay: _overRoutes,
  )?.context.findRenderObject();

  Widget _present(Widget child) =>
      LiquidGlassFade(opacity: _presence.view, child: child);

  @override
  Widget build(BuildContext context) {
    final item = KeyedSubtree(key: _itemKey, child: widget.child);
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
