// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.

part of 'snap_sheet.dart';

class _SheetModel extends ChangeNotifier {
  _SheetModel({required this.route, required TickerProvider vsync})
    : detents = route.detents,
      fitsContent = route.fitsContent {
    _ticker = vsync.createTicker(_tick);
    route.animation!.addListener(_syncLift);
  }

  final SnapSheetRoute<dynamic> route;
  final List<double> detents;
  final bool fitsContent;

  late final Ticker _ticker;
  Duration? _lastTick;
  bool _disposed = false;
  bool _openPending = false;

  final settling = ValueNotifier(false);
  final open = ValueNotifier(false);

  final lift = ValueNotifier(0.0);
  bool _liftFollows = false;

  double _available = 0;
  double _keyboard = 0;

  KeyboardDeparture? departure;
  bool _glideFramePending = false;

  double _fitHeight = double.infinity;
  double _filledRoom = 0;
  double? _measureRoom;
  double _contentRoom = 0;
  double _contentLimit = 0;
  double contentHeight = 0;
  _RenderSheetContent? _content;

  _Activity _current = const _Resting(0);

  _Activity get _activity => _current;

  set _activity(_Activity value) {
    _current = value;
    route.coverMoves = switch (value) {
      _Settling() => true,
      _Holding(:final dragged) => dragged,
      _Resting() || _Gliding() => false,
    };
  }

  bool get _departing =>
      _activity is _Gliding && (departure?.isLeaving ?? false);

  Animation<double> get _presentation => route.animation!;

  bool get _closing => _presentation.status == AnimationStatus.reverse;

  double get _peak => math.max(_available - stackedSheetPeek, 0.0);

  double get _top => _topFor(_keyboard);

  double _topFor(double keyboard) {
    final peak = _peak;
    final tallest = detents.last * _available;
    final room = clampDouble(peak - tallest, 0, _peakEase);
    return peak - _rounded(peak - tallest - keyboard, room);
  }

  List<double> get _stops => _stopsFor(_fitHeight);

  List<double> _stopsFor(double fit) {
    final shortest = detents.first * _available;
    final top = _top;
    return [
      for (final fraction in detents)
        math.max(
              _stopFor(fraction * _available, shortest, top, fit),
              _keyboard,
            ) -
            _keyboard,
    ];
  }

  double _stopFor(double detent, double shortest, double top, double fit) {
    final rest = clampDouble(fit, shortest, detent);
    final blank = rest - math.min(fit, rest);
    return math.min(top, rest + _rounded(_keyboard - blank, blank / 2));
  }

  double get minHeight => _stops.first;

  double get maxHeight => _stops.last;

  double get height => _heightIn(_stops);

  double _heightIn(List<double> stops) => switch (_activity) {
    _Resting(:final stop) => stops[stop],
    _Holding(:final height, :final overshoot, :final outside) =>
      clampDouble(
            height,
            math.min(stops.first, outside ?? stops.first),
            math.max(stops.last, outside ?? stops.last),
          ) +
          _rubberBand(overshoot, _stretchExtent(stops.last)),
    _Settling(:final stop, :final offset) => stops[stop] + offset,
    _Gliding(:final glide) => glide.value - _keyboard,
  };

  static double? _outside(double height, List<double> stops) =>
      height > stops.last + precisionErrorTolerance ||
          height < stops.first - precisionErrorTolerance
      ? height
      : null;

  double _stretchExtent(double tallest) =>
      clampDouble(_peak - _keyboard - tallest, 0, _rubberBandExtent);

  bool get isSettling => _activity is _Settling;

  bool get isOpen {
    final stops = _stops;
    final height = switch (_activity) {
      _Resting(:final stop) ||
      _Settling(:final stop) ||
      _Gliding(:final stop) => stops[stop],
      _Holding(:final height) => height,
    };
    return height >= stops.last - precisionErrorTolerance;
  }

