// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'dart:async';

import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/deferred_push.dart';
import 'package:diting_android/ui/drag_back.dart';
import 'package:diting_android/ui/keyboard_inset_hold.dart';
import 'package:diting_android/ui/page_background.dart';
import 'package:diting_android/ui/page_transition.dart';
import 'package:diting_android/ui/sheet_navigator.dart';
import 'package:material_ui/material_ui.dart';

final rootNavigatorKey = GlobalKey<NavigatorState>();

class BaseNavigator {
  static PageRoute<T> _routeOf<T>(BuildContext context, Widget child) {
    final view = KeyboardInsetHold(child: child);
    return context.isMobileView
        ? CardPageRoute<T>(builder: (_) => view)
        : FadePageRoute<T>(builder: (_) => view);
  }

  /// Over the sheet [context] is in, rather than among that sheet's pages.
  static Future<T?> pushOverSheet<T>(BuildContext context, Widget child) =>
      sheetNavigatorOf(context).push<T>(_routeOf(context, child));

  static Future<T?> push<T>(BuildContext context, Widget child) {
    final navigator = Navigator.of(context);
    if (context.isMobileView) {
      return navigator.push<T>(_routeOf(context, child));
    }
    final completer = Completer<T?>();
    var popped = false;
    void reopenIfDropped() {
      if (popped) {
        return;
      }
      WidgetsBinding.instance.addPostFrameCallback((_) {
        completer.complete(context.mounted ? push<T>(context, child) : null);
      });
    }

    final route = FadePageRoute<T>(
      builder: (_) => KeyboardInsetHold(
        child: _DropWatch(onDropped: reopenIfDropped, child: child),
      ),
    );
    unawaited(
      navigator.push<T>(route).then((value) {
        popped = true;
        completer.complete(value);
      }),
    );
    return completer.future;
  }

  static Future<T?> pushReplacement<T>(BuildContext context, Widget child) {
    return Navigator.of(context)
        .pushReplacement<T, void>(_routeOf(context, child));
  }
}

class _DropWatch extends StatefulWidget {
  const _DropWatch({required this.onDropped, required this.child});

  final VoidCallback onDropped;
  final Widget child;

  @override
  State<_DropWatch> createState() => _DropWatchState();
}

class _DropWatchState extends State<_DropWatch> {
  @override
  void dispose() {
    widget.onDropped();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.child;
}

class RootPage<T> extends Page<T> {
  const RootPage({required this.child, super.key, super.name});

  final Widget child;

  @override
  Route<T> createRoute(BuildContext context) => _RootPageRoute<T>(page: this);
}

class _RootPageRoute<T> extends PageRoute<T> {
  _RootPageRoute({required RootPage<T> page}) : super(settings: page);

  @override
  Color? get barrierColor => null;

  @override
  String? get barrierLabel => null;

  @override
  bool get maintainState => true;

  @override
  Duration get transitionDuration => Duration.zero;

  @override
  bool canTransitionTo(TransitionRoute<dynamic> nextRoute) =>
      nextRoute is CardRouteMixin &&
      (nextRoute is! PageRoute<dynamic> || !nextRoute.fullscreenDialog);

  @override
  Widget buildTransitions(
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
    Widget child,
  ) {
    return AnimatedBuilder(
      animation: secondaryAnimation,
      child: child,
      builder: (context, child) {
        final covered = secondaryAnimation.value;
        if (covered == 0) {
          return child!;
        }
        final frame = PageBackgroundScope.frameOf(context);
        final content = frame == null
            ? child!
            : PageCardSurface(frame: frame, child: child!);
        final width = MediaQuery.sizeOf(context).width;
        return Transform.translate(
          offset: Offset(-cardCoveredSlide * width * covered, 0),
          child: Stack(
            fit: StackFit.expand,
            children: [
              content,
              ColoredBox(
                color: cardCoveredDim.withValues(
                  alpha: cardCoveredDim.a * covered,
                ),
              ),
            ],
          ),
        );
      },
    );
  }

  @override
  Widget buildPage(
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
  ) {
    return Semantics(
      scopesRoute: true,
      explicitChildNodes: true,
      child: (settings as RootPage<T>).child,
    );
  }
}

class FadePageRoute<T> extends PageRoute<T>
    with DragBackRouteMixin<T>, DeferredPushRouteMixin<T> {
  FadePageRoute({required this.builder, super.settings});

  final Widget Function(BuildContext context) builder;

  @override
  Color? get barrierColor => null;

  @override
  String? get barrierLabel => null;

  @override
  Widget buildPage(
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
  ) {
    return Semantics(
      scopesRoute: true,
      explicitChildNodes: true,
      child: KeyboardInsetHold(child: builder(context)),
    );
  }

  @override
  Widget buildTransitions(
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
    Widget child,
  ) {
    return dragBackDetector(
      isDragBackActive
          ? dragBackSlide(context, animation, child)
          : FadeTransition(opacity: animation, child: child),
    );
  }

  @override
  bool get maintainState => true;

  @override
  Duration get transitionDuration => const Duration(milliseconds: 200);

  @override
  Duration get reverseTransitionDuration => const Duration(milliseconds: 200);
}

class CardPageRoute<T> extends PageRoute<T>
    with DragBackRouteMixin<T>, DeferredPushRouteMixin<T>, CardRouteMixin<T> {
  CardPageRoute({required this.builder, super.settings});

  final Widget Function(BuildContext context) builder;

  @override
  set offstage(bool value) {}

  @override
  Widget buildPage(
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
  ) {
    return Semantics(
      scopesRoute: true,
      explicitChildNodes: true,
      child: KeyboardInsetHold(child: builder(context)),
    );
  }
}
