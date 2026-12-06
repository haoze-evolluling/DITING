// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'dart:math' as math;

import 'package:flutter/gestures.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:diting_android/ui/press_sparkle.dart';

part 'card_surface_render.dart';

enum PressLook {
  ink,

  tint,
  none,
}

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

  final Animation<double> transition;

  final Animation<double> pressed;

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