  double beginLayout(double available, double keyboard) {
    _available = available;
    final leaving = (departure?..keyboardIs(keyboard))?.isLeaving ?? false;
    _keyboard = leaving && !_dragged ? 0 : keyboard;
    final stops = _stops;
    if (_activity case final _Gliding gliding) {
      _glideOn(gliding, stops, leaving: leaving);
    }
    final height = switch (_activity) {
      _Gliding(:final stop) => stops[stop],
      _ => _heightIn(stops),
    };
    final measured = switch (_activity) {
      _ when height >= stops.last - precisionErrorTolerance =>
        detents.length - 1,
      _Resting(:final stop) || _Gliding(:final stop) => stop,
      _ => null,
    };
    // While the keyboard leaves, the pages are measured within the room the
    // sheet ends with, without it, so the page they end on reports its full
    // height from the first frame.
    final above = leaving ? _topFor(0) : _top - _keyboard;
    _contentRoom = measured == null || !fitsContent
        ? math.max(height, stops.first)
        : math.max(math.min(detents[measured] * available, above), height);
    if (!fitsContent ||
        !_isShortOfLimit ||
        (leaving && _contentRoom > _contentLimit)) {
      _contentLimit = _contentRoom;
    }
    return _contentLimit;
  }

  bool get _isShortOfLimit =>
      contentHeight <
      math.min(_contentRoom, _contentLimit) - precisionErrorTolerance;

  bool releaseLimit() {
    if (_contentLimit == _contentRoom || _isShortOfLimit) {
      return false;
    }
    _contentLimit = _contentRoom;
    return true;
  }

  bool fitContent() {
    final limit = _contentLimit;
    final fills = contentHeight >= limit - precisionErrorTolerance;
    final fit = !fills
        ? contentHeight
        : _fitHeight >= limit - precisionErrorTolerance
        ? _fitHeight
        : double.infinity;
    return _refit(fit);
  }

  double get _tallestRoom =>
      math.min(detents.last * _available, _top - _keyboard);

  void _measureBeforeMoving() {
    final room = _tallestRoom;
    if (!fitsContent ||
        _fitHeight.isFinite ||
        _contentLimit >= room - precisionErrorTolerance ||
        _filledRoom >= room - precisionErrorTolerance) {
      return;
    }
    _measureRoom = room;
  }

  void _measured(double natural, double room) {
    final fills = natural >= room - precisionErrorTolerance;
    _refit(fills ? double.infinity : natural);
    if (fills) {
      _filledRoom = room;
    }
  }

  bool _refit(double fit) {
    if (fit == _fitHeight) {
      return false;
    }
    _filledRoom = 0;
    final shown = height;
    _fitHeight = fit;
    _keepSettlingFrom(shown);
    return true;
  }

  void _keepSettlingFrom(double shown) {
    final activity = _activity;
    if (activity is! _Settling) {
      return;
    }
    final offset = shown - _stops[activity.stop];
    final launch = _launch(-offset, activity.velocity, overshoots: true);
    _activity = _Settling(activity.stop, offset, launch.velocity, launch.ratio);
  }

  bool get _dragged => switch (_activity) {
    _Holding(:final dragged) => dragged,
    _ => false,
  };

  void _departed() {
    _glideIfLeaving();
    _changed();
  }

  /// From the focus change that sends the keyboard away, the sheet runs to
  /// where it rests without it from where it stands, instead of standing on
  /// the inset. A drag that holds the sheet keeps it, on the inset, until its
  /// release decides where the sheet and its route go.
  void _glideIfLeaving() {
    final activity = _activity;
    if (!(departure?.isLeaving ?? false) || activity is _Gliding || _dragged) {
      return;
    }
    final stops = _stops;
    final height = _heightIn(stops);
    final stop = switch (activity) {
      _Resting(:final stop) || _Settling(:final stop) => stop,
      _ => _nearest(stops, height),
    };
    _stopTicker();
    _activity = _Gliding(stop, height + _keyboard);
  }

  static int _nearest(List<double> stops, double height) {
    var nearest = 0;
    for (final (index, stop) in stops.indexed) {
      if ((stop - height).abs() < (stops[nearest] - height).abs()) {
        nearest = index;
      }
    }
    return nearest;
  }

  /// Heads for the detent's rest once the pages' transition ends; it rests
  /// there once the keyboard is down and the pages have stopped.
  void _glideOn(_Gliding gliding, List<double> stops, {required bool leaving}) {
    final end = fitsContent ? departure?.destination : null;
    final rest = end == null
        ? stops[gliding.stop]
        : _stopsFor(end)[gliding.stop];
    final target = math.max(rest, stops.first) + _keyboard;
    final glide = gliding.glide..at(target);
    if (!glide.isAt(target)) {
      _glideFrame();
    } else if (!leaving && end == null) {
      _activity = _Resting(gliding.stop);
    }
  }

