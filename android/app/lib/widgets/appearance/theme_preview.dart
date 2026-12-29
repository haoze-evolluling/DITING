library;

import 'dart:async';

import 'package:diting_android/ui/ui.dart';
import 'package:flutter/scheduler.dart';
import 'package:material_ui/material_ui.dart';

const _demoSchemeCacheLimit = 64;
const _warmSchemeLimit = 8;

final _demoSchemes = <(Color, Brightness, bool), ColorScheme>{};

ColorScheme demoColorScheme({
  required Color seed,
  required Brightness brightness,
  bool pureBlack = false,
}) {
  final key = (seed, brightness, pureBlack);
  final cached = _demoSchemes.remove(key);
  if (cached != null) {
    _demoSchemes[key] = cached;
    return cached;
  }
  final scheme = seededColorScheme(
    seedColor: seed,
    brightness: brightness,
  ).toPureBlack(pureBlack);
  if (_demoSchemes.length >= _demoSchemeCacheLimit) {
    _demoSchemes.remove(_demoSchemes.keys.first);
  }
  _demoSchemes[key] = scheme;
  return scheme;
}

@visibleForTesting
int demoColorSchemeCacheSize() => _demoSchemes.length;

final _warmingSchemes = <(Color, Brightness, bool)>{};

void warmDemoSchemes({
  required Brightness brightness,
  required bool pureBlack,
  required Iterable<Color> seeds,
}) {
  var pending = _warmingSchemes.length;
  for (final seed in seeds) {
    if (pending >= _warmSchemeLimit) break;
    final key = (seed, brightness, pureBlack);
    if (_demoSchemes.containsKey(key) || !_warmingSchemes.add(key)) continue;
    pending++;
    unawaited(
      SchedulerBinding.instance.scheduleTask(() {
        _warmingSchemes.remove(key);
        demoColorScheme(seed: key.$1, brightness: key.$2, pureBlack: key.$3);
      }, Priority.idle),
    );
  }
}

({ColorScheme light, ColorScheme dark}) previewSchemes({
  required Color seed,
  required bool pureBlack,
}) => (
  light: demoColorScheme(seed: seed, brightness: Brightness.light),
  dark: demoColorScheme(
    seed: seed,
    brightness: Brightness.dark,
    pureBlack: pureBlack,
  ),
);
