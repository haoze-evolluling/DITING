// Portions derived from Bettbox (https://github.com/appshubcc/Bettbox),
// Copyright (c) the Bettbox authors, GPL-3.0-or-later.
import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:ui' show Offset;

import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/data/wallpaper/wallpaper_models.dart';
import 'package:diting_android/data/wallpaper/wallpaper_render.dart';
import 'package:diting_android/data/wallpaper/wallpaper_storage.dart';
import 'package:diting_android/state/settings_providers.dart';
import 'package:flutter/scheduler.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:path/path.dart' as p;

final wallpaperStoreProvider = Provider<WallpaperStore>(
  (ref) => WallpaperStore(ref.watch(backgroundBridgeProvider)),
);

final wallpaperDirectoryProvider = FutureProvider<String?>(
  (ref) => ref.watch(wallpaperStoreProvider).directory(),
);

class WallpaperSettingsNotifier extends Notifier<WallpaperProps> {
  bool _migrating = false;

  @override
  WallpaperProps build() {
    final settings = ref.read(legacySettingsProvider);
    final props = _parse(settings.wallpaperPropsRaw);
    if (props != null) return props;
    final legacyHasImages =
        settings.customBackgroundUris.isNotEmpty ||
        (settings.customBackgroundUri?.trim().isNotEmpty ?? false);
    return WallpaperProps(
      enabled: legacyHasImages && settings.customBackgroundEnabled,
    );
  }

  static WallpaperProps? _parse(String? raw) {
    if (raw == null || raw.trim().isEmpty) return null;
    try {
      final decoded = jsonDecode(raw);
      if (decoded is! Map) return null;
      return WallpaperProps.fromJson(decoded);
    } on FormatException {
      return null;
    }
  }

  void _commit(WallpaperProps next) {
    if (next == state) return;
    state = next;
    _settings().setWallpaperPropsRaw(jsonEncode(next.toJson()));
  }

  LegacySettings _settings() => ref.read(legacySettingsProvider);

  Future<void> migrateLegacy() async {
    if (_migrating) return;
    final settings = _settings();
    if (settings.wallpaperLegacyMigrated) return;
    if (_parse(settings.wallpaperPropsRaw) != null) {
      settings.setWallpaperLegacyMigrated(true);
      return;
    }
    final uris = <String>[
      for (final uri in settings.customBackgroundUris)
        if (uri.trim().isNotEmpty) uri,
    ];
    final current = settings.customBackgroundUri?.trim();
    if (current != null && current.isNotEmpty && !uris.contains(current)) {
      uris.add(current);
    }
    if (uris.isEmpty) {
      settings.setWallpaperLegacyMigrated(true);
      return;
    }
    _migrating = true;
    try {
      final imported = await ref
          .read(wallpaperStoreProvider)
          .importLegacy(uris);
      if (imported.isEmpty) {
        settings.setWallpaperLegacyMigrated(true);
        return;
      }
      final currentFile = current == null ? null : imported[current];
      var next = state;
      if (next.file == null && currentFile != null) {
        next = next.copyWith(
          file: currentFile,
          enabled: settings.customBackgroundEnabled,
        );
      }
      next = next.copyWith(
        history: [
          for (final file in imported.values)
            if (file != next.file) WallpaperProps(file: file),
        ].take(maxWallpaperImages - (next.file == null ? 0 : 1)).toList(),
      );
      _commit(next);
      await _cleanDisk();
      settings.setWallpaperLegacyMigrated(true);
    } catch (_) {
      // 迁移失败时保留标记，下次启动再试。
    } finally {
      _migrating = false;
    }
  }

  void setEnabled(bool value) {
    if (!value) {
      _commit(state.copyWith(enabled: false));
      return;
    }
    if (state.file != null) {
      _commit(state.copyWith(enabled: true));
      return;
    }
    final next = state.history.firstOrNull?.file;
    if (next == null) return;
    _commit(state.showFile(next));
  }

  Future<WallpaperImportResult> pickAndAdd() async {
    final result = await ref.read(wallpaperStoreProvider).pickAndImport();
    if (result.status == WallpaperImportStatus.picked) {
      _commit(state.showFile(result.file!));
      await _cleanDisk();
    }
    return result;
  }

  void select(String file) {
    if (!state.files.contains(file)) return;
    _commit(state.showFile(file));
  }

  Future<void> removeAll(Set<String> files) async {
    if (files.isEmpty) return;
    var next = state;
    for (final file in files) {
      next = next.forget(file);
    }
    _commit(next);
    final store = ref.read(wallpaperStoreProvider);
    for (final file in files) {
      await store.delete(file);
    }
    await _cleanDisk();
  }

