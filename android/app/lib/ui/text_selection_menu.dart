// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'dart:async';

import 'package:diting_android/ui/edit_menu.dart';
import 'package:diting_android/ui/icons/icons.dart';
import 'package:diting_android/ui/l10n.dart';
import 'package:diting_android/ui/popup.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:flutter/foundation.dart' show listEquals;
import 'package:material_ui/material_ui.dart';

/// The selection menu of a text widget in place of the toolbar the platform
/// draws its own way: [EditMenuRoute] beside the selection. The text widget
/// still decides when it shows; this only mirrors that into a route.
class TextSelectionMenu extends StatefulWidget {
  const TextSelectionMenu({
    super.key,
    required this.owner,
    required this.anchors,
    required this.buttonItems,
  });

  static Widget editableText(BuildContext context, EditableTextState state) {
    return TextSelectionMenu(
      owner: state.context,
      anchors: state.contextMenuAnchors,
      buttonItems: state.contextMenuButtonItems,
    );
  }

  final BuildContext owner;
  final TextSelectionToolbarAnchors anchors;
  final List<ContextMenuButtonItem> buttonItems;

  @override
  State<TextSelectionMenu> createState() => _TextSelectionMenuState();
}

class _TextSelectionMenuState extends State<TextSelectionMenu> {
  PopupRoute<void>? _route;
  final _selection = ValueNotifier<Rect>(Rect.zero);
  final _items = ValueNotifier<List<CommonPopupMenuItem>>(const []);

  @override
  void initState() {
    super.initState();
    _scheduleOpen();
  }

  @override
  void didUpdateWidget(TextSelectionMenu oldWidget) {
    super.didUpdateWidget(oldWidget);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) {
        _updateSelection();
      }
    });
    if (_route == null ||
        listEquals(
          _keysOf(widget.buttonItems),
          _keysOf(oldWidget.buttonItems),
        )) {
      return;
    }
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) {
        _updateItems();
      }
    });
  }

  @override
  void dispose() {
    _close();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _selection.dispose();
      _items.dispose();
    });
    super.dispose();
  }

  static List<Object?> _keysOf(List<ContextMenuButtonItem> items) => [
    for (final item in items) (item.kind, item.label),
  ];

  // This runs while the tree builds or unmounts, when nothing may push or pop.
  void _scheduleOpen() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && _route == null) {
        _open();
      }
    });
  }

  void _close() {
    final route = _route;
    if (route == null) {
      return;
    }
    _route = null;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (route.isCurrent) {
        route.navigator!.pop();
      } else if (route.isActive) {
        route.navigator!.removeRoute(route);
      }
    });
  }

  void _updateItems() {
    final items = _menuItems();
    if (items.isEmpty) {
      _close();
    } else {
      _items.value = items;
    }
  }

  List<CommonPopupMenuItem> _menuItems() {
    final localizations = MaterialLocalizations.of(widget.owner);
    return [
      for (final button in widget.buttonItems)
        if (button.onPressed case final onPressed?)
          if (_glyphOf(button.kind) case final glyph?)
            CommonPopupMenuItem(
              glyph: glyph,
              label: button.label ?? _labelOf(localizations, button.kind),
              onPressed: onPressed,
            ),
    ];
  }

  void _open() {
    final owner = widget.owner;
    if (!owner.mounted) {
      return;
    }
    final items = _menuItems();
    final navigator = Navigator.maybeOf(owner);
    final navigatorBox = navigator?.context.findRenderObject();
    if (items.isEmpty || navigator == null || navigatorBox is! RenderBox) {
      return;
    }
    _updateSelection();
    _items.value = items;
    final route = _route = EditMenuRoute(
      barrierLabel: UiLocalizations.of(owner).close,
      elevated: ElevatedSurfaceTheme.isIn(owner),
      items: _items,
      selection: _selection,
    );
    unawaited(
      navigator.push(route).whenComplete(() {
        if (identical(_route, route) && mounted) {
          _route = null;
        }
      }),
    );
  }

  void _updateSelection() {
    final box = Navigator.maybeOf(widget.owner)?.context.findRenderObject();
    if (box is! RenderBox || !box.attached) {
      return;
    }
    final anchors = widget.anchors;
    _selection.value = Rect.fromPoints(
      box.globalToLocal(anchors.primaryAnchor),
      box.globalToLocal(anchors.secondaryAnchor ?? anchors.primaryAnchor),
    );
  }

  @override
  Widget build(BuildContext context) => const SizedBox.shrink();
}

String _labelOf(
  MaterialLocalizations localizations,
  ContextMenuButtonKind kind,
) => switch (kind) {
  ContextMenuButtonKind.cut => localizations.cutButtonLabel,
  ContextMenuButtonKind.copy => localizations.copyButtonLabel,
  ContextMenuButtonKind.paste => localizations.pasteButtonLabel,
  ContextMenuButtonKind.selectAll => localizations.selectAllButtonLabel,
  _ => '',
};

IconData? _glyphOf(ContextMenuButtonKind kind) => switch (kind) {
  ContextMenuButtonKind.cut => TablerIcons.cut,
  ContextMenuButtonKind.copy => TablerIcons.copy,
  ContextMenuButtonKind.paste => TablerIcons.clipboard,
  ContextMenuButtonKind.selectAll => TablerIcons.select_all,
  _ => null,
};
