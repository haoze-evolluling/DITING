// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:math' as math;
import 'dart:ui' show lerpDouble;

import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/haptic_feedback.dart';
import 'package:diting_android/ui/page_background.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:diting_android/ui/typography.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter/physics.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/scheduler.dart';
import 'package:material_color_utilities/material_color_utilities.dart'
    show Hct;
import 'package:material_ui/material_ui.dart';

import 'bar_item_presence.dart';
import 'liquid_glass.dart';
import 'tooltip.dart';
part 'navigation_dock_core.dart';
part 'navigation_dock_press.dart';
part 'navigation_dock_bar.dart';
part 'navigation_dock_lens.dart';
part 'navigation_dock_lens_paint.dart';
part 'navigation_dock_pointer.dart';

const double _barHeight = 62;
const double _barPadding = 4;

const _dockShape = StadiumBorder();
const double _edgeMargin = 21;
const double _shadowRoom = 8;

const double dockContentGap = 16;
const double _hitSlop = 8;
const double _maxItemExtent = 86;
const double _minCell = 54;
const double _titleRoom = 12;
// UIKit overlaps crowded destinations by 20, which reads as cramped under an
// English bar 375 wide; the uncrowded overlap keeps them apart.
const double _crowdedOverlap = 8.25;
const double _minFourLens = 94;
const _fullWidthCount = 5;
// The widest iPhone: five destinations fill its row, and a wider window
// centers a bar as wide as that row.
const double _widestPhone = 440;
const double _iconSize = 28;
const double _labelGap = 2;
const double _labelInset = 2;
const double _pressGrowth = 1 / 8;
const double _maxPressGrowth = 16;
const double _lensGrowth = 8;
const double _lensMagnify = 0.16;
const double _liftSnap = 0.975;
const double _liftRelease = 0.04;
const double _hoverMagnet = 0.2;
const double _hoverParallax = 0.5;
const double _hoverAlpha = 0.08;
const double _hoverSwell = 0.4;
const double _jellySpeed = 3;
const double _jellyStretch = 0.2;
const double _jellyBrake = 25;
const double _jellySquash = 0.15;
const double _jellyAspect = 1.4;
const double _jellyRest = 3e-3;
const double _glowReach = 28;
const double _glowGrowth = 3;
const double _glowPeak = 0.06;
const double _glowWash = 0.7;
const double _overdrag = 0.35;
const double _pullLimit = 7 / 32;
const double _pullStretch = 0.5;
const _flingProjection = Duration(milliseconds: 100);
final _trackSpring = SpringDescription.withDurationAndBounce(
  duration: const Duration(milliseconds: 120),
);
final _pressSpring = SpringDescription.withDampingRatio(
  mass: 1,
  stiffness: 311,
  ratio: 0.593,
);
final _followSpring = SpringDescription.withDampingRatio(
  mass: 1,
  stiffness: 1024,
  ratio: 0.9,
);
final _liftSpring = SpringDescription.withDurationAndBounce(
  duration: const Duration(milliseconds: 250),
);
final _travelSpring = SpringDescription.withDurationAndBounce(
  duration: const Duration(milliseconds: 400),
  bounce: 0.15,
);
final _jellySpring = SpringDescription.withDampingRatio(
  mass: 1,
  stiffness: 100,
  ratio: 0.4,
);
final _settleSpring = SpringDescription.withDurationAndBounce(
  duration: const Duration(milliseconds: 500),
  bounce: 0.32,
);
final _hoverSpring = SpringDescription.withDurationAndBounce(
  duration: const Duration(milliseconds: 260),
  bounce: 0.18,
);
final _fadeSpring = SpringDescription.withDurationAndBounce(
  duration: const Duration(milliseconds: 200),
);
final _glowInSpring = SpringDescription.withDurationAndBounce(
  duration: const Duration(milliseconds: 100),
);
final _glowOutSpring = SpringDescription.withDurationAndBounce(
  duration: const Duration(milliseconds: 500),
);

