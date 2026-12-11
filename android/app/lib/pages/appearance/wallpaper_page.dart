// Portions derived from Bettbox (https://github.com/appshubcc/Bettbox),
// Copyright (c) the Bettbox authors, GPL-3.0-or-later.
library;

import 'dart:async';
import 'dart:io';
import 'dart:math' as math;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/wallpaper/wallpaper_models.dart';
import 'package:diting_android/data/wallpaper/wallpaper_render.dart';
import 'package:diting_android/data/wallpaper/wallpaper_storage.dart';
import 'package:diting_android/state/wallpaper_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_snack.dart';
import 'package:diting_android/widgets/confirm_dialog.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:path/path.dart' as p;

part 'wallpaper_controls.dart';
part 'wallpaper_gallery.dart';

class ThemeBackgroundPage extends ConsumerStatefulWidget {
  const ThemeBackgroundPage({super.key});

  @override
  ConsumerState<ThemeBackgroundPage> createState() =>
      _ThemeBackgroundPageState();
}

class _ThemeBackgroundPageState extends ConsumerState<ThemeBackgroundPage> {
  static const _previewArea = 512 * 512.0;

  final _pictures = <(double, double), WallpaperPicture>{};
  final _frames =
      <WallpaperEffect, (WallpaperPicture, WallpaperRequest, WallpaperFrame)>{};
  String? _pictureFile;
  Size _pictureBounds = Size.zero;
  bool _loading = false;

  @override
  void dispose() {
    _disposePictures(immediate: true);
    super.dispose();
  }

  void _disposePictures({bool immediate = false}) {
    final images = [for (final picture in _pictures.values) picture.image];
    _pictures.clear();
    _frames.clear();
    if (images.isEmpty) return;
    if (immediate) {
      for (final image in images) {
        image.dispose();
      }
      return;
    }
    WidgetsBinding.instance.addPostFrameCallback((_) {
      for (final image in images) {
        image.dispose();
      }
    });
  }

