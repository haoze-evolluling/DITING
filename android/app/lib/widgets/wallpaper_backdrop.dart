// Portions derived from Bettbox (https://github.com/appshubcc/Bettbox),
// Copyright (c) the Bettbox authors, GPL-3.0-or-later.
import 'dart:async';

import 'package:diting_android/data/wallpaper/wallpaper_models.dart';
import 'package:diting_android/data/wallpaper/wallpaper_render.dart';
import 'package:diting_android/state/wallpaper_providers.dart';
import 'package:diting_android/ui/context.dart';
import 'package:diting_android/ui/page_background.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class WallpaperHost extends ConsumerStatefulWidget {
  const WallpaperHost({super.key, required this.child});

  final Widget child;

  @override
  ConsumerState<WallpaperHost> createState() => _WallpaperHostState();
}

class _WallpaperHostState extends ConsumerState<WallpaperHost>
    with WidgetsBindingObserver {
  bool _scheduled = false;
  Timer? _restoreTimer;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    ref.listenManual(wallpaperPropsProvider, (_, _) => _scheduleUpdate());
    unawaited(ref.read(wallpaperPropsProvider.notifier).migrateLegacy());
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    MediaQuery.maybeOf(context);
    Theme.of(context);
    _scheduleUpdate();
  }

  void _scheduleUpdate() {
    if (_scheduled) return;
    _scheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _scheduled = false;
      if (mounted) _update();
    });
  }

  void _update() {
    final props = ref.read(wallpaperPropsProvider);
    final media = MediaQuery.maybeOf(context);
    final enabled = props.enabled && props.file != null;
    WallpaperRequest? request;
    if (enabled && media != null) {
      request = (
        props: props,
        scheme: Theme.of(context).colorScheme,
        size: wallpaperAreaOf(media.size),
        ratio: media.devicePixelRatio,
        head: wallpaperHeadOf(media.size, media.viewPadding.top),
        blend: 0,
      );
    }
    unawaited(ref.read(wallpaperFrameProvider.notifier).update(request));
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    final reduced = state != AppLifecycleState.resumed;
    unawaited(ref.read(wallpaperFrameProvider.notifier).setReduced(reduced));
    if (!reduced) _scheduleUpdate();
  }

  @override
  void didHaveMemoryPressure() {
    unawaited(ref.read(wallpaperFrameProvider.notifier).setReduced(true));
    _restoreTimer?.cancel();
    _restoreTimer = Timer(const Duration(seconds: 4), () {
      if (!mounted) return;
      final state = WidgetsBinding.instance.lifecycleState;
      if (state != null && state != AppLifecycleState.resumed) return;
      unawaited(ref.read(wallpaperFrameProvider.notifier).setReduced(false));
    });
  }

  @override
  void dispose() {
    _restoreTimer?.cancel();
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.child;
}

class WallpaperBackdrop extends ConsumerWidget {
  const WallpaperBackdrop({super.key, required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final frame = ref.watch(wallpaperFrameProvider);
    return PageBackgroundScope(
      frame: frame,
      child: Stack(
        fit: StackFit.expand,
        children: [
          if (frame != null)
            RepaintBoundary(
              child: CustomPaint(painter: WallpaperPainter(frame)),
            )
          else
            ColoredBox(color: SurfaceLevel.page.colorOf(context.colorScheme)),
          child,
        ],
      ),
    );
  }
}