double _rubberBand(double overshoot, double limit) {
  final pull = 1 - 1 / (overshoot.abs() * 0.55 / limit + 1);
  return limit * pull * overshoot.sign;
}

double _saturate(double value) => 1 - 2 / (math.exp(2 * value) + 1);

/// Where the destinations rest along the bar: each takes a cell, the cells
/// tiling the bar between [inset]s, and its lens rests centered on its cell.
@immutable
class _DockLayout {
  _DockLayout({required this.inset, required this.cells, required this.lenses})
    : centers = _centersOf(inset, cells);

  factory _DockLayout.even(double span, int count, double lens) {
    if (count <= 1) {
      return _DockLayout(
        inset: _barPadding,
        cells: [if (count == 1) math.max(span - _barPadding * 2, 0)],
        lenses: [if (count == 1) span],
      );
    }
    final overlap = (lens * count - span) / (count - 1);
    return _DockLayout(
      inset: overlap / 2,
      cells: List.filled(count, math.max(lens - overlap, 0)),
      lenses: List.filled(count, lens),
    );
  }

  /// Cells in proportion to [rooms] when they all fit, or each the same
  /// amount short of its room when they do not; lenses overlap by [overlap].
  factory _DockLayout.titled(double span, List<double> rooms, double overlap) {
    final room = math.max(span - overlap, 0.0);
    final total = rooms.fold(0.0, (sum, room) => sum + room);
    final cells = total <= room
        ? [for (final want in rooms) want * room / total]
        : _squeeze(rooms, room);
    return _DockLayout(
      inset: overlap / 2,
      cells: cells,
      lenses: [for (final cell in cells) cell + overlap],
    );
  }

  final double inset;
  final List<double> cells;
  final List<double> lenses;
  final List<double> centers;

  /// Takes the same amount off every room to fit [room], as UIKit does,
  /// though never so much that a cell could not hold its glyph.
  static List<double> _squeeze(List<double> rooms, double room) {
    final floor = math.min(room / rooms.length, _iconSize + _labelInset * 2);
    final wide = rooms.toList()..sort((a, b) => b.compareTo(a));
    var cut = 0.0;
    var taken = 0.0;
    for (var count = 1; count <= wide.length; count++) {
      taken += wide[count - 1];
      cut = (taken - (room - (wide.length - count) * floor)) / count;
      if (count == wide.length || wide[count] - cut <= floor) {
        break;
      }
    }
    return [for (final want in rooms) math.max(want - cut, floor)];
  }

  static List<double> _centersOf(double inset, List<double> cells) {
    final centers = <double>[];
    var start = inset;
    for (final cell in cells) {
      centers.add(start + cell / 2);
      start += cell;
    }
    return centers;
  }

  int get _last => cells.length - 1;

  double cellStart(int index) => centers[index] - cells[index] / 2;

  /// The span between the centers either side of [position], or of the
  /// nearest pair past either end.
  double pitchAt(double position) {
    if (_last < 1) {
      return cells.isEmpty ? 1 : cells.first;
    }
    final index = position.floor().clamp(0, _last - 1);
    return centers[index + 1] - centers[index];
  }

  double centerAt(double position) {
    if (cells.isEmpty) {
      return 0;
    }
    if (_last < 1) {
      return centers.first + position * pitchAt(0);
    }
    final index = position.floor().clamp(0, _last - 1);
    return centers[index] + (position - index) * pitchAt(position);
  }

  double lensAt(double position) {
    if (cells.isEmpty) {
      return 0;
    }
    final clamped = position.clamp(0.0, _last.toDouble());
    final index = clamped.floor();
    if (index >= _last) {
      return lenses[_last];
    }
    return lerpDouble(lenses[index], lenses[index + 1], clamped - index)!;
  }

