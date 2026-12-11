// Portions derived from Bettbox (https://github.com/appshubcc/Bettbox),
// Copyright (c) the Bettbox authors, GPL-3.0-or-later.
import 'dart:math' as math;
import 'dart:ui' as ui;

import 'package:diting_android/data/wallpaper/wallpaper_models.dart';
import 'package:diting_android/ui/metrics.dart';
import 'package:diting_android/ui/surface.dart';
import 'package:material_ui/material_ui.dart';

const _screenScale = 0.75;
const _desktopBounds = Size(2560, 1600);
const _maxStoredPixels = 12e6;
const _maxStoredSide = 4096;
const _blurUnit = 900.0;
const _floorSlack = 0.2;
const _center = Offset(0.5, 0.5);

double _titleAlpha(WallpaperEffect effect, double fade) => switch (effect) {
  WallpaperEffect.fade => 0,
  WallpaperEffect.blur => math.min(0.25, fade),
  _ => fade,
};

double _limitOf(double floor, double auto) =>
    math.max(0, math.min(floor, auto - _floorSlack));

List<WallpaperStop> _overlayStops(
  WallpaperEffect effect, {
  required double fade,
  required double top,
  required double head,
  required double blend,
}) {
  WallpaperStop stop(double at, double alpha) =>
      (at: at.clamp(0.0, 1.0), alpha: alpha.clamp(0.0, 1.0));
  return [
    stop(0, blend > 0 ? 1 : top),
    if (blend > 0) stop(blend, top),
    stop(head, top),
    ...switch (effect) {
      WallpaperEffect.clear || WallpaperEffect.muted => [
        stop(head + 0.085, fade + (top - fade) * 0.45),
        stop(head + 0.17, fade),
      ],
      WallpaperEffect.top => [
        stop(head + 0.21, math.max(0.8, top)),
        stop(head + 0.35, 1),
      ],
      _ => [stop(math.max(0.62, head + 0.3), fade)],
    },
    stop(1, effect == WallpaperEffect.top ? 1 : fade),
  ];
}

double _overlayAlpha(List<WallpaperStop> stops, double position) {
  for (var i = 1; i < stops.length; i++) {
    final (at: from, alpha: start) = stops[i - 1];
    final (at: to, alpha: end) = stops[i];
    if (position > to) continue;
    if (to <= from) return end;
    return start + (end - start) * ((position - from) / (to - from));
  }
  return stops.last.alpha;
}

final _linearTable = [
  for (var i = 0; i < 256; i++) Color.fromARGB(255, i, i, i).computeLuminance(),
];

double _linearOf(double from, double to, double alpha) =>
    _linearTable[((from + (to - from) * alpha) * 255).round()];

double _requiredAlpha(
  Iterable<Color> pixels, {
  required Color cover,
  required Color text,
  required double contrast,
}) {
  final textLuminance = text.computeLuminance() + 0.05;
  final lighter = cover.computeLuminance() + 0.05 > textLuminance;
  bool isLegible(Color pixel, double alpha) {
    final luminance =
        0.2126 * _linearOf(pixel.r, cover.r, alpha) +
        0.7152 * _linearOf(pixel.g, cover.g, alpha) +
        0.0722 * _linearOf(pixel.b, cover.b, alpha) +
        0.05;
    return lighter
        ? luminance >= textLuminance * contrast
        : luminance * contrast <= textLuminance;
  }

  final values = <double>[];
  for (final pixel in pixels) {
    if (isLegible(pixel, 0)) {
      values.add(0);
      continue;
    }
    var low = 0.0;
    var high = 1.0;
    for (var i = 0; i < 7; i++) {
      final middle = (low + high) / 2;
      isLegible(pixel, middle) ? high = middle : low = middle;
    }
    values.add(high);
  }
  if (values.isEmpty) return 0;
  values.sort();
  return values[((values.length - 1) * 0.98).floor()];
}

ColorFilter _saturationFilter(double value) {
  const red = 0.2126;
  const green = 0.7152;
  const blue = 0.0722;
  final rest = 1 - value;
  return ColorFilter.matrix([
    ...[red * rest + value, green * rest, blue * rest, 0, 0],
    ...[red * rest, green * rest + value, blue * rest, 0, 0],
    ...[red * rest, green * rest, blue * rest + value, 0, 0],
    ...[0, 0, 0, 1, 0],
  ]);
}

void paintWallpaper(Canvas canvas, Rect rect, WallpaperFrame frame) {
  if (rect.isEmpty) return;
  final image = frame.image;
  final stops = frame.stops;
  canvas
    ..drawImageRect(
      image,
      wallpaperSourceRect(
        Size(image.width.toDouble(), image.height.toDouble()),
        rect.size,
        frame.focus,
      ),
      rect,
      Paint()..filterQuality = FilterQuality.medium,
    )
    ..drawRect(
      rect,
      Paint()
        ..shader = ui.Gradient.linear(
          rect.topLeft,
          rect.bottomLeft,
          [for (final stop in stops) frame.page.withValues(alpha: stop.alpha)],
          [for (final stop in stops) stop.at],
        ),
    );
}

