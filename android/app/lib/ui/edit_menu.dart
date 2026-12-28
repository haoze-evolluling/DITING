// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'dart:math' as math;

import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/icons/icons.dart';
import 'package:diting_android/ui/l10n.dart';
import 'package:diting_android/ui/liquid_glass.dart';
import 'package:diting_android/ui/navigation_dock.dart' show ElasticPress;
import 'package:diting_android/ui/popup.dart';
import 'package:diting_android/ui/motion.dart';
import 'package:diting_android/ui/press_region.dart';
import 'package:diting_android/ui/shape.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:diting_android/ui/typography.dart';
import 'package:flutter/foundation.dart' show ValueListenable;
import 'package:material_ui/material_ui.dart';

const _barHeight = 44.0;
const _barInset = 4.0;
const _cellPadding = 16.0;
const _cellPressInset = 2.0;
const _cellPressHeight = 32.0;
const _separatorHeight = 18.0;
const _pressedDark = Color(0x40CCCCCC);
const _pressedLight = Color(0x66BCBCBC);
const _chevronSize = 36.0;
const _margin = 16.0;
const _lineGap = 15.0;
const _closedScale = 0.2;
const _cardWidth = 250.0;
const _cardRowHeight = 42.0;
const _cardInset = 8.0;
const _cardRowPadding = 12.0;
const _cardCorner = AppCorner.standard;
const _cardRowCorner = 16.0;
const _pressGrowth = 16.0;
const _pressPull = 1.0;
const _holdMargin = _pressGrowth + _pressPull;
const _heldLight = 0.065;
const _heldLightWash = 0.8;
const _lightIn = Duration(milliseconds: 120);
const _lightOut = Duration(milliseconds: 360);
const _openDuration = Duration(milliseconds: 405);
const _followDelay = Duration(milliseconds: 250);

final _openCurve = SpringCurve(
  const SpringDescription(mass: 1, stiffness: 522.9, damping: 38.87),
  seconds: 0.405,
);

final _followCurve = Interval(
  _followDelay.inMilliseconds / (_followDelay + _openDuration).inMilliseconds,
  1,
  curve: _openCurve,
);

final _unfoldCurve = SpringCurve(
  const SpringDescription(mass: 1, stiffness: 300, damping: 30),
  seconds: 0.45,
);

class EditMenuRoute extends PopupRoute<void> {
  EditMenuRoute({
    required this.items,
    required this.selection,
    required this.barrierLabel,
    this.elevated = false,
    this.follows = false,
  }) : super(requestFocus: false);

  final ValueListenable<List<CommonPopupMenuItem>> items;
  final ValueListenable<Rect> selection;

  final bool elevated;

  final bool follows;

  @override
  final String? barrierLabel;

  @override
  Color? get barrierColor => null;

  @override
  bool get barrierDismissible => true;

  @override
  Duration get transitionDuration =>
      follows ? _followDelay + _openDuration : _openDuration;

  @override
  Duration get reverseTransitionDuration => const Duration(milliseconds: 150);

  @override
  Widget buildModalBarrier() => const SizedBox.shrink();

  @override
  Widget buildPage(
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
  ) {
    final menu = _EditMenu(route: this, animation: animation);
    return elevated ? ElevatedSurfaceTheme(child: menu) : menu;
  }

  void dismiss() {
    if (isCurrent) {
      navigator?.pop();
    }
  }
}

class _EditMenu extends StatefulWidget {
  const _EditMenu({required this.route, required this.animation});

  final EditMenuRoute route;
  final Animation<double> animation;

  @override
  State<_EditMenu> createState() => _EditMenuState();
}