  /// The destination whose cell holds [dx], or the nearer end's past either.
  int indexAt(double dx) {
    var end = inset;
    for (var index = 0; index < _last; index++) {
      end += cells[index];
      if (dx < end) {
        return index;
      }
    }
    return math.max(_last, 0);
  }

  /// Where [dx] lies, in destinations: whole at their centers and in
  /// proportion between them.
  double positionOf(double dx) {
    if (cells.isEmpty) {
      return 0;
    }
    var index = 0;
    while (index < _last - 1 && dx > centers[index + 1]) {
      index++;
    }
    return index + (dx - centers[index]) / pitchAt(index.toDouble());
  }

  /// The lens's box when at [position], from the bar's inner start edge.
  Rect lensRect({
    required double position,
    required double stretch,
    required double height,
    required double lift,
  }) {
    final growth = _lensGrowth * 2 * lift;
    final width = (lensAt(position) + growth) * (1 + stretch);
    final lensHeight = (height + growth) * (1 - stretch * _jellyAspect);
    return Rect.fromLTWH(
      centerAt(position) - width / 2,
      (height - lensHeight) / 2,
      width,
      lensHeight,
    );
  }

  @override
  bool operator ==(Object other) =>
      other is _DockLayout &&
      other.inset == inset &&
      listEquals(other.cells, cells) &&
      listEquals(other.lenses, lenses);

  @override
  int get hashCode =>
      Object.hash(inset, Object.hashAll(cells), Object.hashAll(lenses));
}

typedef _Spread = ({
  double rest,
  double reach,
  double most,
  double loose,
  double slack,
});

/// How UIKit's floating tab bar (iOS 27) sets out five destinations: the lens
/// overlap while they rest evenly, how far a lens reaches past the widest
/// title, the most an even overlap may reach before the bar sets them out by
/// title instead, the overlap they then take, and the span they need past
/// their rooms to rest evenly at all. Fitted to its frames across 300-480 pt.
const _Spread _fiveSpread = (
  rest: 8.25,
  reach: 34,
  most: 20,
  loose: 22,
  slack: 78,
);

/// [_fiveSpread] for four destinations, which rest further apart while every
/// title is short.
_Spread _fourSpread({required bool shortTitles}) => (
  rest: shortTitles ? 40 / 3 : 28 / 3,
  reach: 40,
  most: 22,
  loose: 28,
  slack: 82,
);

/// Sets out destinations whose labels are [titles] wide across [span] as
/// iOS's tab bar does. Each wants a cell [_titleRoom] wider than its title
/// and at least [_minCell]. Until the span has room to spare, the cells take
/// the span in proportion to those, with their lenses overlapping by
/// [_crowdedOverlap]; past it, the lenses rest evenly, as wide as the widest
/// title needs, unless that would overlap them too far.
_DockLayout _dockLayout(double span, List<double> titles) {
  final count = titles.length;
  if (count <= 3) {
    return _DockLayout.even(
      span,
      count,
      (span + _barPadding * 2 * (count - 1)) / math.max(count, 1),
    );
  }
  final widest = titles.reduce(math.max);
  final rooms = [
    for (final title in titles) math.max(_minCell, title + _titleRoom),
  ];
  final shortTitles = widest + _titleRoom <= _minCell;
  final spread = count == 4
      ? _fourSpread(shortTitles: shortTitles)
      : _fiveSpread;
  final wanted = rooms.reduce((sum, room) => sum + room);
  if (span < wanted + spread.slack) {
    return _DockLayout.titled(span, rooms, _crowdedOverlap);
  }
  final lens = math.max(
    (span + spread.rest * (count - 1)) / count,
    widest + spread.reach,
  );
  if ((lens * count - span) / (count - 1) > spread.most) {
    return _DockLayout.titled(span, rooms, spread.loose);
  }
  return _DockLayout.even(
    span,
    count,
    count == 4 && shortTitles ? math.max(lens, _minFourLens) : lens,
  );
}