void _paintSource(
  Canvas canvas,
  ui.Image source,
  Rect sourceRect,
  Rect rect, {
  required double sigma,
  required double saturation,
}) {
  final paint = Paint()..filterQuality = FilterQuality.medium;
  if (sigma > 0) {
    paint.imageFilter = ui.ImageFilter.blur(
      sigmaX: sigma,
      sigmaY: sigma,
      tileMode: TileMode.mirror,
    );
  }
  if (saturation != 1) paint.colorFilter = _saturationFilter(saturation);
  canvas
    ..clipRect(rect)
    ..drawImageRect(source, sourceRect, rect, paint);
}

Future<ui.Image> _toImage(Size size, void Function(Canvas canvas) paint) async {
  final recorder = ui.PictureRecorder();
  paint(Canvas(recorder));
  final picture = recorder.endRecording();
  try {
    return await picture.toImage(size.width.round(), size.height.round());
  } finally {
    picture.dispose();
  }
}

Future<WallpaperSample> _samplePixels(
  ui.Image source, {
  required double sigma,
  required double saturation,
}) async {
  const longest = 64;
  final size = Size(source.width.toDouble(), source.height.toDouble());
  final scale = longest / size.longestSide;
  final width = math.max(1, (size.width * scale).round());
  final height = math.max(1, (size.height * scale).round());
  final rect = Rect.fromLTWH(0, 0, width.toDouble(), height.toDouble());
  final image = await _toImage(
    rect.size,
    (canvas) => _paintSource(
      canvas,
      source,
      Offset.zero & size,
      rect,
      sigma: sigma * scale,
      saturation: saturation,
    ),
  );
  try {
    final data = await image.toByteData();
    return (
      width: width,
      height: height,
      pixels: [
        if (data != null)
          for (var i = 0; i < width * height * 4; i += 4)
            Color.fromARGB(
              255,
              data.getUint8(i),
              data.getUint8(i + 1),
              data.getUint8(i + 2),
            ),
      ],
    );
  } finally {
    image.dispose();
  }
}

Size wallpaperAreaOf(Size window) =>
    Size(math.max(1, window.width), math.max(1, window.height));

double wallpaperHeadOf(Size window, double paddingTop) {
  final size = wallpaperAreaOf(window);
  final head = paddingTop + pageToolbarHeight;
  return (head / size.height).clamp(0.0, 1.0);
}

WallpaperSpec wallpaperSpecOf(
  String path,
  WallpaperRequest request, {
  double scale = 1,
  bool? crop,
}) {
  final props = request.props;
  final isCropped = crop ?? true;
  final blur = props.blurValue;
  final detail = switch (blur) {
    >= 8 => 0.35,
    >= 4 => 0.5,
    _ => 1.0,
  };
  return (
    path: path,
    blur: blur,
    saturation: props.effect.saturation,
    bounds: isCropped
        ? request.size * (request.ratio * _screenScale * scale * detail)
        : _desktopBounds * (scale * detail),
    crop: isCropped,
    focus: isCropped ? props.focus : _center,
  );
}

Future<WallpaperPicture> prepareWallpaper(WallpaperSpec spec) async {
  final (:path, :blur, :saturation, :bounds, :crop, :focus) = spec;
  final source = await decodeWallpaper(path, bounds, crop: crop);
  final sourceSize = Size(source.width.toDouble(), source.height.toDouble());
  final full = Offset.zero & sourceSize;
  final visible = wallpaperSourceRect(sourceSize, bounds, focus);
  final isCropped =
      crop && visible.width * visible.height * 1.25 < full.width * full.height;
  final rect = isCropped ? visible : full;
  final isPlain = !isCropped && blur == 0 && saturation == 1;
  final sigma = blur * visible.longestSide / _blurUnit;
  try {
    final sample = await _samplePixels(
      source,
      sigma: sigma,
      saturation: saturation,
    );
    if (isPlain) {
      return (
        image: source.clone(),
        isCropped: false,
        sourceSize: sourceSize,
        sample: sample,
      );
    }
    final size = Size(
      math.max(1, rect.width.roundToDouble()),
      math.max(1, rect.height.roundToDouble()),
    );
    final image = await _toImage(
      size,
      (canvas) => _paintSource(
        canvas,
        source,
        rect,
        Offset.zero & size,
        sigma: sigma,
        saturation: saturation,
      ),
    );
    return (
      image: image,
      isCropped: isCropped,
      sourceSize: sourceSize,
      sample: sample,
    );
  } finally {
    source.dispose();
  }
}

