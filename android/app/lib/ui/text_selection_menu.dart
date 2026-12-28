// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'dart:async';

import 'package:diting_android/ui/edit_menu.dart';
import 'package:diting_android/ui/icons/icons.dart';
import 'package:diting_android/ui/l10n.dart';
import 'package:diting_android/ui/popup.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:flutter/foundation.dart' show defaultTargetPlatform;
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

typedef _Item = ({IconData glyph, String label});
typedef _Action = ({_Item item, VoidCallback run});

class _TextSelectionMenuState extends State<TextSelectionMenu> {
  // Kept by owner, as SelectableRegion answers a pick with a new menu widget.
  static final _closing = Expando<EditMenuRoute>();

  PopupRoute<void>? _route;
  ValueNotifier<Rect>? _selection;
  ValueNotifier<List<CommonPopupMenuItem>>? _items;

  @override
  void initState() {
    super.initState();
    _scheduleOpen();
  }

  @override
  Widget build(BuildContext context) {
    if (_route case final route?) {
      final actions = _actions();
      if (actions.isEmpty) {
        _close();
      } else {
        WidgetsBinding.instance.addPostFrameCallback((_) {
          if (mounted && identical(_route, route)) {
            _updateSelection();
            _updateItems(actions);
          }
        });
      }
    }
    return const SizedBox.shrink();
  }

  void _updateItems(List<_Action> actions) {
    final items = _items!;
    final shown = items.value;
    if (actions.length == shown.length &&
        shown.indexed.every((entry) {
          final (index, item) = entry;
          return actions[index].item == (glyph: item.glyph, label: item.label);
        })) {
      return;
    }
    items.value = _menuItems(actions);
  }

  @override
  void dispose() {
    _close();
    super.dispose();
  }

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

  VoidCallback _reselecting(VoidCallback select) {
    if (_isDesktopPlatform) {
      return select;
    }
    return () {
      if (_route case final EditMenuRoute route) {
        _closing[widget.owner] = route;
      }
      _close();
      select();
      _scheduleOpen();
    };
  }

  List<_Action> _actions() {
    final localizations = MaterialLocalizations.of(widget.owner);
    final selectLabel = UiLocalizations.of(widget.owner).select;
    _Action action(IconData glyph, String label, VoidCallback run) =>
        (item: (glyph: glyph, label: label), run: run);
    return [
      for (final button in widget.buttonItems)
        if (button.onPressed case final run?)
          if (_glyphOf(button.kind, button.label, selectLabel)
              case final glyph?)
            action(
              glyph,
              button.label ?? _labelOf(localizations, button.kind),
              switch (button.kind) {
                ContextMenuButtonKind.selectAll => _reselecting(run),
                ContextMenuButtonKind.custom when button.label == selectLabel =>
                  _reselecting(run),
                _ => run,
              },
            ),
    ];
  }

  void _invoke(int index, _Item item) {
    if (!mounted) {
      return;
    }
    final current = _actions().elementAtOrNull(index);
    if (current != null && current.item == item) {
      current.run();
    }
  }

  List<CommonPopupMenuItem> _menuItems(List<_Action> actions) => [
    for (final (index, (:item, run: _)) in actions.indexed)
      CommonPopupMenuItem(
        glyph: item.glyph,
        label: item.label,
        onPressed: () => _invoke(index, item),
      ),
  ];

  void _open() {
    final owner = widget.owner;
    if (!owner.mounted) {
      return;
    }
    final items = _menuItems(_actions());
    final navigator = Navigator.maybeOf(owner);
    final navigatorBox = navigator?.context.findRenderObject();
    if (items.isEmpty || navigator == null || navigatorBox is! RenderBox) {
      return;
    }
    final shown = _items = ValueNotifier(items);
    final route = _route = _isDesktopPlatform
        ? _popupRoute(navigatorBox, shown)
        : _editMenuRoute(shown);
    unawaited(route.completed.whenComplete(shown.dispose));
    unawaited(navigator.push(route).whenComplete(() => _handlePopped(route)));
  }

  EditMenuRoute _editMenuRoute(ValueNotifier<List<CommonPopupMenuItem>> shown) {
    final owner = widget.owner;
    final selection = _selection = ValueNotifier(_anchorRect() ?? Rect.zero);
    final route = EditMenuRoute(
      barrierLabel: UiLocalizations.of(owner).close,
      elevated: ElevatedSurfaceTheme.isIn(owner),
      follows: _closing[owner] != null,
      items: shown,
      selection: selection,
    );
    unawaited(
      route.completed.whenComplete(() {
        if (identical(_closing[owner], route)) {
          _closing[owner] = null;
        }
        selection.dispose();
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
    ValueNotifier<List<CommonPopupMenuItem>> shown,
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
        child: TextFieldTapRegion(
          child: ValueListenableBuilder(
            valueListenable: shown,
            builder: (_, items, _) =>
                CommonPopupMenu(key: ObjectKey(items), items: items),
          ),
        ),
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