  void _schedulePictures() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      _maybeLoad();
    });
  }

  void _maybeLoad() {
    final file = ref.read(wallpaperPropsProvider).file;
    final media = MediaQuery.maybeOf(context);
    if (file == null || file.isEmpty || media == null) {
      if (_pictureFile != null) {
        setState(() {
          _pictureFile = null;
          _disposePictures();
        });
      }
      return;
    }
    final ratio = wallpaperAreaOf(media.size).aspectRatio;
    final bounds = Size(
      math.sqrt(_previewArea * ratio),
      math.sqrt(_previewArea / ratio),
    );
    if (_loading || (file == _pictureFile && bounds == _pictureBounds)) return;
    unawaited(_loadPictures(file, bounds));
  }

  Future<void> _loadPictures(String file, Size bounds) async {
    _loading = true;
    if (file != _pictureFile || bounds != _pictureBounds) {
      setState(() {
        _pictureFile = file;
        _pictureBounds = bounds;
        _disposePictures();
      });
    }
    try {
      final dir = await ref.read(wallpaperDirectoryProvider.future);
      if (dir == null || !mounted) return;
      if (file != ref.read(wallpaperPropsProvider).file) return;
      final path = p.join(dir, file);
      for (final effect in WallpaperEffect.values) {
        final key = (effect.blur, effect.saturation);
        if (_pictures.containsKey(key)) continue;
        try {
          final picture = await prepareWallpaper((
            path: path,
            blur: effect.blur,
            saturation: effect.saturation,
            bounds: bounds,
            crop: false,
            focus: const Offset(0.5, 0.5),
          ));
          if (!mounted || file != ref.read(wallpaperPropsProvider).file) {
            picture.image.dispose();
            return;
          }
          setState(() => _pictures[key] = picture);
        } catch (_) {}
      }
    } finally {
      _loading = false;
    }
  }

  WallpaperFrame? _frameOf(WallpaperEffect effect, WallpaperProps props) {
    final picture = _pictures[(effect.blur, effect.saturation)];
    if (picture == null) return null;
    final media = MediaQuery.of(context);
    final request = (
      props: props.copyWith(effect: effect),
      scheme: Theme.of(context).colorScheme,
      size: wallpaperAreaOf(media.size),
      ratio: media.devicePixelRatio,
      head: wallpaperHeadOf(media.size, media.viewPadding.top),
      blend: 0.0,
    );
    final cached = _frames[effect];
    if (cached != null && cached.$1 == picture && cached.$2 == request) {
      return cached.$3;
    }
    final frame = layoutWallpaper(picture, request);
    _frames[effect] = (picture, request, frame);
    return frame;
  }

  WallpaperPicture? get _focusPicture => _pictures[(0.0, 1.0)];

  Future<void> _add(BuildContext context) async {
    final props = ref.read(wallpaperPropsProvider);
    if (props.files.length >= maxWallpaperImages) {
      showAppSnack(
        context,
        context.l10n.backgroundGalleryLimit(maxWallpaperImages),
        duration: const Duration(milliseconds: 2200),
      );
      return;
    }
    final result = await ref.read(wallpaperPropsProvider.notifier).pickAndAdd();
    if (!context.mounted) return;
    if (result.status == WallpaperImportStatus.failed) {
      showAppSnack(
        context,
        context.l10n.backgroundImportFailed,
        duration: const Duration(milliseconds: 2200),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final props = ref.watch(wallpaperPropsProvider);
    final notifier = ref.read(wallpaperPropsProvider.notifier);
    final l10n = context.l10n;
    final hasImages = props.files.isNotEmpty;
    final brightness = Theme.of(context).brightness;
    _schedulePictures();
    final frame = _frameOf(props.effect, props);
    final focusPicture = _focusPicture;
    final media = MediaQuery.of(context);
    final area = wallpaperAreaOf(media.size);
    final focusVisible = focusPicture != null && _isCropped(focusPicture, area);
    return CommonScaffold(
      title: l10n.backgroundTitle,
      actions: [
        if (props.isAdjusted)
          IconButton(
            onPressed: notifier.resetLook,
            tooltip: l10n.backgroundResetAuto,
            icon: const Icon(TablerIcons.restore),
          ),
      ],
      body: PageBody(
        children: [
          generateSection(
            title: l10n.backgroundSection,
            footer: l10n.backgroundFooter,
            items: [
              ListItem.toggle(
                title: Text(l10n.backgroundEnable),
                subtitle: Text(
                  hasImages
                      ? l10n.backgroundBehindPages
                      : l10n.backgroundPickFirst,
                ),
                leading: const Icon(TablerIcons.photo),
                value: props.enabled,
                onChanged: hasImages ? notifier.setEnabled : null,
              ),
              WallpaperGalleryRow(onOpen: () => showWallpaperGallery(context)),
            ],
          ),
          if (!hasImages)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
              child: NullStatus(
                illustration: NullStatusIllustration.data,
                label: l10n.backgroundEmpty,
                description: l10n.backgroundEmptyDescription,
                action: FilledButton.tonalIcon(
                  onPressed: () => _add(context),
                  icon: const Icon(TablerIcons.photo_plus, size: 18),
                  label: Text(l10n.backgroundAddImage),
                ),
              ),
            )
          else ...[
            if (_pictures.isEmpty)
              const Padding(
                padding: EdgeInsets.symmetric(vertical: 32),
                child: Center(child: CommonCircleLoading()),
              )
            else
              _WallpaperSection(
                title: l10n.backgroundEffectSection,
                footer: l10n.backgroundEffectFooter,
                child: WallpaperEffectPicker(
                  selected: props.effect,
                  frameOf: (effect) => _frameOf(effect, props),
                  onSelected: notifier.setEffect,
                ),
              ),
            if (focusVisible)
              _WallpaperSection(
                title: l10n.backgroundFocusSection,
                footer: l10n.backgroundFocusHint,
                child: WallpaperFocusEditor(
                  picture: focusPicture,
                  target: area,
                  focus: props.focus,
                  onChanged: notifier.setFocus,
                ),
              ),
            generateSection(
              title: l10n.backgroundAdjustSection,
              items: [
                WallpaperSliderRow(
                  label: l10n.backgroundFade,
                  value: props.fadeOf(brightness),
                  isCustom: props.fade != null,
                  onChanged: notifier.setFade,
                ),
                WallpaperSliderRow(
                  label: l10n.backgroundTitleFade,
                  value: props.title ?? frame?.title ?? 0,
                  isCustom: props.title != null,
                  onChanged: notifier.setTitle,
                ),
                WallpaperSliderRow(
                  label: l10n.backgroundBlurValue,
                  value: props.blurValue,
                  max: maxWallpaperBlur,
                  divisions: maxWallpaperBlur.round(),
                  isCustom: props.blur != null,
                  formatValue: (value) => '${value.round()}',
                  onChanged: notifier.setBlur,
                ),
              ],
            ),
            generateSection(
              title: l10n.backgroundOpacitySection,
              footer: l10n.backgroundOpacityFooter,
              items: [
                WallpaperSliderRow(
                  label: l10n.backgroundCardOpacity,
                  value: frame?.opacity ?? props.opacity ?? 0.82,
                  min: props.legible ? minWallpaperOpacity : 0,
                  isCustom: props.opacity != null,
                  onChanged: notifier.setOpacity,
                ),
              ],
            ),
            generateSection(
              items: [
                ListItem.toggle(
                  title: Text(l10n.backgroundLegible),
                  subtitle: Text(l10n.backgroundLegibleSubtitle),
                  leading: const Icon(TablerIcons.eye),
                  value: props.legible,
                  onChanged: notifier.setLegible,
                ),
                ListItem.toggle(
                  title: Text(l10n.backgroundSeparate),
                  subtitle: Text(l10n.backgroundSeparateSubtitle),
                  leading: const Icon(TablerIcons.photo_cog),
                  value: props.separate,
                  onChanged: notifier.setSeparate,
                ),
              ],
            ),
            generateSection(
              items: [
                ListItem(
                  leading: const Icon(TablerIcons.photo_off),
                  title: Text(l10n.backgroundHide),
                  subtitle: Text(l10n.backgroundHideSubtitle),
                  onTap: notifier.hideCurrent,
                ),
              ],
            ),
          ],
        ],
      ),
    );
  }
}

bool _isCropped(WallpaperPicture picture, Size target) {
  final view = wallpaperSourceRect(
    picture.sourceSize,
    target,
    const Offset(0.5, 0.5),
  );
  final full = picture.sourceSize.width * picture.sourceSize.height;
  return view.width * view.height < full * 0.97;
}
