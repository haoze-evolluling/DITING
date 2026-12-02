// Portions derived from FlClash (https://github.com/chen08209/FlClash), Copyright (c) the FlClash authors, GPL-3.0-or-later.
import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/typography.dart';
import 'package:material_ui/material_ui.dart';

/// The type scale a list reads at: a page's ordinary rows, or the compact
/// scale a detail list of values uses.
enum ListTextScale {
  regular(
    title: AppTextRole.rowTitle,
    subtitle: AppTextRole.supportingText,
    header: AppTextRole.sectionLabel,
  ),
  compact(
    title: AppTextRole.body,
    subtitle: AppTextRole.caption,
    header: AppTextRole.caption,
  );

  const ListTextScale({
    required this.title,
    required this.subtitle,
    required this.header,
  });

  final AppTextRole title;
  final AppTextRole subtitle;
  final AppTextRole header;
}

class ListTextScope extends InheritedWidget {
  const ListTextScope({super.key, required this.scale, required super.child});

  final ListTextScale scale;

  static ListTextScale of(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<ListTextScope>()?.scale ??
      ListTextScale.regular;

  @override
  bool updateShouldNotify(ListTextScope oldWidget) => scale != oldWidget.scale;
}

extension ListTextContext on BuildContext {
  ListTextScale get listTextScale => ListTextScope.of(this);

  TextStyle get listRowTitleStyle =>
      listTextScale.title.of(this).copyWith(color: colorScheme.onSurface);

  /// A value at a row's end, set apart from the row's title.
  TextStyle get listRowValueStyle => listTextScale.title
      .of(this)
      .copyWith(color: colorScheme.onSurfaceVariant);

  TextStyle get listRowSubtitleStyle => listTextScale.subtitle
      .of(this)
      .copyWith(color: colorScheme.onSurfaceVariant);

  TextStyle get listRowHeaderStyle => listTextScale.header.of(this);
}
