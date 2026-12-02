// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:async';

import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/inherited.dart';
import 'package:diting_android/ui/shape.dart';
import 'package:diting_android/ui/sheet.dart';
import 'package:diting_android/ui/sheet_navigator.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:material_ui/material_ui.dart';

bool isSheetPage(BuildContext context) => SheetProvider.of(context) != null;

/// A page pushed inside the sheet [context] is already in, with the sheet's
/// own back and drag handling still in front of it.
class PagedSheetRoute<T> extends PageRoute<T> {
  PagedSheetRoute({required this.builder, this.onPopFirst, super.settings});

  final WidgetBuilder builder;

  /// Takes a pop of the sheet's first page, which has no page to go back to;
  /// given to that page alone, as a popping route no longer reads as first.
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

/// Paints the sheet under its pages, which [NestedPagedSheet] opens with a
/// transparent sheet so its pages can slide over one another.
class PagedSheet extends StatelessWidget {
  const PagedSheet({super.key, required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    final type = SheetProvider.of(context)?.type;
    return Material(
      color: SurfaceLevel.page.colorOf(context.colorScheme),
      shape: type == SheetType.bottomSheet
          ? AppShape.top(AppCorner.standard)
          : AppShape.none,
      clipBehavior: Clip.antiAlias,
      child: child,
    );
  }
}

const nestedPagedSheetProps = SheetProps(backgroundColor: Colors.transparent);

/// A sheet whose pages stack inside it, so a page opened from the sheet slides
/// in over it rather than covering the whole app.
class NestedPagedSheet extends StatefulWidget {
  const NestedPagedSheet({
    super.key,
    required this.builder,
    this.onExit,
    this.onDismiss,
  });

  final WidgetBuilder builder;
  final VoidCallback? onExit;
  final FutureOr<void> Function(bool hasPushedPages)? onDismiss;

  @override
  State<NestedPagedSheet> createState() => _NestedPagedSheetState();
}

class _NestedPagedSheetState extends State<NestedPagedSheet> {
  final GlobalKey<NavigatorState> _navigatorKey = GlobalKey();
  ValueNotifier<SheetDismissHandler?>? _dismissHandler;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final handler = SheetDismissScope.of(context);
    if (identical(handler, _dismissHandler)) {
      return;
    }
    _releaseDismiss();
    _dismissHandler = handler?..value = _handleDismiss;
  }

  @override
  void dispose() {
    _releaseDismiss();
    super.dispose();
  }

  void _releaseDismiss() {
    final handler = _dismissHandler;
    if (handler != null && handler.value == _handleDismiss) {
      handler.value = null;
    }
    _dismissHandler = null;
  }

  bool get _hasPushedPages => _navigatorKey.currentState?.canPop() ?? false;

  void _close() => Navigator.of(context).pop();

  void _popSheet([Object? result]) => Navigator.of(context).pop(result);

  void _handlePop() {
    if (_hasPushedPages) {
      _navigatorKey.currentState!.pop();
      return;
    }
    (widget.onExit ?? _close)();
  }

  Future<void> _handleDismiss() async {
    final onDismiss = widget.onDismiss;
    if (onDismiss == null) {
      _close();
      return;
    }
    await onDismiss(_hasPushedPages);
  }

  @override
  Widget build(BuildContext context) {
    final provider = SheetProvider.of(context);
    final sheet = PagedSheet(
      child: SheetPagesNavigator(
        key: _navigatorKey,
        onGenerateInitialRoutes: (_, _) => [
          PagedSheetRoute(builder: widget.builder, onPopFirst: _popSheet),
        ],
      ),
    );
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) {
          _handlePop();
        }
      },
      child: provider == null
          ? sheet
          : provider.copyWith(
              nestedNavigatorPop: _popSheet,
              onClose: _handlePop,
              child: sheet,
            ),
    );
  }
}

/// Pushes the page into the sheet [context] is a page of, and opens a sheet
/// for it anywhere else.
Future<T?> showInSheet<T>(
  BuildContext context, {
  required WidgetBuilder builder,
}) {
  if (isSheetPage(context)) {
    return Navigator.of(context).push(PagedSheetRoute<T>(builder: builder));
  }
  return showSheet<T>(context: context, builder: builder);
}

/// Opened from a sheet, moves in as that sheet's next page; elsewhere, opens a
/// sheet that holds the pages opened from it.
Future<T?> showNestedSheet<T>(
  BuildContext context, {
  required WidgetBuilder builder,
  SheetProps props = nestedPagedSheetProps,
}) {
  if (isSheetPage(context)) {
    return Navigator.of(context).push(PagedSheetRoute<T>(builder: builder));
  }
  return showSheet<T>(
    context: context,
    props: props,
    builder: (_) => NestedPagedSheet(builder: builder),
  );
}

/// Opened from a sheet, moves in as that sheet's next page on every layout;
/// elsewhere, opens the page as [showExtend] does.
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
