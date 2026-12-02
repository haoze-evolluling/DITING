// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.

part of 'banner.dart';

@immutable
class _BannerEntry {
  const _BannerEntry({required this.message, required this.visible});

  final _BannerMessage message;
  final bool visible;

  int get id => message.id;
}

/// Drops straight in from above the screen and rises straight back out, or
/// in a [stacked] column drops into a slot it opens and fades as it closes it.
class _Banner extends StatefulWidget {
  const _Banner({
    super.key,
    required this.visible,
    required this.stacked,
    required this.level,
    required this.top,
    required this.width,
    required this.areaWidth,
    required this.onHidden,
    required this.onDismiss,
    required this.onTap,
    required this.onDragging,
    required this.child,
  });

  final bool visible;
  final bool stacked;
  final BannerLevel level;
  final double top;
  final double width;
  final double areaWidth;
  final VoidCallback onHidden;
  final VoidCallback onDismiss;
  final VoidCallback? onTap;
  final ValueChanged<bool> onDragging;
  final Widget child;

  @override
  State<_Banner> createState() => _BannerState();
}

class _BannerState extends State<_Banner> with TickerProviderStateMixin {
  late final AnimationController _drop;
  late final AnimationController _drag;
  late final AnimationController _fade;
  late final Listenable _motion;
  double _pull = 0;
  bool _dragging = false;

  @override
  void initState() {
    super.initState();
    _drop = AnimationController.unbounded(vsync: this);
    _drag = AnimationController.unbounded(vsync: this);
    _fade = AnimationController(value: 1, duration: _exitDuration, vsync: this);
    _motion = Listenable.merge([_drop, _drag]);
    if (widget.visible) {
      _settle(_drop, from: 0, to: 1);
      return;
    }
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && !widget.visible) {
        widget.onHidden();
      }
    });
  }

  @override
  void didUpdateWidget(covariant _Banner oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.visible != oldWidget.visible && !widget.visible) {
      unawaited(_exit());
    }
  }

  /// A spring stops within its tolerance of the end; this lands on the end.
  void _settle(
    AnimationController controller, {
    required double from,
    required double to,
    double velocity = 0,
  }) {
    controller
        .animateWith(SpringSimulation(_dropSpring, from, to, velocity))
        .then((_) {
          if (mounted) {
            controller.value = to;
          }
        });
  }

  Future<void> _exit() async {
    _drag.stop();
    if (widget.stacked) {
      _fade.animateBack(0, curve: Curves.easeIn);
    }
    await _drop
        .animateTo(0, duration: _exitDuration, curve: Curves.easeIn)
        .orCancel
        .catchError((_) {});
    if (mounted) {
      widget.onHidden();
    }
  }

  double get _height => context.size?.height ?? _bannerMinHeight;

  void _handleDragStart(DragStartDetails details) {
    if (!widget.visible) {
      return;
    }
    _dragging = true;
    _pull = _drag.value;
    _drag.stop();
    widget.onDragging(true);
  }

  void _handleDragUpdate(DragUpdateDetails details) {
    if (!_dragging) {
      return;
    }
    _pull += details.primaryDelta ?? 0;
    _drag.value = _pull <= 0
        ? _pull
        : _pullExtent * (1 - 1 / (_pullCoefficient * _pull / _pullExtent + 1));
  }

  void _handleDragEnd(double velocity) {
    if (!_dragging) {
      return;
    }
    _dragging = false;
    final offset = _drag.value;
    if (velocity <= -_dismissVelocity ||
        offset <= -(widget.top + _height) * _dismissFraction) {
      widget.onDismiss();
      return;
    }
    widget.onDragging(false);
    _settle(_drag, from: offset, to: 0, velocity: velocity);
  }

  @override
  void dispose() {
    _drop.dispose();
    _drag.dispose();
    _fade.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final child = IgnorePointer(
      ignoring: !widget.visible,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: widget.onTap,
        onVerticalDragStart: _handleDragStart,
        onVerticalDragUpdate: _handleDragUpdate,
        onVerticalDragEnd: (details) {
          _handleDragEnd(details.primaryVelocity ?? 0);
        },
        onVerticalDragCancel: () {
          _handleDragEnd(0);
        },
        child: _BannerSurface(level: widget.level, child: widget.child),
      ),
    );
    if (widget.stacked) {
      return AnimatedBuilder(
        animation: _motion,
        builder: (_, child) => Align(
          alignment: widget.visible
              ? Alignment.bottomCenter
              : Alignment.topCenter,
          heightFactor: math.max(0, _drop.value),
          child: Transform.translate(
            offset: Offset(0, _drag.value),
            child: child,
          ),
        ),
        child: FadeTransition(
          opacity: _fade,
          child: Padding(
            padding: const EdgeInsets.only(bottom: _bannerGap),
            child: child,
          ),
        ),
      );
    }
    return AnimatedBuilder(
      animation: _motion,
      builder: (_, child) {
        final drop = _drop.value;
        // Lerps the top from a banner's height above the screen, which is
        // unknown until layout, to its rest.
        return Positioned(
          top: widget.top * drop + _drag.value,
          left: (widget.areaWidth - widget.width) / 2,
          width: widget.width,
          child: FractionalTranslation(
            translation: Offset(0, drop - 1),
            child: child,
          ),
        );
      },
      child: child,
    );
  }
}

class _BannerSurface extends StatelessWidget {
  const _BannerSurface({required this.level, required this.child});

  final BannerLevel level;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final surface = SurfaceLevel.floatingOf(colorScheme);
    final fill = level.fillOf(colorScheme);
    final content = ConstrainedBox(
      constraints: const BoxConstraints(minHeight: _bannerMinHeight),
      child: SurfaceScope(level: surface, child: child),
    );
    if (LiquidGlassScope.of(context)) {
      return ClipRSuperellipse(
        borderRadius: AppRadius.standard,
        child: LiquidGlass(
          style: LiquidGlassStyle.banner(colorScheme, fill: fill),
          shadows: [
            BoxShadow(
              color: colorScheme.shadow.withValues(alpha: 0.04),
              blurRadius: 10,
              offset: const Offset(0, 2),
            ),
          ],
          child: content,
        ),
      );
    }
    return Material(
      color: fill ?? surface.colorOf(colorScheme),
      shadowColor: colorScheme.shadow.withValues(alpha: 0.6),
      elevation: 3,
      shape: AppShape.standard,
      clipBehavior: Clip.antiAlias,
      child: content,
    );
  }
}

class _BannerContent extends StatelessWidget {
  const _BannerContent({required this.message});

  final _BannerMessage message;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 12),
      child: Align(
        alignment: AlignmentDirectional.centerStart,
        child: Text(
          message.text,
          maxLines: 3,
          style: AppTextRole.bodyStrong
              .of(context)
              .copyWith(color: message.level.contentOf(context.colorScheme)),
          overflow: TextOverflow.ellipsis,
        ),
      ),
    );
  }
}
