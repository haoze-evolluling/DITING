// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'package:diting_android/ui/inherited.dart';
import 'package:diting_android/ui/sheet.dart';
import 'package:material_ui/material_ui.dart';

bool isSheetPage(BuildContext context) => SheetProvider.of(context) != null;

class PagedSheetRoute<T> extends PageRoute<T> {
  PagedSheetRoute({required this.builder, this.onPopFirst, super.settings});

  final WidgetBuilder builder;

  final ValueChanged<Object?>? onPopFirst;

  @override
  bool get maintainState => true;

  @override
  Color? get barrierColor => null;

  @override
  String? get barrierLabel => null;

  @override
  Duration get transitionDuration => const Duration(milliseconds: 300);

  @override
  Duration get reverseTransitionDuration => const Duration(milliseconds: 250);

  @override
  bool didPop(T? result) {
    final onPopFirst = this.onPopFirst;
    if (onPopFirst != null) {
      onPopFirst(result);
      return false;
    }
    return super.didPop(result);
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
      child: builder(context),
    );
  }

  @override
  Widget buildTransitions(
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
    Widget child,
  ) {
    final incoming = CurvedAnimation(
      parent: animation,
      curve: Curves.easeOutCubic,
      reverseCurve: Curves.easeInCubic,
    );
    final covered = CurvedAnimation(
      parent: secondaryAnimation,
      curve: Curves.easeOutCubic,
    );
    return SlideTransition(
      position: Tween(
        begin: const Offset(1, 0),
        end: Offset.zero,
      ).animate(incoming),
      child: SlideTransition(
        position: Tween(
          begin: Offset.zero,
          end: const Offset(-0.25, 0),
        ).animate(covered),
        child: child,
      ),
    );
  }
}

Future<T?> showNestedExtend<T>(
  BuildContext context, {
  required WidgetBuilder builder,
  ExtendProps props = const ExtendProps(),
}) {
  if (isSheetPage(context)) {
    return Navigator.of(context).push(PagedSheetRoute<T>(builder: builder));
  }
  return showExtend<T>(context, props: props, builder: builder);
}
