// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
part of 'focus.dart';

class FocusMovedByKey extends ChangeNotifier implements ValueListenable<bool> {
  FocusMovedByKey._();

  static final instance = FocusMovedByKey._();

  /// Keys that move focus or press a control, but only edit a text field.
  static final _controlKeys = {
    LogicalKeyboardKey.arrowUp,
    LogicalKeyboardKey.arrowDown,
    LogicalKeyboardKey.arrowLeft,
    LogicalKeyboardKey.arrowRight,
    LogicalKeyboardKey.space,
  };

  int _adapters = 0;
  bool _value = false;

  @override
  bool get value => _value;

  set _moved(bool value) {
    if (_value == value) {
      return;
    }
    _value = value;
    notifyListeners();
  }

  void _attach() {
    if (_adapters++ > 0) {
      return;
    }
    HardwareKeyboard.instance.addHandler(_handleKey);
    GestureBinding.instance.pointerRouter.addGlobalRoute(_handlePointer);
  }

  void _detach() {
    if (--_adapters > 0) {
      return;
    }
    HardwareKeyboard.instance.removeHandler(_handleKey);
    GestureBinding.instance.pointerRouter.removeGlobalRoute(_handlePointer);
    _value = false;
  }

  static bool get _editingText =>
      FocusManager.instance.primaryFocus?.context
          ?.findAncestorStateOfType<EditableTextState>() !=
      null;

  bool _handleKey(KeyEvent event) {
    if (_value || event is KeyUpEvent) {
      return false;
    }
    final key = event.logicalKey;
    if (key == LogicalKeyboardKey.tab ||
        remoteSelectKeys.contains(key) ||
        (_controlKeys.contains(key) && !_editingText)) {
      _moved = true;
    }
    return false;
  }

  void _handlePointer(PointerEvent event) {
    if (event is PointerDownEvent) {
      _moved = false;
    }
  }
}