  void _glideFrame() {
    if (_glideFramePending) {
      return;
    }
    _glideFramePending = true;
    SchedulerBinding.instance.scheduleFrameCallback((_) {
      _glideFramePending = false;
      if (!_disposed && _activity is _Gliding) {
        notifyListeners();
      }
    });
  }

  void endLayout() {
    _syncLift();
    _syncOpen();
  }

  void _syncLift() {
    if (_closing) {
      return;
    }
    lift.value = _liftFollows
        ? (1 - _presentation.value) * (minHeight + _keyboard)
        : 0;
  }

  void _syncOpen() {
    if (SchedulerBinding.instance.schedulerPhase !=
        SchedulerPhase.persistentCallbacks) {
      open.value = isOpen;
      return;
    }
    if (_openPending || open.value == isOpen) {
      return;
    }
    _openPending = true;
    SchedulerBinding.instance.addPostFrameCallback((_) {
      _openPending = false;
      if (!_disposed) {
        open.value = isOpen;
      }
    });
  }

  void _changed() {
    notifyListeners();
    _syncOpen();
  }

  /// Returns whether the sheet was taken: while the keyboard leaves, iOS 27
  /// moves a sheet with the keyboard, not the finger, so nothing takes it. A
  /// run to rest is taken where it stands, past the detents too.
  bool _hold({required bool dragged}) {
    final activity = _activity;
    if (_departing) {
      return false;
    }
    if (activity is _Holding && activity.dragged == dragged) {
      return true;
    }
    final stops = _stops;
    final height = _heightIn(stops);
    _stopTicker();
    _activity = activity is _Gliding
        ? _Holding(height, dragged: dragged, outside: _outside(height, stops))
        : _Holding(
            math.min(height, stops.last),
            dragged: dragged,
            overshoot: _overshootOf(
              height - stops.last,
              _stretchExtent(stops.last),
            ),
          );
    if (dragged) {
      _measureBeforeMoving();
    }
    return true;
  }

  /// A drag the content takes stops the sheet's run to rest, so the content
  /// follows the finger.
  void take() {
    if (_activity is _Gliding) {
      _hold(dragged: true);
    }
  }

  double dragBy(double delta, {bool stretches = false}) {
    // A drag the pop caught mid-gesture would hold the route from leaving.
    if (_closing) {
      return delta;
    }
    final prevActivity = _activity;
    if (!_hold(dragged: true)) {
      return delta;
    }
    final held = _activity as _Holding;
    final stops = _stops;
    final outside = held.outside;
    final shortest = math.min(stops.first, outside ?? stops.first);
    final tallest = math.max(stops.last, outside ?? stops.last);
    final prevHeight = held.height;
    final prevOvershoot = held.overshoot;
    held.height = clampDouble(held.height, shortest, tallest);
    final extent = stops.first + _keyboard;
    var rest = delta;
    if (rest < 0) {
      final relax = math.max(rest, -held.overshoot);
      held.overshoot += relax;
      rest -= relax;
      final shrink = math.max(rest, math.min(shortest - held.height, 0.0));
      held.height += shrink;
      rest -= shrink;
      if (rest < 0 && extent > 0) {
        _liftFollows = true;
        route._drag(math.max(_presentation.value + rest / extent, 0));
        rest = 0;
      }
    } else if (rest > 0) {
      final shown = _presentation.value;
      if (shown < 1 && extent > 0) {
        final restored = math.min(rest / extent, 1 - shown);
        route._drag(shown + restored);
        rest -= restored * extent;
      }
      final grow = math.min(rest, math.max(tallest - held.height, 0.0));
      held.height += grow;
      rest -= grow;
      if (stretches && _stretchExtent(stops.last) > 0) {
        held.overshoot += rest;
        rest = 0;
      }
    }
    if (outside != null) {
      held.outside = _outside(held.height, stops);
    }
    if (!identical(_activity, prevActivity) ||
        held.height != prevHeight ||
        held.overshoot != prevOvershoot) {
      _changed();
    }
    return delta - rest;
  }

