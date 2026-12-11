// Portions derived from Bettbox (https://github.com/appshubcc/Bettbox),
// Copyright (c) the Bettbox authors, GPL-3.0-or-later.
import 'dart:math' as math;
import 'dart:ui' as ui;

import 'package:flutter/foundation.dart';
import 'package:material_ui/material_ui.dart';

const maxWallpaperImages = 12;
const maxWallpaperBlur = 30.0;
const minWallpaperOpacity = 0.5;

enum WallpaperEffect { top, clear, muted, blur, fade, original }

extension WallpaperEffectExt on WallpaperEffect {
  double fade(Brightness brightness) {
    final isLight = brightness == Brightness.light;
    return switch (this) {
      WallpaperEffect.clear => isLight ? 0.10 : 0.22,
      WallpaperEffect.muted => 0.30,
      WallpaperEffect.blur => isLight ? 0.36 : 0.50,
      WallpaperEffect.fade => isLight ? 0.74 : 0.78,
      WallpaperEffect.top => 0,
      WallpaperEffect.original => isLight ? 0 : 0.30,
    };
  }

  double get blur => switch (this) {
    WallpaperEffect.blur => 16,
    WallpaperEffect.top => 4,
    _ => 0,
  };

  double opacity(Brightness brightness) {
    return switch (this) {
      WallpaperEffect.clear ||
      WallpaperEffect.muted => brightness == Brightness.light ? 0.78 : 0.74,
      WallpaperEffect.blur => 0.74,
      WallpaperEffect.fade => 0.80,
      WallpaperEffect.top => 1,
      WallpaperEffect.original => brightness == Brightness.light ? 0.72 : 0.66,
    };
  }

  double get saturation => this == WallpaperEffect.muted ? 0.35 : 1;

  double get titleContrast => switch (this) {
    WallpaperEffect.clear || WallpaperEffect.muted => 3.5,
    _ => 4.5,
  };
}

typedef WallpaperStop = ({double at, double alpha});

typedef WallpaperSample = ({int width, int height, List<Color> pixels});

typedef WallpaperPicture = ({
  ui.Image image,
  bool isCropped,
  Size sourceSize,
  WallpaperSample sample,
});

typedef WallpaperFloors = ({double title, double opacity});

typedef WallpaperRequest = ({
  WallpaperProps props,
  ColorScheme scheme,
  Size size,
  double ratio,
  double head,
  double blend,
});

typedef WallpaperSpec = ({
  String path,
  double blur,
  double saturation,
  Size bounds,
  bool crop,
  Offset focus,
});

@immutable
class WallpaperFrame {
  const WallpaperFrame({
    required this.image,
    required this.focus,
    required this.page,
    required this.stops,
    required this.title,
    required this.opacity,
    required this.floors,
  });

  final ui.Image image;
  final Offset focus;
  final Color page;
  final List<WallpaperStop> stops;
  final double title;
  final double opacity;
  final WallpaperFloors floors;
}

@immutable
class WallpaperProps {
  const WallpaperProps({
    this.file,
    this.enabled = false,
    this.effect = WallpaperEffect.clear,
    this.fade,
    this.blur,
    this.title,
    this.opacity,
    this.legible = true,
    this.focusX = 0.5,
    this.focusY = 0.5,
    this.separate = false,
    this.history = const [],
  });

  final String? file;
  final bool enabled;
  final WallpaperEffect effect;
  final double? fade;
  final double? blur;
  final double? title;
  final double? opacity;
  final bool legible;
  final double focusX;
  final double focusY;
  final bool separate;
  final List<WallpaperProps> history;

  Offset get focus => Offset(focusX, focusY);

  bool get isAdjusted => [fade, blur, title, opacity].nonNulls.isNotEmpty;

  WallpaperProps resetLook() =>
      copyWith(fade: null, blur: null, title: null, opacity: null);

  double fadeOf(Brightness brightness) => fade ?? effect.fade(brightness);

  double get blurValue => blur ?? effect.blur;

  Set<String> get files => {?file, for (final item in history) ?item.file};

  List<WallpaperProps> _keep(String? file, Iterable<WallpaperProps> items) {
    final seen = {?file};
    return [
      for (final item in items)
        if (item.file case final name? when seen.add(name)) item,
    ].take(maxWallpaperImages - (file == null ? 0 : 1)).toList();
  }

  Iterable<WallpaperProps> get _withCurrent => [
    if (file != null) copyWith(history: const []),
    ...history,
  ];

  WallpaperProps showFile(String file) {
    final saved = history.where((item) => item.file == file).firstOrNull;
    final look = separate ? saved ?? this : this;
    return look.copyWith(
      file: file,
      enabled: true,
      focusX: saved?.focusX ?? 0.5,
      focusY: saved?.focusY ?? 0.5,
      history: _keep(file, _withCurrent),
    );
  }

