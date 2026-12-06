import 'package:diting_android/ui/icons/brand_glyph.dart';
import 'package:material_ui/material_ui.dart';

sealed class SiteIcon {
  const SiteIcon();
}

final class TablerSiteIcon extends SiteIcon {
  const TablerSiteIcon(this.icon);

  final IconData icon;
}

final class BrandSiteIcon extends SiteIcon {
  const BrandSiteIcon(this.glyph);

  final BrandGlyph glyph;
}

class SiteIconView extends StatelessWidget {
  const SiteIconView(this.icon, {super.key, this.size, this.color});

  final SiteIcon icon;
  final double? size;
  final Color? color;

  @override
  Widget build(BuildContext context) => switch (icon) {
    TablerSiteIcon(:final icon) => Icon(icon, size: size, color: color),
    BrandSiteIcon(:final glyph) => BrandGlyphIcon(
      glyph,
      size: size,
      color: color,
    ),
  };
}
