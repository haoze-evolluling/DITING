// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'package:diting_android/ui/metrics.dart';
import 'package:material_ui/material_ui.dart';

/// What a row's leading leaves around its visible part: [ink], the bare space
/// on each side of it, and [titleGap], the distance from its visible right
/// edge to the title.
class ListLeadingFit {
  const ListLeadingFit.ink(this.ink) : titleGap = listLeadingTitleGap;

  const ListLeadingFit.lineIcon(this.ink) : titleGap = 14;

  const ListLeadingFit.badge() : ink = 0, titleGap = listBadgeTitleGap;

  final double ink;
  final double titleGap;
}

/// A widget that declares its [ListLeadingFit], such as an app icon with a
/// transparent margin or a plate. A row leading with one hangs it out of its
/// inset by the ink so the visible edge stands on the inset, and starts its
/// title [ListLeadingFit.titleGap] past the visible right edge, so the title
/// moves in by the ink of both sides. Pass such a widget to the row itself: a
/// wrapper hides it. A leading that declares nothing is taken as visible edge
/// to edge, with the default gap.
abstract interface class ListLeadingSpace {
  /// In logical pixels, as drawn under [context], which is the leading's
  /// context in the row: an icon sizes itself by the [IconTheme] there.
  ListLeadingFit leadingFitIn(BuildContext context);
}

const ListLeadingFit listLeadingSolid = ListLeadingFit.ink(0);

ListLeadingFit listLeadingFitOf(Widget? widget, BuildContext context) =>
    switch (widget) {
      final ListLeadingSpace space => space.leadingFitIn(context),
      _ => listLeadingSolid,
    };

/// A line icon that declares the ink its glyph leaves on its grid, so a row
/// hangs it out of its inset and starts its title past the visible edge.
class ListLeadingIcon extends StatelessWidget implements ListLeadingSpace {
  const ListLeadingIcon(
    this.icon, {
    super.key,
    this.size,
    this.color,
    this.fill,
  });

  final IconData icon;
  final double? size;
  final Color? color;
  final double? fill;

  @override
  ListLeadingFit leadingFitIn(BuildContext context) {
    final resolved = size ?? IconTheme.of(context).size ?? 24;
    return ListLeadingFit.ink(listLeadingGlyphInkInset * resolved / 24);
  }

  @override
  Widget build(BuildContext context) =>
      Icon(icon, size: size, color: color, fill: fill);
}
