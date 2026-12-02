// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'package:diting_android/ui/keyboard_inset_hold.dart';
import 'package:diting_android/ui/shape.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:material_ui/material_ui.dart';

typedef OpenContainerBuilder =
    Widget Function(BuildContext context, VoidCallback close);

/// Opens [openBuilder] out of the pressed tile: the tile's rect grows into the
/// page while the page fades in, and back into the tile as the page closes.
class CommonOpenContainer<T> extends StatefulWidget {
  const CommonOpenContainer({
    super.key,
    required this.closedBuilder,
    required this.openBuilder,
    this.closedColor,
    this.openColor,
    this.closedRadius,
    this.onClosed,
    this.duration = const Duration(milliseconds: 320),
  });

  final Widget Function(BuildContext context, VoidCallback open) closedBuilder;
  final OpenContainerBuilder openBuilder;

  final Color? closedColor;
  final Color? openColor;
  final BorderRadius? closedRadius;
  final ValueChanged<T?>? onClosed;
  final Duration duration;

  @override
  State<CommonOpenContainer<T>> createState() =>
      _CommonOpenContainerState<T>();
}

class _CommonOpenContainerState<T> extends State<CommonOpenContainer<T>> {
  final _closedKey = GlobalKey();

  Future<void> _open() async {
    final box = _closedKey.currentContext?.findRenderObject();
    if (box is! RenderBox || !box.hasSize || !box.attached) {
      return;
    }
    final rect = box.localToGlobal(Offset.zero) & box.size;
    if (rect.isEmpty) {
      return;
    }
    final theme = Theme.of(context);
    final result = await Navigator.of(context).push<T>(
      _OpenContainerRoute<T>(
        closedRect: rect,
        closedRadius: widget.closedRadius ?? AppRadius.standard,
        closedColor: widget.closedColor ?? theme.colorScheme.surface,
        openColor:
            widget.openColor ?? SurfaceLevel.page.colorOf(theme.colorScheme),
        duration: widget.duration,
        builder: (context, close) => widget.openBuilder(context, close),
      ),
    );
    widget.onClosed?.call(result);
  }

  @override
  Widget build(BuildContext context) {
    return KeyedSubtree(
      key: _closedKey,
      child: widget.closedBuilder(context, _open),
    );
  }
}

class _OpenContainerRoute<T> extends PageRoute<T> {
  _OpenContainerRoute({
    required this.closedRect,
    required this.closedRadius,
    required this.closedColor,
    required this.openColor,
    required this.duration,
    required this.builder,
  });

  final Rect closedRect;
  final BorderRadius closedRadius;
  final Color closedColor;
  final Color openColor;
  final Duration duration;
  final OpenContainerBuilder builder;

  @override
  bool get opaque => false;

  @override
  bool get maintainState => true;

  @override
  Color? get barrierColor => null;

  @override
  String? get barrierLabel => null;

  @override
  Duration get transitionDuration => duration;

  @override
  Duration get reverseTransitionDuration => duration;

  @override
  Widget buildPage(
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
  ) {
    return Semantics(
      scopesRoute: true,
      explicitChildNodes: true,
      child: KeyboardInsetHold(
        child: builder(context, () => Navigator.of(context).pop()),
      ),
    );
  }

  @override
  Widget buildTransitions(
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
    Widget child,
  ) {
    final curved = CurvedAnimation(
      parent: animation,
      curve: Curves.easeOutCubic,
      reverseCurve: Curves.easeInCubic,
    );
    return AnimatedBuilder(
      animation: curved,
      builder: (context, child) {
        final t = curved.value;
        final screen = Offset.zero & MediaQuery.sizeOf(context);
        final rect = Rect.lerp(closedRect, screen, t) ?? screen;
        final radius =
            BorderRadius.lerp(closedRadius, BorderRadius.zero, t) ??
            BorderRadius.zero;
        final fill = Color.lerp(closedColor, openColor, t) ?? openColor;
        final direction = Directionality.of(context);
        return Stack(
          fit: StackFit.expand,
          children: [
            Positioned.fromRect(
              rect: rect,
              child: DecoratedBox(
                decoration: ShapeDecoration(
                  color: fill,
                  shape: AppShape.of(radius),
                ),
              ),
            ),
            ClipPath(
              clipper: _GrowingRectClipper(rect, radius, direction),
              child: FadeTransition(opacity: curved, child: child),
            ),
          ],
        );
      },
      child: child,
    );
  }
}

class _GrowingRectClipper extends CustomClipper<Path> {
  const _GrowingRectClipper(this.rect, this.radius, this.direction);

  final Rect rect;
  final BorderRadius radius;
  final TextDirection direction;

  @override
  Path getClip(Size size) {
    final clipped = rect.intersect(Offset.zero & size);
    return Path()..addRRect(radius.resolve(direction).toRRect(clipped));
  }

  @override
  bool shouldReclip(_GrowingRectClipper oldClipper) =>
      oldClipper.rect != rect ||
      oldClipper.radius != radius ||
      oldClipper.direction != direction;
}
