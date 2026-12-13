// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'dart:async';

import 'package:diting_android/ui/edit_menu.dart';
import 'package:diting_android/ui/icons/icons.dart';
import 'package:diting_android/ui/l10n.dart';
import 'package:diting_android/ui/popup.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:flutter/foundation.dart' show defaultTargetPlatform, listEquals;
import 'package:material_ui/material_ui.dart';

bool get _isDesktopPlatform => switch (defaultTargetPlatform) {
  TargetPlatform.macOS ||
  TargetPlatform.linux ||
  TargetPlatform.windows => true,
  TargetPlatform.android ||
  TargetPlatform.iOS ||
  TargetPlatform.fuchsia => false,
};

class TextSelectionMenu extends StatefulWidget {
  const TextSelectionMenu({
    super.key,
    required this.owner,
    required this.anchors,
    required this.buttonItems,
  });

  static Widget editableText(BuildContext context, EditableTextState state) {
    final value = state.textEditingValue;
    final selection = value.selection;
    final field = state.widget;
    final canSelectAll =
        field.enableInteractiveSelection &&
        !(field.readOnly && field.obscureText) &&
        value.text.isNotEmpty &&
        !(selection.start == 0 && selection.end == value.text.length);
    return TextSelectionMenu(
      owner: state.context,
      anchors: state.contextMenuAnchors,
      buttonItems: [
        for (final item in state.contextMenuButtonItems)
          if (item.kind != ContextMenuButtonKind.selectAll) item,
        if (!_isDesktopPlatform &&
            selection.isCollapsed &&
            canSelectAll &&
            !field.obscureText)
          ContextMenuButtonItem(
            label: UiLocalizations.of(context).select,
            onPressed: () => _selectWord(state),
          ),
        if (canSelectAll)
          ContextMenuButtonItem(
            kind: ContextMenuButtonKind.selectAll,
            onPressed: () => state.selectAll(SelectionChangedCause.toolbar),
          ),
      ],
    );
  }

  static void _selectWord(EditableTextState state) {
    final value = state.textEditingValue;
    final word = state.renderEditable.getWordBoundary(value.selection.base);
    state.userUpdateTextEditingValue(
      value.copyWith(
        selection: TextSelection(
          baseOffset: word.start,
          extentOffset: word.end,
        ),
      ),
      SelectionChangedCause.toolbar,
    );
  }