class _EditMenuState extends State<_EditMenu>
    with SingleTickerProviderStateMixin {
  late final AnimationController _unfold = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 450),
  );
  late final _unfolded = CurvedAnimation(parent: _unfold, curve: _unfoldCurve);
  late final _opened = CurvedAnimation(
    parent: widget.animation,
    curve: widget.route.follows ? _followCurve : _openCurve,
    reverseCurve: Curves.easeIn,
  );

  int? _held;
  var _heldAt = Offset.zero;

  late final _menuChanged = Listenable.merge([
    widget.route.selection,
    widget.route.items,
  ]);

  @override
  void initState() {
    super.initState();
    widget.route.items.addListener(_resetForNewItems);
  }

  void _resetForNewItems() {
    _unfold.value = 0;
    _held = null;
  }

  void _setHeld(int index, bool held, Offset at) {
    if (!mounted || (!held && _held != index)) {
      return;
    }
    setState(() {
      _held = held ? index : null;
      if (held) {
        _heldAt = at;
      }
    });
  }

  @override
  void dispose() {
    widget.route.items.removeListener(_resetForNewItems);
    _opened.dispose();
    _unfolded.dispose();
    _unfold.dispose();
    super.dispose();
  }

  List<double> _cellWidths(BuildContext context, TextStyle style) {
    final painter = TextPainter(
      textDirection: Directionality.of(context),
      textScaler: MediaQuery.textScalerOf(context),
    );
    try {
      return [
        for (final item in widget.route.items.value)
          ((painter
                    ..text = TextSpan(text: item.label, style: style)
                    ..layout())
                  .width
                  .ceilToDouble() +
              2 * _cellPadding),
      ];
    } finally {
      painter.dispose();
    }
  }

  ({List<double> widths, double width}) _barLayout(
    BuildContext context,
    TextStyle style,
    double maxWidth,
  ) {
    final widths = _cellWidths(context, style);
    final total = widths.fold(2 * _barInset, (sum, width) => sum + width);
    if (total <= maxWidth) {
      return (widths: widths, width: total);
    }
    final insets = math.min(maxWidth, 2 * _barInset);
    final room = maxWidth - insets;
    if (widths.length == 1) {
      return (widths: [room], width: maxWidth);
    }
    final chevron = math.min(room, _chevronSize);
    var used = 0.0;
    final visible = <double>[];
    for (final width in widths) {
      final available = room - chevron - used;
      if (available <= 0 || width > available && visible.isNotEmpty) {
        break;
      }
      visible.add(math.min(width, available));
      used += visible.last;
    }
    return (widths: visible, width: insets + used + chevron);
  }

  Widget _buildBar(
    BuildContext context,
    TextStyle style,
    List<double> widths,
    double barWidth,
  ) {
    final colorScheme = context.colorScheme;
    final items = widget.route.items.value;
    final ltr = Directionality.of(context) == TextDirection.ltr;
    Offset centerOf(int i) {
      final fromStart =
          widths.take(i).fold(_barInset, (a, b) => a + b) + widths[i] / 2;
      return Offset(ltr ? fromStart : barWidth - fromStart, _barHeight / 2);
    }

    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: _barInset),
      child: Row(
        children: [
          for (var i = 0; i < widths.length; i++) ...[
            if (i > 0)
              SizedBox(
                width: 0,
                child: OverflowBox(
                  maxWidth: 1,
                  child: SizedBox(
                    width: 1,
                    height: _separatorHeight,
                    child: ColoredBox(
                      color: _held == i || _held == i - 1
                          ? const Color(0x00000000)
                          : DividerTheme.of(context).color ??
                                colorScheme.outlineVariant,
                    ),
                  ),
                ),
              ),
            SizedBox(
              width: widths[i],
              child: PressRegion(
                onTap: () => items[i].onPressed?.call(),
                onPressChange: (held) => _setHeld(i, held, centerOf(i)),
                canRequestFocus: false,
                child: Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: _cellPressInset,
                    vertical: (_barHeight - _cellPressHeight) / 2,
                  ),
                  child: AnimatedContainer(
                    duration: const Duration(milliseconds: 50),
                    decoration: ShapeDecoration(
                      shape: AppShape.full,
                      color: _held == i
                          ? _pressedColor(context)
                          : const Color(0x00000000),
                    ),
                    alignment: Alignment.center,
                    child: Text(
                      items[i].label,
                      style: style,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                    ),
                  ),
                ),
              ),
            ),
          ],
          if (widths.length < items.length)
            Flexible(
              child: Semantics(
                button: true,
                label: UiLocalizations.of(context).more,
                child: SizedBox.square(
                  dimension: _chevronSize,
                  child: PressRegion(
                    onTap: _unfold.forward,
                    canRequestFocus: false,
                    excludeFromSemantics: true,
                    shape: AppShape.full,
                    fill: colorScheme.onSurface.withValues(alpha: 0.05),
                    overlay: _pressOverlay(context),
                    child: const Center(
                      child: Icon(TablerIcons.chevron_right, size: 18),
                    ),
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }

  Widget _buildCard(BuildContext context, double width) {
    const iconWidth = 20.0;
    const iconGap = 12.0;
    final showIcon =
        width > 2 * (_cardInset + _cardRowPadding) + iconWidth + iconGap;
    final style = AppTextRole.body.of(context);
    return Padding(
      padding: const EdgeInsets.all(_cardInset),
      child: SingleChildScrollView(
        physics: const ClampingScrollPhysics(),
        child: Column(
          children: [
            for (final item in widget.route.items.value)
              SizedBox(
                height: _cardRowHeight,
                child: PressRegion(
                  onTap: () => item.onPressed?.call(),
                  canRequestFocus: false,
                  shape: AppShape.all(_cardRowCorner),
                  overlay: _pressOverlay(context),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: _cardRowPadding,
                    ),
                    child: Row(
                      children: [
                        if (item.glyph case final glyph? when showIcon) ...[
                          Icon(glyph, size: iconWidth),
                          const SizedBox(width: iconGap),
                        ],
                        Expanded(
                          child: Text(
                            item.label,
                            style: style,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }

  Color _pressedColor(BuildContext context) =>
      Theme.brightnessOf(context) == Brightness.dark
      ? _pressedDark
      : _pressedLight;

  WidgetStateProperty<Color?> _pressOverlay(BuildContext context) {
    final pressed = _pressedColor(context);
    return WidgetStateProperty.resolveWith(
      (states) => states.contains(WidgetState.pressed) ? pressed : null,
    );
  }

  Widget _buildPane(
    BuildContext context,
    double corner,
    Rect hold,
    Widget child,
  ) {
    final colorScheme = context.colorScheme;
    if (LiquidGlassScope.of(context)) {
      final held = _held != null;
      return TweenAnimationBuilder<double>(
        tween: Tween(end: held ? 1 : 0),
        duration: context.motionDuration(held ? _lightIn : _lightOut),
        curve: Curves.easeOut,
        builder: (context, lit, child) => LiquidGlass(
          style: LiquidGlassStyle.editMenu(colorScheme),
          borderRadius: AppRadius.all(corner),
          glow: LiquidGlassGlow(
            center: _heldAt,
            reach: _barHeight,
            strength: _heldLight * lit,
            wash: _heldLightWash,
          ),
          shadows: [
            BoxShadow(
              color: colorScheme.shadow.withValues(alpha: 0.04),
              blurRadius: 8,
              offset: const Offset(0, 2),
            ),
          ],
          child: child,
        ),
        child: child,
      );
    }
    return DecoratedBox(
      decoration: ShapeDecoration(
        color: SurfaceLevel.floatingOf(colorScheme).colorOf(colorScheme),
        shape: AppShape.all(corner),
        shadows: [
          BoxShadow(
            color: colorScheme.shadow.withValues(alpha: 0.05),
            blurRadius: 10,
            offset: const Offset(0, 2),
          ),
          BoxShadow(
            color: colorScheme.shadow.withValues(alpha: 0.04),
            blurRadius: 30,
            offset: const Offset(0, 4),
          ),
        ],
      ),
      child: child,
    );
  }

  Widget _buildMenu(BuildContext context, BoxConstraints constraints) {
    final padding = MediaQuery.paddingOf(context);
    final inset = MediaQuery.viewInsetsOf(context);
    final area = Rect.fromLTRB(
      _margin,
      padding.top,
      math.max(constraints.maxWidth - _margin, _margin),
      math.max(
        constraints.maxHeight - math.max(padding.bottom, inset.bottom),
        padding.top,
      ),
    );
    final selection = widget.route.selection.value;
    final style = AppTextRole.body.of(context);
    final (:widths, width: barWidth) = _barLayout(context, style, area.width);
    final fits = widths.length == widget.route.items.value.length;
    final topBelow = selection.bottom + _lineGap;
    final topAbove = selection.top - _lineGap - _barHeight;
    final wantsBelow = selection.center.dy < area.center.dy;
    final below = wantsBelow
        ? topBelow + _barHeight <= area.bottom || topAbove < area.top
        : topAbove < area.top && topBelow + _barHeight <= area.bottom;
    final barTop = _clampTo(
      below ? topBelow : topAbove,
      area.top,
      area.bottom - _barHeight,
    );
    final barLeft = _clampTo(
      selection.center.dx - barWidth / 2,
      area.left,
      area.right - barWidth,
    );
    final cardHeight = math.min(
      widget.route.items.value.length * _cardRowHeight + 2 * _cardInset,
      area.height,
    );
    final cardWidth = math.min(_cardWidth, area.width);
    final cardLeft = _clampTo(
      selection.center.dx - cardWidth / 2,
      area.left,
      area.right - cardWidth,
    );
    final cardTop = _clampTo(barTop, area.top, area.bottom - cardHeight);
    final bar = _buildBar(context, style, widths, barWidth);
    late final card = _buildCard(context, cardWidth);
    final barRect = Rect.fromLTWH(barLeft, barTop, barWidth, _barHeight);
    final sweep =
        (fits
                ? barRect
                : barRect.expandToInclude(
                    Rect.fromLTWH(cardLeft, cardTop, cardWidth, cardHeight),
                  ))
            .inflate(_holdMargin);
    return AnimatedBuilder(
      key: ObjectKey(widget.route.items.value),
      animation: Listenable.merge([_opened, _unfolded]),
      builder: (context, _) {
        final opened = _opened.value;
        final unfolded = _unfolded.value;
        final width = _lerp(barWidth, cardWidth, unfolded);
        final height = _lerp(_barHeight, cardHeight, unfolded);
        final left = _lerp(barLeft, cardLeft, unfolded);
        final top = _lerp(barTop, cardTop, unfolded);
        final scale = _closedScale + (1 - _closedScale) * opened;
        final origin = Offset(left + width / 2, below ? top : top + height);
        return Stack(
          children: [
            Positioned(
              left: left,
              top: top,
              width: width,
              height: height,
              child: IgnorePointer(
                ignoring: opened == 0,
                child: Transform.scale(
                  scale: scale,
                  alignment: below
                      ? Alignment.topCenter
                      : Alignment.bottomCenter,
                  child: LiquidGlassFade(
                    opacity: _opened,
                    child: ElasticPress(
                      enabled: unfolded == 0,
                      pullPastEdges: true,
                      maxGrowth: _pressGrowth,
                      maxPull: _pressPull,
                      child: _buildPane(
                        context,
                        _lerp(_barHeight / 2, _cardCorner, unfolded),
                        Rect.fromPoints(
                          origin + (sweep.topLeft - origin) / scale,
                          origin + (sweep.bottomRight - origin) / scale,
                        ).shift(Offset(-left, -top)),
                        Stack(
                          fit: StackFit.expand,
                          children: [
                            if (unfolded < 1)
                              Opacity(
                                opacity: (1 - unfolded).clamp(0.0, 1.0),
                                child: OverflowBox(
                                  alignment: AlignmentDirectional.topStart,
                                  minWidth: barWidth,
                                  maxWidth: barWidth,
                                  minHeight: _barHeight,
                                  maxHeight: _barHeight,
                                  child: bar,
                                ),
                              ),
                            if (unfolded > 0)
                              Opacity(
                                opacity: unfolded.clamp(0.0, 1.0),
                                child: OverflowBox(
                                  alignment: AlignmentDirectional.topStart,
                                  minWidth: cardWidth,
                                  maxWidth: cardWidth,
                                  minHeight: cardHeight,
                                  maxHeight: cardHeight,
                                  child: card,
                                ),
                              ),
                          ],
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ],
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final route = widget.route;
    return Stack(
      children: [
        Positioned.fill(
          child: Listener(
            behavior: HitTestBehavior.translucent,
            onPointerDown: (_) => route.dismiss(),
            onPointerPanZoomStart: (_) => route.dismiss(),
            onPointerSignal: (_) => route.dismiss(),
          ),
        ),
        Positioned.fill(
          child: SurfaceScope(
            level: SurfaceLevel.floatingOf(context.colorScheme),
            child: LayoutBuilder(
              builder: (context, constraints) => ListenableBuilder(
                listenable: _menuChanged,
                builder: (context, _) => TapRegion(
                  groupId: SelectableRegion,
                  child: TextFieldTapRegion(
                    child: _buildMenu(context, constraints),
                  ),
                ),
              ),
            ),
          ),
        ),
      ],
    );
  }
}

double _lerp(double a, double b, double t) => a + (b - a) * t;

double _clampTo(double value, double low, double high) =>
    math.max(low, math.min(value, math.max(low, high)));