  void hideCurrent() => _commit(state.hide());

  void resetLook() => _commit(state.resetLook());

  void setEffect(WallpaperEffect effect) =>
      _commit(state.resetLook().copyWith(effect: effect));

  void setFade(double? value) => _commit(
    value == null
        ? state.copyWith(clearFade: true)
        : state.copyWith(fade: value),
  );

  void setBlur(double? value) => _commit(
    value == null
        ? state.copyWith(clearBlur: true)
        : state.copyWith(blur: value.clamp(0, maxWallpaperBlur)),
  );

  void setTitle(double? value) => _commit(
    value == null
        ? state.copyWith(clearTitle: true)
        : state.copyWith(title: value),
  );

  void setOpacity(double? value) => _commit(
    value == null
        ? state.copyWith(clearOpacity: true)
        : state.copyWith(opacity: value),
  );

  void setLegible(bool value) => _commit(state.copyWith(legible: value));

  void setSeparate(bool value) => _commit(state.copyWith(separate: value));

  void setFocus(Offset focus) => _commit(
    state.copyWith(
      focusX: focus.dx.clamp(0.0, 1.0),
      focusY: focus.dy.clamp(0.0, 1.0),
    ),
  );

  Future<void> _cleanDisk() =>
      ref.read(wallpaperStoreProvider).clean(keep: state.files);
}

final wallpaperPropsProvider =
    NotifierProvider<WallpaperSettingsNotifier, WallpaperProps>(
      WallpaperSettingsNotifier.new,
    );

class WallpaperFrameNotifier extends Notifier<WallpaperFrame?> {
  static const _retryDelay = Duration(milliseconds: 500);
  static const _reducedScale = 0.1;

  WallpaperRequest? _request;
  bool _reduced = false;
  (WallpaperRequest?, bool)? _applied;
  Future<void>? _applying;
  WallpaperSpec? _spec;
  WallpaperPicture? _picture;

  @override
  WallpaperFrame? build() {
    ref.onDispose(() => _picture?.image.dispose());
    return null;
  }

  Future<void> update(WallpaperRequest? request) {
    _request = request;
    return _apply();
  }

  Future<void> setReduced(bool reduced) {
    if (_reduced == reduced) return Future.value();
    _reduced = reduced;
    return _apply();
  }

  Future<void> settle() async {
    await Future<void>.delayed(Duration.zero);
    await _apply();
  }

  Future<void> _apply() async {
    while (_applied != (_request, _reduced)) {
      await (_applying ??= _renderLatest());
    }
  }

  Future<void> _renderLatest() async {
    final current = (_request, _reduced);
    try {
      await _render(current);
      _applied = current;
    } finally {
      _applying = null;
    }
  }

  Future<void> _render((WallpaperRequest?, bool) current) async {
    final (request, reduced) = current;
    final file = request?.props.file;
    if (request == null ||
        file == null ||
        file.isEmpty ||
        !request.props.enabled) {
      _replace(null, null);
      state = null;
      return;
    }
    String? dir;
    try {
      dir = await ref.read(wallpaperDirectoryProvider.future);
    } catch (_) {
      dir = null;
    }
    if (dir == null || dir.isEmpty) {
      _replace(null, null);
      state = null;
      return;
    }
    final spec = wallpaperSpecOf(
      p.join(dir, file),
      request,
      scale: reduced ? _reducedScale : 1,
    );
    final isChanged = spec != _spec;
    if (isChanged) {
      _replace(spec, await _prepare(spec));
    }
    final picture = _picture;
    state = picture == null ? null : layoutWallpaper(picture, request);
    if (reduced && isChanged) SchedulerBinding.instance.scheduleForcedFrame();
  }

  void _replace(WallpaperSpec? spec, WallpaperPicture? picture) {
    final previous = _picture;
    _spec = spec;
    _picture = picture;
    if (previous == null) return;
    SchedulerBinding.instance.addPostFrameCallback(
      (_) => previous.image.dispose(),
    );
  }

  Future<WallpaperPicture?> _prepare(WallpaperSpec spec) async {
    if (!await File(spec.path).exists()) return null;
    try {
      return await prepareWallpaper(spec);
    } catch (_) {}
    await Future<void>.delayed(_retryDelay);
    try {
      return await prepareWallpaper(spec);
    } catch (_) {
      return null;
    }
  }
}

final wallpaperFrameProvider =
    NotifierProvider<WallpaperFrameNotifier, WallpaperFrame?>(
      WallpaperFrameNotifier.new,
    );