  void dragEnd(double velocity) {
    _dragEnd(velocity);
    _glideIfLeaving();
  }

  void _dragEnd(double velocity) {
    final activity = _activity;
    if (activity is! _Holding || !activity.dragged) {
      return;
    }
    if (_closing) {
      _hold(dragged: false);
      return;
    }
    final stops = _stops;
    final shown = _presentation.value;
    final extent = stops.first + _keyboard;
    final position = shown < 1 ? extent * shown : _keyboard + _heightIn(stops);
    final projected = position + velocity * _projectionTime;
    var target = -1;
    var distance = projected.abs();
    for (final (index, stop) in stops.indexed) {
      final away = (stop + _keyboard - projected).abs();
      if (away < distance) {
        distance = away;
        target = index;
      }
    }
    if (target < 0) {
      _closeAt(velocity, extent);
    } else if (shown < 1) {
      _rest(0);
      route._restore(extent > 0 ? velocity / extent : 0);
    } else {
      _settleTo(target, velocity);
    }
  }

  void _closeAt(double velocity, double extent) {
    if (_presentation.value >= 1 &&
        height > minHeight + precisionErrorTolerance) {
      _settleTo(0, 0);
    } else {
      _rest(0);
    }
    route._close(extent > 0 ? velocity / extent : 0);
  }

  void settleTowards(double direction) {
    if (_departing) {
      return;
    }
    final stops = _stops;
    final height = _heightIn(stops);
    var target = 0;
    if (direction > 0) {
      target = stops.indexWhere(
        (stop) => stop > height + precisionErrorTolerance,
      );
      if (target < 0) {
        target = stops.length - 1;
      }
    } else if (direction < 0) {
      target = math.max(
        stops.lastIndexWhere((stop) => stop < height - precisionErrorTolerance),
        0,
      );
    }
    final current = switch (_activity) {
      _Resting(:final stop) ||
      _Settling(:final stop) ||
      _Gliding(:final stop) => stop,
      _Holding() => null,
    };
    if (current != null && stops[current] == stops[target]) {
      return;
    }
    _settleTo(target, 0);
  }

  void _settleTo(int stop, double velocity) {
    final stops = _stops;
    final offset = _heightIn(stops) - stops[stop];
    if (offset.abs() < _settleTolerance.distance &&
        velocity.abs() < _settleTolerance.velocity) {
      _rest(stop);
      return;
    }
    final launch = _launch(-offset, velocity, overshoots: true);
    _activity = _Settling(stop, offset, launch.velocity, launch.ratio);
    _measureBeforeMoving();
    settling.value = true;
    if (!_ticker.isActive) {
      _lastTick = SchedulerBinding.instance.currentSystemFrameTimeStamp;
      _ticker.start();
    }
    _changed();
  }

  void _tick(Duration _) {
    final activity = _activity;
    if (activity is! _Settling) {
      _stopTicker();
      return;
    }
    final now = SchedulerBinding.instance.currentSystemFrameTimeStamp;
    final time =
        (now - (_lastTick ?? now)).inMicroseconds /
        Duration.microsecondsPerSecond;
    _lastTick = now;
    final spring = _SheetSpring(
      from: activity.offset,
      to: 0,
      velocity: activity.velocity,
      ratio: activity.ratio,
      tolerance: _settleTolerance,
    );
    if (spring.isDone(time)) {
      _rest(activity.stop);
      return;
    }
    activity
      ..offset = spring.x(time)
      ..velocity = spring.dx(time);
    _changed();
  }

  void _rest(int stop) {
    _stopTicker();
    _activity = _Resting(stop);
    _changed();
  }

  void _stopTicker() {
    if (_ticker.isActive) {
      _ticker.stop();
    }
    _lastTick = null;
    settling.value = false;
  }

  void stop() {
    if (_activity is _Settling) {
      _hold(dragged: false);
      _changed();
    }
  }

  @override
  void dispose() {
    _disposed = true;
    route.animation!.removeListener(_syncLift);
    _ticker.dispose();
    settling.dispose();
    open.dispose();
    lift.dispose();
    super.dispose();
  }
}
