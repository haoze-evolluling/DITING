// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'dart:math' as math;

import 'package:flutter/gestures.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:diting_android/ui/press_sparkle.dart';

part 'card_surface_render.dart';

/// How a surface shows that it is held down.
enum PressLook {
  /// Lays [CardSurface.inkColor] over the fill while held and, on Android,
  /// sends a sparkle out from where the press landed.
  ink,

  /// Tints the whole surface, as iOS 27 tints a held button.
  tint,
  none,
}

/// The fill, press highlight, focus ring and hit area of a card, laid out as a
/// button: no smaller than [minimum], centred in a [tapTarget] it may grow to.
class CardSurface extends SingleChildRenderObjectWidget {
  const CardSurface({
    super.key,
    required this.shape,
    required this.fill,
    required this.previousFill,
    required this.side,
    required this.previousSide,
    required this.transition,
    required this.pressed,
    this.hover = const Color(0x00000000),
    this.sparkles,
    this.inkColor = const Color(0x00000000),
    required this.look,
    required this.brightness,
    required this.padding,
    required this.minimum,
    required this.tapTarget,
    required this.interactive,
    required this.selected,
    this.childFills = false,
    this.clipsChild = false,
    this.onTap,
    this.onPointerDown,
    this.onPointerEnd,
    this.onHover,
    super.child,
  });

  final OutlinedBorder shape;
  final Color fill;
  final Color previousFill;
  final BorderSide side;
  final BorderSide previousSide;

  /// Runs from the previous fill and side to the current ones.
  final Animation<double> transition;

  /// How far the press highlight shows, from 0 to 1.
  final Animation<double> pressed;

  /// Laid over the fill while a pointer rests on an interactive surface.
  final Color hover;

  final PressSparkles? sparkles;
  final Color inkColor;
  final PressLook look;

  final Brightness brightness;
  final EdgeInsets padding;
  final BoxConstraints minimum;
  final Size tapTarget;
  final bool interactive;
  final bool selected;

  /// Lays the child out to fill the surface, for a background behind it.
  final bool childFills;
  final bool clipsChild;
  final VoidCallback? onTap;
  final ValueChanged<PointerDownEvent>? onPointerDown;
  final ValueChanged<PointerEvent>? onPointerEnd;
  final ValueChanged<bool>? onHover;

  @override
  RenderCardSurface createRenderObject(BuildContext context) =>
      RenderCardSurface(
          shape: shape,
          fill: fill,
          previousFill: previousFill,
          side: side,
          previousSide: previousSide,
          transition: transition,
          pressed: pressed,
          hover: hover,
          sparkles: sparkles,
          inkColor: inkColor,
          look: look,
          brightness: brightness,
          padding: padding,
          minimum: minimum,
          tapTarget: tapTarget,
          interactive: interactive,
          selected: selected,
          childFills: childFills,
          clipsChild: clipsChild,
          textDirection: Directionality.of(context),
        )
        ..onTap = onTap
        ..onPointerDown = onPointerDown
        ..onPointerEnd = onPointerEnd
        ..onHover = onHover;

  @override
  void updateRenderObject(
    BuildContext context,
    RenderCardSurface renderObject,
  ) {
    renderObject
      ..shape = shape
      ..fill = fill
      ..previousFill = previousFill
      ..side = side
      ..previousSide = previousSide
      ..transition = transition
      ..pressed = pressed
      ..hover = hover
      ..sparkles = sparkles
      ..inkColor = inkColor
      ..look = look
      ..brightness = brightness
      ..padding = padding
      ..minimum = minimum
      ..tapTarget = tapTarget
      ..interactive = interactive
      ..selected = selected
      ..childFills = childFills
      ..clipsChild = clipsChild
      ..textDirection = Directionality.of(context)
      ..onTap = onTap
      ..onPointerDown = onPointerDown
      ..onPointerEnd = onPointerEnd
      ..onHover = onHover;
  }
}
