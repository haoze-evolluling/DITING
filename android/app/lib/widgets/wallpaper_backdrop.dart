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
  static const _firstFrameLimit = Duration(milliseconds: 400);

  bool _scheduled = false;
  bool _firstUpdate = true;
  bool _holdingFirstFrame = false;
  Timer? _restoreTimer;
  Timer? _firstFrameTimer;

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
    if (_firstUpdate) {
      _firstUpdate = false;
      _startFirstUpdate();
      return;
    }
    _scheduleUpdate();
  }

  bool get _shouldHoldFirstFrame {
    final props = ref.read(wallpaperPropsProvider);
    if (!props.enabled || props.file == null || props.file!.isEmpty) {
      return false;
    }
    if (ref.read(wallpaperFrameProvider) != null) return false;
    final media = MediaQuery.maybeOf(context);
    return media != null && !media.size.isEmpty;
  }

  void _startFirstUpdate() {
    if (_shouldHoldFirstFrame) {
      _holdingFirstFrame = true;
      WidgetsBinding.instance.deferFirstFrame();
      _firstFrameTimer = Timer(_firstFrameLimit, _releaseFirstFrame);
    }
    unawaited(_runFirstUpdate());
  }

  Future<void> _runFirstUpdate() async {
    try {
      await _update();
    } finally {
      _releaseFirstFrame();
    }
  }

  void _releaseFirstFrame() {
    _firstFrameTimer?.cancel();
    _firstFrameTimer = null;
    if (!_holdingFirstFrame) return;
    _holdingFirstFrame = false;
    WidgetsBinding.instance.allowFirstFrame();
  }

  void _scheduleUpdate() {
    if (_scheduled) return;
    _scheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _scheduled = false;
      if (mounted) unawaited(_update());
    });
  }

  Future<void> _update() async {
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
    await Future<void>.value();
    if (!mounted) return;
    await ref.read(wallpaperFrameProvider.notifier).update(request);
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
    _releaseFirstFrame();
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
