// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:async';
import 'dart:math' as math;

import 'package:diting_android/ui/dialog.dart';
import 'package:diting_android/ui/inherited.dart';
import 'package:diting_android/ui/keyboard_departure.dart';
import 'package:diting_android/ui/sheet.dart';
import 'package:diting_android/ui/sheet_navigator.dart';
import 'package:diting_android/ui/shape.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/scheduler.dart';
import 'package:material_ui/material_ui.dart';

const double _width = 440;
const double _maxHeight = 720;
const double _margin = 40;

class FormSheetRoute<T> extends PopupRoute<T>
    with SheetCoverRouteMixin<T>, AlertMotionRouteMixin<T>, AlertHostRoute<T> {
  FormSheetRoute({
    required this.builder,
    required this.barrierColor,
    required this.barrierLabel,
    this.backgroundColor,
  });

  final WidgetBuilder builder;
  final Color? backgroundColor;

  @override
  final Color barrierColor;

  @override
  final String barrierLabel;

  @override
  bool get barrierDismissible => true;

  final _dismissHandler = ValueNotifier<SheetDismissHandler?>(null);

  @override
  VoidCallback get onBarrierDismiss =>
      () => unawaited(_dismiss());

  Future<void> _dismiss() async {
    final handler = _dismissHandler.value;
    if (handler != null) {
      await handler();
    } else {
      await navigator?.maybePop();
    }
  }

  @override
  Widget buildPage(
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
  ) {
    return ElevatedSurfaceTheme(
      child: _FormSheet(
        backgroundColor: backgroundColor,
        dismissHandler: _dismissHandler,
        builder: builder,
      ),
    );
  }

  @override
  void dispose() {
    _dismissHandler.dispose();
    super.dispose();
  }
}

class _FormSheet extends StatefulWidget {
  const _FormSheet({
    required this.backgroundColor,
    required this.dismissHandler,
    required this.builder,
  });

  final Color? backgroundColor;
  final ValueNotifier<SheetDismissHandler?> dismissHandler;
  final WidgetBuilder builder;

  @override
  State<_FormSheet> createState() => _FormSheetState();
}

class _FormSheetState extends State<_FormSheet> {
  final _departure = KeyboardDeparture();

  @override
  void dispose() {
    _departure.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final keyboard = MediaQuery.viewInsetsOf(context).bottom;
    return Semantics(
      scopesRoute: true,
      explicitChildNodes: true,
      child: SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(_margin),
          child: _FormSheetLayout(
            departure: _departure,
            keyboard: keyboard,
            child: Material(
              color:
                  widget.backgroundColor ??
                  SurfaceLevel.page.colorOf(theme.colorScheme),
              shape: theme.dialogTheme.shape ?? AppShape.standard,
              clipBehavior: Clip.antiAlias,
              child: MediaQuery.removeViewInsets(
                context: context,
                removeBottom: true,
                child: SheetProvider(
                  type: SheetType.formSheet,
                  child: SheetDismissScope(
                    handler: widget.dismissHandler,
                    child: KeyboardDepartureScope(
                      departure: _departure,
                      child: Builder(builder: widget.builder),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// Centers the card over the keyboard, and while the keyboard leaves runs it
/// to where it rests without the keyboard, as the bottom sheet does.
class _FormSheetLayout extends SingleChildRenderObjectWidget {
  const _FormSheetLayout({
    required this.departure,
    required this.keyboard,
    required super.child,
  });

  final KeyboardDeparture departure;
  final double keyboard;

  @override
  RenderObject createRenderObject(BuildContext context) =>
      _RenderFormSheetLayout(departure, keyboard);

  @override
  void updateRenderObject(
    BuildContext context,
    _RenderFormSheetLayout renderObject,
  ) {
    renderObject
      ..departure = departure
      ..keyboard = keyboard;
  }
}

class _RenderFormSheetLayout extends RenderShiftedBox {
  _RenderFormSheetLayout(this._departure, this._keyboard) : super(null);

  final _glide = DepartureGlide();
  double _top = 0;
  bool _framePending = false;

  KeyboardDeparture _departure;
  set departure(KeyboardDeparture value) {
    if (identical(value, _departure)) {
      return;
    }
    if (attached) {
      _departure.removeListener(markNeedsLayout);
      value.addListener(markNeedsLayout);
    }
    _departure = value;
    markNeedsLayout();
  }

  double _keyboard;
  set keyboard(double value) {
    if (value != _keyboard) {
      _keyboard = value;
      markNeedsLayout();
    }
  }

  @override
  void attach(PipelineOwner owner) {
    super.attach(owner);
    _departure.addListener(markNeedsLayout);
  }

  @override
  void detach() {
    _departure.removeListener(markNeedsLayout);
    super.detach();
  }

  @override
  bool get sizedByParent => true;

  @override
  Size computeDryLayout(BoxConstraints constraints) => constraints.biggest;

  @override
  void performLayout() {
    final child = this.child;
    if (child == null) {
      return;
    }
    _departure.keyboardIs(_keyboard);
    final leaving = _departure.isLeaving;
    if (leaving && !_glide.isActive) {
      _glide.begin(_top);
    }
    final keyboard = math.min(leaving ? 0.0 : _keyboard, size.height);
    final maxHeight = math.min(_maxHeight, size.height - keyboard);
    child.layout(
      BoxConstraints(
        minWidth: math.min(_width, size.width),
        maxWidth: math.min(_width, size.width),
        maxHeight: maxHeight,
      ),
      parentUsesSize: true,
    );
    final rest = math.max(
      (size.height - keyboard - child.size.height) / 2,
      0.0,
    );
    var top = rest;
    if (_glide.isActive) {
      final end = _departure.destination;
      final heading = leaving || end != null;
      final height = end == null ? child.size.height : math.min(end, maxHeight);
      final target = math.max((size.height - keyboard - height) / 2, 0.0);
      top = _glide.at(target);
      if (_glide.isAt(target)) {
        if (!heading) {
          _glide.end();
          top = rest;
        }
      } else if (!_framePending) {
        _framePending = true;
        SchedulerBinding.instance.scheduleFrameCallback((_) {
          _framePending = false;
          if (attached) {
            markNeedsLayout();
          }
        });
      }
    }
    _top = top;
    (child.parentData! as BoxParentData).offset = Offset(
      (size.width - child.size.width) / 2,
      top,
    );
  }
}
