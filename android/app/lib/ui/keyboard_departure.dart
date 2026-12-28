// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:math' as math;

import 'package:diting_android/ui/focus.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/scheduler.dart';
import 'package:flutter/widgets.dart';

/// UIKit's presentation spring, mass 3 and stiffness 1000, which iOS 27 runs
/// critically damped for every move of a sheet.
const sheetSpringStiffness = 1000 / 3;

final _omega = math.sqrt(sheetSpringStiffness);

/// The keyboard leaves a sheet from the moment the focus leaves a text field
/// while it is up, before Android starts to lower the inset, until the inset
/// is down or rises again. Meanwhile the sheet heads for where it rests
/// without the keyboard, as iOS 27 does, and the keyboard covers what is still
/// behind it.
class KeyboardDeparture extends ChangeNotifier {
  KeyboardDeparture() {
    FocusManager.instance.addListener(_handleFocusChange);
  }

  bool _typing = _isTyping;
  double _keyboard = 0;
  double? _from;
  ValueGetter<double?>? _destination;

  static bool get _isTyping =>
      editableTextOf(FocusManager.instance.primaryFocus) != null;

  bool get isLeaving => _from != null;

  /// The height the sheet's pages end their transition at, as measured;
  /// null while they rest or before the page they end on is measured.
  double? get destination => _destination?.call();

  void track(ValueGetter<double?> destination) => _destination = destination;

  void untrack(ValueGetter<double?> destination) {
    if (_destination == destination) {
      _destination = null;
    }
  }

  void keyboardIs(double inset) {
    _keyboard = inset;
    final from = _from;
    if (from != null && (inset <= 0 || inset > from)) {
      _from = null;
    }
  }

  void _handleFocusChange() {
    final typing = _isTyping;
    if (typing == _typing) {
      return;
    }
    _typing = typing;
    final from = typing || _keyboard <= 0 ? null : _keyboard;
    if (from != _from) {
      _from = from;
      notifyListeners();
    }
  }

  static KeyboardDeparture? maybeOf(BuildContext context) => context
      .getInheritedWidgetOfExactType<KeyboardDepartureScope>()
      ?.departure;

  @override
  void dispose() {
    FocusManager.instance.removeListener(_handleFocusChange);
    super.dispose();
  }
}

/// Gives the pages under a sheet the [KeyboardDeparture] the sheet moves by.
class KeyboardDepartureScope extends InheritedWidget {
  const KeyboardDepartureScope({
    super.key,
    required this.departure,
    required super.child,
  });

  final KeyboardDeparture departure;

  @override
  bool updateShouldNotify(KeyboardDepartureScope oldWidget) =>
      departure != oldWidget.departure;
}

/// Carries one edge of a sheet from where it stood to a target along the
/// sheet spring, critically damped from rest, so it never turns back. A new
/// target starts the spring again from where the edge is.
class DepartureGlide {
  double? _from;
  double? _target;
  double _value = 0;
  Duration? _start;

  bool get isActive => _from != null;

  double get value => _value;

  void begin(double from) {
    _from = from;
    _value = from;
    _target = null;
    _start = null;
  }

  void end() {
    _from = null;
    _target = null;
    _start = null;
  }

  /// Where the edge stands this frame on its way to [target].
  double at(double target) {
    final now = SchedulerBinding.instance.currentSystemFrameTimeStamp;
    if (_target != null &&
        (target - _target!).abs() > precisionErrorTolerance) {
      _from = _value;
      _start = null;
    }
    _target = target;
    final start = _start ??= now;
    final time = (now - start).inMicroseconds / Duration.microsecondsPerSecond;
    final decay = (1 + _omega * time) * math.exp(-_omega * time);
    return _value = target + (_from! - target) * decay;
  }

  bool isAt(double target) => (_value - target).abs() < 0.5;
}
