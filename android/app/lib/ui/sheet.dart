// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:async';

import 'package:diting_android/ui/color.dart';
import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/inherited.dart';
import 'package:diting_android/ui/navigator.dart';
import 'package:diting_android/ui/paged_sheet.dart';
import 'package:diting_android/ui/view_scope.dart';
import 'package:material_ui/material_ui.dart';

import 'form_sheet.dart';
import 'sheet_navigator.dart';
import 'side_sheet.dart';
import 'snap_sheet.dart';

@immutable
class SheetProps {
  final Color? backgroundColor;

  final List<double> detents;

  final double? sideMaxWidth;

  const SheetProps({
    this.backgroundColor,
    this.detents = snapSheetDetents,
    this.sideMaxWidth,
  });
}

@immutable
class ExtendProps {
  final bool forceFull;

  const ExtendProps({this.forceFull = false});
}

enum SheetType {
  page,
  bottomSheet,
  sideSheet,
  formSheet;

  bool get isCompact => this == bottomSheet || this == formSheet;
}

const stackedSheetPeek = 14.0;

const stackedSheetScale = 1 - 0.0835;

Future<T?> showSheet<T>({
  required BuildContext context,
  required WidgetBuilder builder,
  SheetProps props = const SheetProps(),
}) {
  if (context.isMobileView) {
    return _showBottomSheet<T>(context, builder: builder, props: props);
  }
  return _showSideSheet<T>(
    context,
    backgroundColor: props.backgroundColor,
    maxWidth: props.sideMaxWidth,
    builder: builder,
  );
}

Future<T?> showFormSheet<T>({
  required BuildContext context,
  required WidgetBuilder builder,
  SheetProps props = const SheetProps(),
}) {
  if (context.isMobileView) {
    return _showBottomSheet<T>(context, builder: builder, props: props);
  }
  final navigator = sheetNavigatorOf(context);
  return navigator.push(
    FormSheetRoute<T>(
      builder: builder,
      backgroundColor: props.backgroundColor,
      barrierColor: context.colorScheme.modalScrim,
      barrierLabel: MaterialLocalizations.of(context).modalBarrierDismissLabel,
    ),
  );
}

Future<T?> _showBottomSheet<T>(
  BuildContext context, {
  required WidgetBuilder builder,
  required SheetProps props,
}) {
  final navigator = sheetNavigatorOf(context);
  return navigator.push(
    SnapSheetRoute<T>(
      builder: (_, _) => Builder(builder: builder),
      detents: props.detents,
      fitsContent: true,
      backgroundColor: props.backgroundColor,
      sheetBarrierColor: context.colorScheme.modalScrim,
      barrierLabel: MaterialLocalizations.of(context).modalBarrierDismissLabel,
    ),
  );
}

Future<T?> _showSideSheet<T>(
  BuildContext context, {
  required WidgetBuilder builder,
  Color? backgroundColor,
  double? maxWidth,
}) {
  return showModalSideSheet<T>(
    context: context,
    backgroundColor: backgroundColor,
    maxWidth: maxWidth,
    barrierColor: context.colorScheme.modalScrim,
    builder: (_) => SheetProvider(
      type: SheetType.sideSheet,
      child: Builder(builder: builder),
    ),
  );
}

Future<T?> showExtend<T>(
  BuildContext context, {
  required WidgetBuilder builder,
  ExtendProps props = const ExtendProps(),
}) => _showExtend<T>(context, builder: builder, props: props);

Future<T?> _showExtend<T>(
  BuildContext context, {
  required WidgetBuilder builder,
  required ExtendProps props,
}) {
  if (context.isMobileView || props.forceFull) {
    return BaseNavigator.push(
      context,
      SheetProvider(
        type: SheetType.page,
        child: Builder(builder: builder),
      ),
    );
  }
  return _showSideSheet<T>(context, builder: builder);
}