  WallpaperProps hide() =>
      copyWith(enabled: false, history: _keep(file, _withCurrent));

  WallpaperProps forget(String file) {
    final deletingCurrent = this.file == file;
    final kept = [
      for (final item in history)
        if (item.file != file) item,
    ];
    final next = deletingCurrent ? kept.lastOrNull?.file : this.file;
    return copyWith(
      file: next,
      clearFile: next == null,
      enabled: next == null ? false : enabled,
      history: _keep(next, kept),
    );
  }

  WallpaperProps copyWith({
    String? file,
    bool clearFile = false,
    bool? enabled,
    WallpaperEffect? effect,
    double? fade,
    bool clearFade = false,
    double? blur,
    bool clearBlur = false,
    double? title,
    bool clearTitle = false,
    double? opacity,
    bool clearOpacity = false,
    bool? legible,
    double? focusX,
    double? focusY,
    bool? separate,
    List<WallpaperProps>? history,
  }) => WallpaperProps(
    file: clearFile ? null : file ?? this.file,
    enabled: enabled ?? this.enabled,
    effect: effect ?? this.effect,
    fade: clearFade ? null : fade ?? this.fade,
    blur: clearBlur ? null : blur ?? this.blur,
    title: clearTitle ? null : title ?? this.title,
    opacity: clearOpacity ? null : opacity ?? this.opacity,
    legible: legible ?? this.legible,
    focusX: focusX ?? this.focusX,
    focusY: focusY ?? this.focusY,
    separate: separate ?? this.separate,
    history: history ?? this.history,
  );

  Map<String, Object?> toJson() => {
    if (file != null) 'file': file,
    if (enabled) 'enabled': true,
    'effect': effect.name,
    if (fade != null) 'fade': fade,
    if (blur != null) 'blur': blur,
    if (title != null) 'title': title,
    if (opacity != null) 'opacity': opacity,
    if (!legible) 'legible': false,
    if (focusX != 0.5) 'focusX': focusX,
    if (focusY != 0.5) 'focusY': focusY,
    if (separate) 'separate': true,
    if (history.isNotEmpty)
      'history': [
        for (final item in history) item.copyWith(history: const []).toJson(),
      ],
  };

  static WallpaperProps fromJson(Object? raw) {
    final map = raw is Map ? Map<Object?, Object?>.from(raw) : const {};
    final file = map['file'];
    final historyRaw = map['history'];
    return WallpaperProps(
      file: file is String && file.trim().isNotEmpty ? file.trim() : null,
      enabled: map['enabled'] == true,
      effect: _effectOf(map['effect']),
      fade: _doubleOf(map['fade'], 1),
      blur: _doubleOf(map['blur'], maxWallpaperBlur),
      title: _doubleOf(map['title'], 1),
      opacity: _doubleOf(map['opacity'], 1),
      legible: map['legible'] != false,
      focusX: _doubleOf(map['focusX'], 1) ?? 0.5,
      focusY: _doubleOf(map['focusY'], 1) ?? 0.5,
      separate: map['separate'] == true,
      history: historyRaw is List
          ? [
              for (final item in historyRaw)
                if (item is Map) WallpaperProps.fromJson(item),
            ].take(maxWallpaperImages).toList()
          : const [],
    );
  }

  static WallpaperEffect _effectOf(Object? raw) {
    if (raw is String) {
      for (final effect in WallpaperEffect.values) {
        if (effect.name == raw) return effect;
      }
    }
    return WallpaperEffect.clear;
  }

  static double? _doubleOf(Object? raw, double max) =>
      raw is num ? raw.toDouble().clamp(0.0, max) : null;

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is WallpaperProps &&
          other.file == file &&
          other.enabled == enabled &&
          other.effect == effect &&
          other.fade == fade &&
          other.blur == blur &&
          other.title == title &&
          other.opacity == opacity &&
          other.legible == legible &&
          other.focusX == focusX &&
          other.focusY == focusY &&
          other.separate == separate &&
          listEquals(other.history, history);

  @override
  int get hashCode => Object.hash(
    file,
    enabled,
    effect,
    fade,
    blur,
    title,
    opacity,
    legible,
    focusX,
    focusY,
    separate,
    Object.hashAll(history),
  );
}

Rect wallpaperSourceRect(Size source, Size target, Offset focus) {
  final scale = math.min(
    source.width / target.width,
    source.height / target.height,
  );
  final view = target * scale;
  return Rect.fromLTWH(
    (focus.dx * source.width - view.width / 2).clamp(
      0.0,
      math.max(0.0, source.width - view.width),
    ),
    (focus.dy * source.height - view.height / 2).clamp(
      0.0,
      math.max(0.0, source.height - view.height),
    ),
    view.width,
    view.height,
  );
}
