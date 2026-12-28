// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'package:diting_android/ui/color.dart';
import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/list_leading_space.dart';
import 'package:diting_android/ui/metrics.dart';
import 'package:diting_android/ui/shape.dart';
import 'package:material_ui/material_ui.dart';

/// A glyph filled on a rounded plate, as iOS sets a settings row's icon. A
/// badge is given only a [tone]: it reads the colors from the theme itself,
/// and which tone a glyph takes is [ListLeadingStyle]'s to pick.
class GlyphBadge extends StatelessWidget implements ListLeadingSpace {
  const GlyphBadge({super.key, required this.glyph, required this.tone});

  final IconData glyph;
  final GlyphTone tone;

  @override
  ListLeadingFit leadingFitIn(BuildContext context) =>
      const ListLeadingFit.badge();

  @override
  Widget build(BuildContext context) {
    final (plate, color) = context.colorScheme.glyphFills.of(tone);
    return DecoratedBox(
      decoration: ShapeDecoration(color: plate, shape: AppShape.standard),
      child: SizedBox.square(
        dimension: listBadgeSize,
        child: Center(
          child: Icon(glyph, size: listBadgeGlyphSize, color: color),
        ),
      ),
    );
  }
}
