// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'package:flutter/foundation.dart' show ValueListenable;
import 'package:material_ui/material_ui.dart';

class SheetPagesNavigator extends Navigator {
  const SheetPagesNavigator({super.key, super.onGenerateInitialRoutes});
}

NavigatorState sheetNavigatorOf(BuildContext context) {
  var navigator = Navigator.of(context);
  while (true) {
    final outer = navigator.context.findAncestorStateOfType<NavigatorState>();
    if (outer == null) {
      return navigator;
    }
    navigator = outer;
  }
}

/// The route of the page [context] is on and, for a page in a sheet, the
/// routes of the sheets carrying it.
Iterable<ModalRoute<Object?>> routesCarrying(BuildContext context) sync* {
  var route = ModalRoute.of(context);
  while (route != null) {
    yield route;
    final navigator = route.navigator;
    if (navigator == null ||
        !navigator.mounted ||
        navigator.widget is! SheetPagesNavigator) {
      return;
    }
    route = ModalRoute.of(navigator.context);
  }
}

/// Runs to 1 as a sheet covers a route.
class SheetCover extends ProxyAnimation {
  SheetCover._() : super(kAlwaysDismissedAnimation);

  final _betweenDetents = ValueNotifier(false);

  /// Whether the sheet is dragged or settling between its detents, which its
  /// presentation animation does not show.
  ValueListenable<bool> get betweenDetents => _betweenDetents;

  bool get isMoving => status.isAnimating || _betweenDetents.value;

  /// The scrim lets a touch reach the page only while the sheet leaves, and
  /// the page then has to show what the touch does. Glass would sample the
  /// snapshot.
  bool snapshotsPage({required bool glass, required bool touched}) =>
      !glass && !touched && isMoving;
}

final _covers = Expando<SheetCover>();
final _noCover = SheetCover._();

SheetCover sheetCoverOfRoute(Route<dynamic> route) =>
    _covers[route] ??= SheetCover._();

/// Hands the route below the sheet's entrance, for it to step back behind.
mixin SheetCoverRouteMixin<T> on TransitionRoute<T> {
  SheetCover? _covered;

  @override
  void didChangePrevious(Route<dynamic>? previousRoute) {
    super.didChangePrevious(previousRoute);
    _uncover();
    if (previousRoute != null) {
      _covered = sheetCoverOfRoute(previousRoute)..parent = animation;
    }
  }

  set coverMoves(bool value) => _covered?._betweenDetents.value = value;

  void _uncover() {
    final covered = _covered;
    if (covered != null && covered.parent == animation) {
      covered.parent = kAlwaysDismissedAnimation;
    }
    covered?._betweenDetents.value = false;
    _covered = null;
  }

  @override
  void dispose() {
    _uncover();
    super.dispose();
  }
}

/// Runs to 1 as a sheet covers the page or sheet that [context] is on.
SheetCover sheetCoverOf(BuildContext context) {
  final route = routesCarrying(context).lastOrNull;
  return route == null ? _noCover : sheetCoverOfRoute(route);
}