Future<T?>? _pushSheetPage<T>(BuildContext context, WidgetBuilder builder) =>
    isSheetPage(context)
    ? Navigator.of(context).push(PagedSheetRoute<T>(builder: builder))
    : null;

/// Opened from a sheet, moves in as that sheet's next page, which the sheet
/// sizes itself to; elsewhere, pushes [page] as a page of its own.
Future<T?> pushNestedPage<T>(BuildContext context, Widget page) =>
    _pushSheetPage<T>(context, (_) => page) ??
    BaseNavigator.push<T>(context, page);

/// Opened from a sheet, moves in as that sheet's next page on every layout;
/// elsewhere, opens a sheet that holds the pages opened from it.
Future<T?> showNestedSheet<T>(
  BuildContext context, {
  required WidgetBuilder builder,
  List<double> detents = snapSheetDetents,
}) =>
    _pushSheetPage<T>(context, builder) ??
    showSheet<T>(
      context: context,
      props: SheetProps(
        backgroundColor: Colors.transparent,
        detents: detents,
      ),
      builder: builder,
    );

Future<T?> showNestedExtend<T>(
  BuildContext context, {
  required WidgetBuilder builder,
  ExtendProps props = const ExtendProps(),
}) =>
    _pushSheetPage<T>(context, builder) ??
    _showExtend<T>(context, builder: builder, props: props);

Future<T?> showSnapSheet<T>(
  BuildContext context, {
  required SnapSheetBuilder builder,
  double initialScrollOffset = 0,
}) {
  final completer = Completer<T?>();

  void open({required bool isMobile}) {
    var crossed = false;
    var popped = false;

    void reopenIfDropped() {
      if (crossed || popped) {
        return;
      }
      crossed = true;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (context.mounted) {
          open(isMobile: context.isMobileView);
        } else {
          completer.complete();
        }
      });
    }

    Widget home(BuildContext sheetContext, ScrollController? controller) {
      return _SnapSheetHome(
        isMobile: isMobile,
        onCross: () {
          if (crossed || !sheetContext.mounted || !context.mounted) {
            return;
          }
          if (ModalRoute.of(sheetContext)?.isCurrent != true) {
            return;
          }
          crossed = true;
          Navigator.of(sheetContext).pop();
          open(isMobile: !isMobile);
        },
        onDispose: reopenIfDropped,
        child: Builder(builder: (context) => builder(context, controller)),
      );
    }

    final barrierColor = context.colorScheme.modalScrim;
    final Future<T?> closed;
    if (isMobile) {
      final navigator = sheetNavigatorOf(context);
      closed = navigator.push(
        SnapSheetRoute<T>(
          builder: home,
          initialScrollOffset: initialScrollOffset,
          sheetBarrierColor: barrierColor,
          barrierLabel: MaterialLocalizations.of(context)
              .modalBarrierDismissLabel,
        ),
      );
    } else {
      closed = _showSideSheet<T>(
        context,
        builder: (sheetContext) => home(sheetContext, null),
      );
    }
    unawaited(
      closed.then((value) {
        popped = true;
        if (!crossed) {
          completer.complete(value);
        }
      }),
    );
  }

  open(isMobile: context.isMobileView);
  return completer.future;
}

class _SnapSheetHome extends StatefulWidget {
  const _SnapSheetHome({
    required this.isMobile,
    required this.onCross,
    required this.onDispose,
    required this.child,
  });

  final bool isMobile;
  final VoidCallback onCross;
  final VoidCallback onDispose;
  final Widget child;

  @override
  State<_SnapSheetHome> createState() => _SnapSheetHomeState();
}

class _SnapSheetHomeState extends State<_SnapSheetHome> {
  @override
  void dispose() {
    widget.onDispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    if (ViewScope.isMobileOf(context) != widget.isMobile) {
      WidgetsBinding.instance.addPostFrameCallback((_) => widget.onCross());
    }
    return widget.child;
  }
}