  static Widget selectableRegion(
    BuildContext context,
    SelectableRegionState state,
  ) {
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
  static final _reselected = Expando<bool>();

  PopupRoute<void>? _route;

  ValueNotifier<Rect>? _selection;
  ValueNotifier<List<CommonPopupMenuItem>>? _items;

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
    if (_route is EditMenuRoute) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) {
          _updateItems();
        }
      });
      return;
    }
    _close();
    _scheduleOpen();
  }

  @override
  void dispose() {
    _close();
    super.dispose();
  }

  static List<Object?> _keysOf(List<ContextMenuButtonItem> items) => [
    for (final item in items) (item.kind, item.label),
  ];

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
    _selection = null;
    _items = null;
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
      _items?.value = items;
    }
  }

  VoidCallback _reselecting(VoidCallback select) {
    if (_isDesktopPlatform) {
      return select;
    }
    return () {
      _reselected[widget.owner] = true;
      _close();
      select();
      _scheduleOpen();
    };
  }

  List<CommonPopupMenuItem> _menuItems() {
    final localizations = MaterialLocalizations.of(widget.owner);
    final selectLabel = UiLocalizations.of(widget.owner).select;
    VoidCallback actionOf(
      ContextMenuButtonItem button,
      VoidCallback onPressed,
    ) => switch (button.kind) {
      ContextMenuButtonKind.selectAll => _reselecting(onPressed),
      ContextMenuButtonKind.custom when button.label == selectLabel =>
        _reselecting(onPressed),
      _ => onPressed,
    };
    return [
      for (final button in widget.buttonItems)
        if (button.onPressed case final onPressed?)
          if (_glyphOf(button.kind, button.label, selectLabel)
              case final glyph?)
            CommonPopupMenuItem(
              glyph: glyph,
              label: button.label ?? _labelOf(localizations, button.kind),
              onPressed: actionOf(button, onPressed),
            ),
    ];
  }

  void _open() {
    final owner = widget.owner;
    if (!owner.mounted) {
      return;
    }
    final follows = _reselected[owner] ?? false;
    _reselected[owner] = null;
    final items = _menuItems();
    final navigator = Navigator.maybeOf(owner);
    final navigatorBox = navigator?.context.findRenderObject();
    if (items.isEmpty || navigator == null || navigatorBox is! RenderBox) {
      return;
    }
    final route = _route = _isDesktopPlatform
        ? _popupRoute(navigatorBox, items)
        : _editMenuRoute(navigatorBox, items, follows: follows);
    unawaited(navigator.push(route).whenComplete(() => _handlePopped(route)));
  }

  PopupRoute<void> _editMenuRoute(
    RenderBox navigatorBox,
    List<CommonPopupMenuItem> items, {
    required bool follows,
  }) {
    final selection = _selection = ValueNotifier(_anchorRect() ?? Rect.zero);
    final shown = _items = ValueNotifier(items);
    final route = EditMenuRoute(
      barrierLabel: UiLocalizations.of(widget.owner).close,
      elevated: ElevatedSurfaceTheme.isIn(widget.owner),
      follows: follows,
      items: shown,
      selection: selection,
    );
    unawaited(
      route.completed.whenComplete(() {
        selection.dispose();
        shown.dispose();
      }),
    );
    return route;
  }

  Rect? _anchorRect() {
    final box = Navigator.maybeOf(widget.owner)?.context.findRenderObject();
    if (box is! RenderBox || !box.attached) {
      return null;
    }
    final anchors = widget.anchors;
    return Rect.fromPoints(
      box.globalToLocal(anchors.primaryAnchor),
      box.globalToLocal(anchors.secondaryAnchor ?? anchors.primaryAnchor),
    );
  }

  void _updateSelection() {
    final rect = _anchorRect();
    if (rect != null) {
      _selection?.value = rect;
    }
  }

  PopupRoute<void> _popupRoute(
    RenderBox navigatorBox,
    List<CommonPopupMenuItem> items,
  ) {
    Rect anchor() {
      return navigatorBox.globalToLocal(widget.anchors.primaryAnchor) &
          Size.zero;
    }

    final secondary = widget.anchors.secondaryAnchor;
    return CommonPopupRoute<void>(
      barrierLabel: UiLocalizations.of(widget.owner).close,
      placement: PopupPlacement.belowPoint,
      modal: false,
      elevated: ElevatedSurfaceTheme.isIn(widget.owner),
      anchorOf: anchor,
      avoid: secondary == null
          ? null
          : Rect.fromPoints(
              anchor().topLeft,
              navigatorBox.globalToLocal(secondary),
            ),
      builder: (_) => TapRegion(
        groupId: SelectableRegion,
        child: TextFieldTapRegion(child: CommonPopupMenu(items: items)),
      ),
    );
  }

  void _handlePopped(PopupRoute<void> route) {
    if (!identical(_route, route) || !mounted) {
      return;
    }
    _route = null;
    ContextMenuController.removeAny();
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

IconData? _glyphOf(
  ContextMenuButtonKind kind,
  String? label,
  String selectLabel,
) => switch (kind) {
  ContextMenuButtonKind.cut => TablerIcons.cut,
  ContextMenuButtonKind.copy => TablerIcons.copy,
  ContextMenuButtonKind.paste => TablerIcons.clipboard,
  ContextMenuButtonKind.selectAll => TablerIcons.select_all,
  ContextMenuButtonKind.custom when label == selectLabel =>
    TablerIcons.select_all,
  _ => null,
};
