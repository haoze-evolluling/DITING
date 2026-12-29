// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:math' as math;
import 'dart:ui' show ImageFilter, lerpDouble;

import 'package:diting_android/ui/support/iterable.dart';
import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/icons/icons.dart';
import 'package:diting_android/ui/focus.dart';
import 'package:diting_android/ui/l10n.dart';
import 'package:diting_android/ui/metrics.dart';
import 'package:diting_android/ui/models.dart';
import 'package:diting_android/ui/motion.dart';
import 'package:diting_android/ui/page_background.dart';
import 'package:diting_android/ui/pop_scope.dart';
import 'package:diting_android/ui/press_region.dart';
import 'package:diting_android/ui/shape.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:diting_android/ui/typography.dart';
import 'package:diting_android/ui/view_scope.dart';
import 'package:material_ui/material_ui.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/physics.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';

import 'bar_item_presence.dart';
import 'builder.dart';
import 'button.dart';
import 'chip.dart';
import 'dialog.dart';
import 'goo.dart';
import 'inherited.dart';
import 'linear_progress.dart';
import 'liquid_glass.dart';
import 'loading.dart';
import 'navigation_dock.dart';
import 'popup.dart';
import 'search_field.dart';
import 'sheet.dart';
import 'sheet_header.dart';
import 'sheet_navigator.dart';
import 'sortable.dart';
part 'scaffold_state.dart';
part 'scaffold_layout.dart';
part 'scaffold_actions.dart';
part 'scaffold_sheet.dart';
part 'scaffold_build.dart';
part 'scaffold_search.dart';
part 'scaffold_search_motion.dart';
part 'scaffold_app_bar.dart';

typedef OnKeywordsUpdateCallback = void Function(List<String> keywords);

typedef AppBarSearchStateBuilder = AppBarSearchState? Function(
  AppBarSearchState? state,
);

class CommonScaffold extends StatefulWidget {
  final Widget body;
  final Color? backgroundColor;
  final String? title;
  final Widget? titleWidget;
  final List<CommonPopupMenuItem> titleMenuItems;
  final bool isLoading;
  final List<Widget>? actions;

  final IconButtonData? primaryAction;

  final List<IconButtonData> iconActions;
  final List<CommonPopupMenuItem> menuItems;

  final IconButtonData? confirmationAction;

  final bool searchInBar;
  final AppBarSearchState? searchState;
  final List<IconButtonData> searchActions;

  final List<IconButtonData> selectionActions;
  final OnKeywordsUpdateCallback? onKeywordsUpdate;
  final bool? resizeToAvoidBottomInset;
  final VoidCallback? backAction;

  final bool canSort;

  const CommonScaffold({
    super.key,
    required this.body,
    this.backgroundColor,
    this.title,
    this.titleWidget,
    this.titleMenuItems = const [],
    this.actions,
    this.backAction,
    this.isLoading = false,
    this.searchState,
    this.searchActions = const [],
    this.selectionActions = const [],
    this.primaryAction,
    this.iconActions = const [],
    this.menuItems = const [],
    this.confirmationAction,
    this.searchInBar = false,
    this.onKeywordsUpdate,
    this.resizeToAvoidBottomInset,
    this.canSort = false,
  });

  @override
  State<CommonScaffold> createState() => CommonScaffoldState();
}
