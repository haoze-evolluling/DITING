// Portions derived from Bettbox (https://github.com/appshubcc/Bettbox),
// Copyright (c) the Bettbox authors, GPL-3.0-or-later.
import 'package:diting_android/data/wallpaper/wallpaper_models.dart';
import 'package:diting_android/data/wallpaper/wallpaper_render.dart';
import 'package:material_ui/material_ui.dart';

class PageBackgroundScope extends InheritedWidget {
  const PageBackgroundScope({super.key, this.frame, required super.child});

  final WallpaperFrame? frame;

  bool get isActive => frame != null;

  static PageBackgroundScope? maybeOf(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<PageBackgroundScope>();

  static WallpaperFrame? frameOf(BuildContext context) =>
      maybeOf(context)?.frame;

  static bool isActiveOf(BuildContext context) => frameOf(context) != null;

  static double? opacityOf(BuildContext context) =>
      maybeOf(context)?.frame?.opacity;

  static BorderSide borderSideOf(ColorScheme colorScheme) => BorderSide(
    color: colorScheme.brightness == Brightness.light
        ? colorScheme.surfaceContainerLowest.withValues(alpha: 0.55)
        : colorScheme.onSurface.withValues(alpha: 0.10),
    width: 0.8,
  );

  @override
  bool updateShouldNotify(PageBackgroundScope oldWidget) =>
      oldWidget.frame != frame;
}

class PageCardSurface extends StatelessWidget {
  const PageCardSurface({super.key, required this.frame, required this.child});

  final WallpaperFrame frame;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Stack(
      fit: StackFit.expand,
      children: [
        RepaintBoundary(child: CustomPaint(painter: WallpaperPainter(frame))),
        child,
      ],
    );
  }
}

class WallpaperPainter extends CustomPainter {
  const WallpaperPainter(this.frame);

  final WallpaperFrame frame;

  @override
  void paint(Canvas canvas, Size size) =>
      paintWallpaper(canvas, Offset.zero & size, frame);

  @override
  bool shouldRepaint(WallpaperPainter oldDelegate) =>
      oldDelegate.frame != frame;
}
