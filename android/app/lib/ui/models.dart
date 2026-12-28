// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'package:diting_android/ui/popup.dart';
import 'package:flutter/widgets.dart';

const _keep = Object();

@immutable
class IconButtonData {
  const IconButtonData({
    required this.glyph,
    required this.onPressed,
    this.tooltip,
    this.isLoading = false,
    this.isSelected,
    this.selectedGlyph,
    this.menuItems,
  });

  final IconData glyph;
  final VoidCallback? onPressed;
  final String? tooltip;
  final bool isLoading;

  /// Non-null makes the button a toggle that shows this state.
  final bool? isSelected;
  final IconData? selectedGlyph;

  IconData resolveGlyph({IconData? selectedFallback}) =>
      isSelected == true ? selectedGlyph ?? selectedFallback ?? glyph : glyph;

  /// Non-null makes the button open these items as a menu.
  final List<CommonPopupMenuItem> Function()? menuItems;

  IconButtonData copyWith({
    IconData? glyph,
    Object? onPressed = _keep,
    Object? tooltip = _keep,
    bool? isLoading,
    Object? isSelected = _keep,
    Object? selectedGlyph = _keep,
    Object? menuItems = _keep,
  }) {
    return IconButtonData(
      glyph: glyph ?? this.glyph,
      onPressed: onPressed == _keep
          ? this.onPressed
          : onPressed as VoidCallback?,
      tooltip: tooltip == _keep ? this.tooltip : tooltip as String?,
      isLoading: isLoading ?? this.isLoading,
      isSelected: isSelected == _keep ? this.isSelected : isSelected as bool?,
      selectedGlyph: selectedGlyph == _keep
          ? this.selectedGlyph
          : selectedGlyph as IconData?,
      menuItems: menuItems == _keep
          ? this.menuItems
          : menuItems as List<CommonPopupMenuItem> Function()?,
    );
  }

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is IconButtonData &&
          other.glyph == glyph &&
          other.onPressed == onPressed &&
          other.tooltip == tooltip &&
          other.isLoading == isLoading &&
          other.isSelected == isSelected &&
          other.selectedGlyph == selectedGlyph &&
          other.menuItems == menuItems;

  @override
  int get hashCode => Object.hash(
    glyph,
    onPressed,
    tooltip,
    isLoading,
    isSelected,
    selectedGlyph,
    menuItems,
  );
}

@immutable
class AppBarState {
  const AppBarState({this.searchState});

  final AppBarSearchState? searchState;

  AppBarState copyWith({Object? searchState = _keep}) {
    return AppBarState(
      searchState: searchState == _keep
          ? this.searchState
          : searchState as AppBarSearchState?,
    );
  }

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is AppBarState && other.searchState == searchState;

  @override
  int get hashCode => Object.hash(AppBarState, searchState);
}

@immutable
class AppBarSearchState {
  const AppBarSearchState({required this.onSearch, this.query});

  final Function(String) onSearch;
  final String? query;

  AppBarSearchState copyWith({
    Function(String)? onSearch,
    Object? query = _keep,
  }) {
    return AppBarSearchState(
      onSearch: onSearch ?? this.onSearch,
      query: query == _keep ? this.query : query as String?,
    );
  }

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is AppBarSearchState &&
          other.onSearch == onSearch &&
          other.query == query;

  @override
  int get hashCode => Object.hash(onSearch, query);
}