WallpaperFrame layoutWallpaper(
  WallpaperPicture picture,
  WallpaperRequest request,
) {
  final props = request.props;
  final scheme = request.scheme;
  final size = request.size;
  final head = request.head;
  final blend = request.blend;
  final (:image, :isCropped, :sourceSize, :sample) = picture;
  final brightness = scheme.brightness;
  final effect = props.effect;
  final fade = props.fadeOf(brightness);
  final page = SurfaceLevel.page.colorOf(scheme);
  final text = scheme.onSurfaceVariant;
  final view = wallpaperSourceRect(sourceSize, size, props.focus);
  final rowCount = math
      .sqrt(1200 * size.height / size.width)
      .clamp(12, 64)
      .round();
  final columnCount = (1200 / rowCount).round();
  Color pixelAt(int row, int column) {
    final x = view.left + view.width * (column + 0.5) / columnCount;
    final y = view.top + view.height * (row + 0.5) / rowCount;
    final sampleX = (x / sourceSize.width * sample.width).floor();
    final sampleY = (y / sourceSize.height * sample.height).floor();
    return sample.pixels[sampleY.clamp(0, sample.height - 1) * sample.width +
        sampleX.clamp(0, sample.width - 1)];
  }

  final headRows = math.min(rowCount, (rowCount * head).ceil());
  final isChecked = props.legible && sample.pixels.isNotEmpty;
  Iterable<Color> pixelsOf(int from, int to, List<WallpaperStop> stops) sync* {
    for (var row = from; row < to; row++) {
      final alpha = stops.isEmpty
          ? 0.0
          : _overlayAlpha(stops, (row + 0.5) / rowCount);
      for (var column = 0; column < columnCount; column++) {
        yield Color.lerp(pixelAt(row, column), page, alpha) ?? page;
      }
    }
  }

  final titleFloor = isChecked
      ? _requiredAlpha(
          pixelsOf(0, headRows, const []),
          cover: page,
          text: text,
          contrast: effect.titleContrast,
        )
      : 0.0;
  final autoTitle = math.max(_titleAlpha(effect, fade), titleFloor);
  final titleLimit = _limitOf(titleFloor, autoTitle);
  final title = math.max(props.title ?? autoTitle, titleLimit);
  final stops = _overlayStops(
    effect,
    fade: fade,
    top: title,
    head: head,
    blend: blend,
  );
  final floor = isChecked
      ? math.max(
          minWallpaperOpacity,
          _requiredAlpha(
            pixelsOf(headRows, rowCount, stops),
            cover: SurfaceLevel.card.colorOf(scheme),
            text: text,
            contrast: 4.5,
          ),
        )
      : 0.0;
  final autoOpacity = math.max(effect.opacity(brightness), floor);
  final opacityLimit = isChecked
      ? math.max(minWallpaperOpacity, _limitOf(floor, autoOpacity))
      : 0.0;
  final opacity = math.max(props.opacity ?? autoOpacity, opacityLimit);
  return WallpaperFrame(
    image: image,
    focus: isCropped ? _center : props.focus,
    page: page,
    stops: stops,
    title: title,
    opacity: opacity,
    floors: (title: titleLimit, opacity: opacityLimit),
  );
}

ui.TargetImageSize _scaledSize(int width, int height, double scale) {
  if (scale >= 1) return ui.TargetImageSize(width: width, height: height);
  return ui.TargetImageSize(
    width: math.max(1, (width * scale).round()),
    height: math.max(1, (height * scale).round()),
  );
}

double _coverScale(int width, int height, Size bounds) =>
    math.max(bounds.width / width, bounds.height / height);

double _pixelScale(int width, int height, double pixels) =>
    math.sqrt(pixels / (width * height));

Future<ui.Image> _decode(
  ui.ImmutableBuffer buffer,
  ui.TargetImageSizeCallback getTargetSize,
) async {
  final codec = await ui.instantiateImageCodecWithSize(
    buffer,
    getTargetSize: getTargetSize,
  );
  try {
    return (await codec.getNextFrame()).image;
  } finally {
    codec.dispose();
  }
}

Future<ui.Image> decodeWallpaper(
  String path,
  Size bounds, {
  required bool crop,
}) async {
  return _decode(
    await ui.ImmutableBuffer.fromFilePath(path),
    (width, height) => _scaledSize(
      width,
      height,
      crop
          ? _coverScale(width, height, bounds)
          : _pixelScale(width, height, bounds.width * bounds.height),
    ),
  );
}

double thumbnailScaleFor(int width, int height) => math.min(
  _pixelScale(width, height, _maxStoredPixels),
  _maxStoredSide / math.max(width, height),
);
