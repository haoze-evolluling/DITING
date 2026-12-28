// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'package:diting_android/ui/color.dart';
import 'package:diting_android/ui/glyph_badge.dart';
import 'package:diting_android/ui/list_leading_space.dart';
import 'package:diting_android/ui/metrics.dart';
import 'package:material_ui/material_ui.dart';

/// A glyph's own color, fill or size takes precedence over [toneOf].
class ListLeadingStyle extends InheritedWidget {
  const ListLeadingStyle({super.key, this.toneOf, required super.child});

  final GlyphTone Function(IconData glyph)? toneOf;

  static ListLeadingStyle? maybeOf(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<ListLeadingStyle>();

  Widget? apply(Widget? leading, {BuildContext? itemContext}) {
    if (leading case Icon(
      icon: final glyph?,
      color: null,
      size: null,
      fill: null,
    )) {
      final toneOf = this.toneOf;
      if (toneOf != null) return GlyphBadge(glyph: glyph, tone: toneOf(glyph));
      if (itemContext != null &&
          leading.runtimeType == Icon &&
          (IconTheme.of(itemContext).fill ?? 0) == 0) {
        return _ItemLineIcon(glyph, key: leading.key);
      }
    }
    return leading;
  }

  @override
  bool updateShouldNotify(ListLeadingStyle oldWidget) =>
      toneOf != oldWidget.toneOf;
}

class _ItemLineIcon extends Icon implements ListLeadingSpace {
  const _ItemLineIcon(super.icon, {super.key}) : super(size: 22, fill: 0);

  @override
  ListLeadingFit leadingFitIn(BuildContext context) => ListLeadingFit.lineIcon(
    listLeadingGlyphInkInset * (size ?? 22) / 24,
  );
}
