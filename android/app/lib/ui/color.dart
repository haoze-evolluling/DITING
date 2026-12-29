// Portions derived from DITING (https://github.com/chen08209/DITING), Copyright (c) the DITING authors, GPL-3.0-or-later.
import 'dart:math';

import 'package:flutter/foundation.dart' show clampDouble, listEquals;
import 'package:material_color_utilities/material_color_utilities.dart'
    show
        DynamicColor,
        DynamicScheme,
        Hct,
        MaterialDynamicColors,
        SchemeContent,
        SchemeMonochrome,
        SchemeTonalSpot,
        TonalPalette,
        Variant;
import 'package:material_ui/material_ui.dart';

enum ColorStyle {
  vivid,
  tinted,
  soft,
  monochrome;

  Variant get _variant => switch (this) {
    vivid || tinted => Variant.content,
    soft => Variant.tonalSpot,
    monochrome => Variant.monochrome,
  };
}

ColorScheme seededColorScheme({
  required Color seedColor,
  required Brightness brightness,
  ColorStyle style = ColorStyle.vivid,
}) {
  final dark = brightness == Brightness.dark;
  final source = Hct.fromInt(seedColor.toARGB32());
  final scheme = _dynamicScheme(source, dark, style);
  final primary = scheme.primaryPalette;
  final container = TonalPalette.of(
    primary.hue,
    min(primary.chroma, _primaryContainerChroma),
  );
  final tint = style == ColorStyle.tinted
      ? min(source.chroma / _tintDivisor, _maxTintChroma)
      : null;
  Color neutral(DynamicColor role, double maxChroma, [double? darkTone]) {
    final palette = role.palette(scheme);
    return Color(
      Hct.from(
        palette.hue,
        tint ?? min(palette.chroma, maxChroma),
        (dark ? darkTone : null) ?? role.getTone(scheme),
      ).toInt(),
    );
  }

  Color role(DynamicColor color) => Color(color.getArgb(scheme));

  final paperChroma = dark ? _surfaceChroma : _paperChroma;
  final accent = switch (style) {
    ColorStyle.vivid || ColorStyle.tinted => _accent(seedColor, source, dark),
    ColorStyle.soft || ColorStyle.monochrome => null,
  };
  final primaryColor = accent?.primary ?? role(MaterialDynamicColors.primary);
  return ColorScheme(
    brightness: brightness,
    primary: primaryColor,
    onPrimary: accent?.onPrimary ?? role(MaterialDynamicColors.onPrimary),
    surfaceTint: primaryColor,
    primaryContainer: Color(container.get(dark ? 30 : 90)),
    onPrimaryContainer: Color(container.get(dark ? 90 : 30)),
    primaryFixed: role(MaterialDynamicColors.primaryFixed),
    primaryFixedDim: role(MaterialDynamicColors.primaryFixedDim),
    onPrimaryFixed: role(MaterialDynamicColors.onPrimaryFixed),
    onPrimaryFixedVariant: role(MaterialDynamicColors.onPrimaryFixedVariant),
    secondary: role(MaterialDynamicColors.secondary),
    onSecondary: role(MaterialDynamicColors.onSecondary),
    secondaryContainer: role(MaterialDynamicColors.secondaryContainer),
    onSecondaryContainer: role(MaterialDynamicColors.onSecondaryContainer),
    secondaryFixed: role(MaterialDynamicColors.secondaryFixed),
    secondaryFixedDim: role(MaterialDynamicColors.secondaryFixedDim),
    onSecondaryFixed: role(MaterialDynamicColors.onSecondaryFixed),
    onSecondaryFixedVariant: role(
      MaterialDynamicColors.onSecondaryFixedVariant,
    ),
    tertiary: role(MaterialDynamicColors.tertiary),
    onTertiary: role(MaterialDynamicColors.onTertiary),
    tertiaryContainer: role(MaterialDynamicColors.tertiaryContainer),
    onTertiaryContainer: role(MaterialDynamicColors.onTertiaryContainer),
    tertiaryFixed: role(MaterialDynamicColors.tertiaryFixed),
    tertiaryFixedDim: role(MaterialDynamicColors.tertiaryFixedDim),
    onTertiaryFixed: role(MaterialDynamicColors.onTertiaryFixed),
    onTertiaryFixedVariant: role(MaterialDynamicColors.onTertiaryFixedVariant),
    error: role(MaterialDynamicColors.error),
    onError: role(MaterialDynamicColors.onError),
    errorContainer: role(MaterialDynamicColors.errorContainer),
    onErrorContainer: role(MaterialDynamicColors.onErrorContainer),
    outline: role(MaterialDynamicColors.outline),
    onSurface: dark
        ? Color(
            MaterialDynamicColors.onSurface
                .palette(scheme)
                .get(_darkOnSurfaceTone),
          )
        : role(MaterialDynamicColors.onSurface),
    onSurfaceVariant: role(MaterialDynamicColors.onSurfaceVariant),
    inverseSurface: role(MaterialDynamicColors.inverseSurface),
    onInverseSurface: role(MaterialDynamicColors.inverseOnSurface),
    inversePrimary: role(MaterialDynamicColors.inversePrimary),
    shadow: role(MaterialDynamicColors.shadow),
    scrim: role(MaterialDynamicColors.scrim),
    surface: neutral(MaterialDynamicColors.surface, paperChroma),
    surfaceBright: neutral(MaterialDynamicColors.surfaceBright, paperChroma),
    surfaceDim: neutral(MaterialDynamicColors.surfaceDim, _surfaceChroma),
    surfaceContainerLowest: neutral(
      MaterialDynamicColors.surfaceContainerLowest,
      _surfaceChroma,
    ),
    surfaceContainerLow: neutral(
      MaterialDynamicColors.surfaceContainerLow,
      _surfaceChroma,
    ),
    surfaceContainer: neutral(
      MaterialDynamicColors.surfaceContainer,
      _surfaceChroma,
      _darkCardTone,
    ),
    surfaceContainerHigh: neutral(
      MaterialDynamicColors.surfaceContainerHigh,
      _surfaceChroma,
      _darkBlockTone,
    ),
    surfaceContainerHighest: neutral(
      MaterialDynamicColors.surfaceContainerHighest,
      _surfaceChroma,
      _darkInsetTone,
    ),
    outlineVariant: neutral(MaterialDynamicColors.outlineVariant, 4),
  );
}

/// The color role a glyph badge takes its plate from.
enum GlyphTone { connection, data, settings, system }

typedef GlyphFill = (Color, Color);

/// A plate and the ink on it for each [GlyphTone].
@immutable
class GlyphFills {
  GlyphFills(GlyphFill Function(GlyphTone tone) fill)
    : _fills = [for (final tone in GlyphTone.values) fill(tone)];

  final List<GlyphFill> _fills;

  GlyphFill of(GlyphTone tone) => _fills[tone.index];

  static GlyphFills lerp(GlyphFills a, GlyphFills b, double t) {
    if (identical(a, b)) return a;
    return GlyphFills((tone) {
      final (plate, ink) = a.of(tone);
      final (toPlate, toInk) = b.of(tone);
      return (Color.lerp(plate, toPlate, t)!, Color.lerp(ink, toInk, t)!);
    });
  }

  @override
  bool operator ==(Object other) =>
      other is GlyphFills && listEquals(other._fills, _fills);

  @override
  int get hashCode => Object.hashAll(_fills);
}

final _glyphFills = Expando<GlyphFills>();

extension GlyphFillsExt on ColorScheme {
  GlyphFills get glyphFills => _glyphFills[this] ??= GlyphFills(
    (tone) => switch (tone) {
      GlyphTone.connection => (primary, onPrimary),
      GlyphTone.data => (tertiary, onTertiary),
      GlyphTone.settings => (secondary, onSecondary),
      GlyphTone.system => (surfaceContainerHighest, onSurfaceVariant),
    },
  );
}

const _surfaceChroma = 3.0;

const _paperChroma = 1.5;

const _tintDivisor = 6.0;

const _maxTintChroma = 10.0;

const _primaryContainerChroma = 48.0;

const _darkOnSurfaceTone = 97;

const _darkCardTone = 15.0;

const _darkBlockTone = 21.0;

const _darkInsetTone = 27.0;

const _minAccentTone = 35.0;

const _maxAccentTone = 60.0;

const _darkAccentLift = 3.0;

const _minDarkAccentTone = 50.0;

const _maxDarkAccentTone = 75.0;

({Color primary, Color onPrimary}) _accent(
  Color seedColor,
  Hct seed,
  bool dark,
) {
  final tone = dark
      ? clampDouble(
          seed.tone + _darkAccentLift,
          _minDarkAccentTone,
          _maxDarkAccentTone,
        )
      : clampDouble(seed.tone, _minAccentTone, _maxAccentTone);
  return (
    primary: tone == seed.tone
        ? seedColor
        : Color(Hct.from(seed.hue, seed.chroma, tone).toInt()),
    onPrimary: tone <= _maxAccentTone
        ? Colors.white
        : Color(TonalPalette.of(seed.hue, seed.chroma).get(10)),
  );
}

DynamicScheme? _lastScheme;

DynamicScheme _dynamicScheme(Hct source, bool dark, ColorStyle style) {
  final last = _lastScheme;
  final scheme =
      last != null &&
          last.sourceColorArgb == source.toInt() &&
          last.variant == style._variant
      ? DynamicScheme(
          sourceColorHct: source,
          variant: last.variant,
          isDark: dark,
          primaryPalette: last.primaryPalette,
          secondaryPalette: last.secondaryPalette,
          tertiaryPalette: last.tertiaryPalette,
          neutralPalette: last.neutralPalette,
          neutralVariantPalette: last.neutralVariantPalette,
        )
      : switch (style) {
          ColorStyle.vivid || ColorStyle.tinted => SchemeContent(
            sourceColorHct: source,
            isDark: dark,
            contrastLevel: 0,
          ),
          ColorStyle.soft => SchemeTonalSpot(
            sourceColorHct: source,
            isDark: dark,
            contrastLevel: 0,
          ),
          ColorStyle.monochrome => SchemeMonochrome(
            sourceColorHct: source,
            isDark: dark,
            contrastLevel: 0,
          ),
        };
  return _lastScheme = scheme;
}

final _successPalette = TonalPalette.fromHct(
  Hct.fromInt(Colors.green.toARGB32()),
);

final _warningPalette = TonalPalette.fromHct(
  Hct.fromInt(Colors.orange.toARGB32()),
);

final _cautionPalette = TonalPalette.fromHct(
  Hct.fromInt(Colors.amber.toARGB32()),
);

final _infoPalette = TonalPalette.fromHct(Hct.fromInt(Colors.blue.toARGB32()));

extension ColorExtension on Color {
  Color get opacity80 {
    return withValues(alpha: 0.8);
  }

  Color get opacity60 {
    return withValues(alpha: 0.6);
  }

  Color get opacity30 {
    return withValues(alpha: 0.3);
  }

  Color get opacity12 {
    return withValues(alpha: 0.12);
  }

  Color get opacity10 {
    return withValues(alpha: 0.1);
  }

  Color get opacity0 {
    return withValues(alpha: 0);
  }

  double get tone => Hct.fromInt(toARGB32()).tone;

  Color shiftTone(double delta) {
    final hct = Hct.fromInt(toARGB32());
    return Color(
      Hct.from(
        hct.hue,
        hct.chroma,
        clampDouble(hct.tone + delta, 0, 100),
      ).toInt(),
    );
  }
}

extension ColorSchemeExtension on ColorScheme {
  ColorScheme toPureBlack(bool isPureBlack) {
    if (!isPureBlack || brightness != Brightness.dark) {
      return this;
    }
    final shift = surface.tone;
    Color lower(Color color) => color.shiftTone(-shift);

    return copyWith(
      surface: Colors.black,
      surfaceDim: Colors.black,
      surfaceContainerLowest: Colors.black,
      surfaceContainerLow: lower(surfaceContainerLow),
      surfaceContainer: lower(surfaceContainer),
      surfaceContainerHigh: lower(surfaceContainerHigh),
      surfaceContainerHighest: lower(surfaceContainerHighest),
      surfaceBright: lower(surfaceBright),
    );
  }

  Color get modalScrim => scrim.withValues(alpha: 0.32);

  Color get alertScrim =>
      scrim.withValues(alpha: brightness == Brightness.dark ? 0.48 : 0.2);

  Color get destructive =>
      Color(brightness == Brightness.dark ? 0xFFFF4245 : 0xFFFF383C);

  Color _toneOf(TonalPalette palette, int light, int dark) =>
      Color(palette.get(brightness == Brightness.dark ? dark : light));

  Color get success => _toneOf(_successPalette, 40, 80);

  Color get successContainer => _toneOf(_successPalette, 90, 30);

  Color get onSuccessContainer => _toneOf(_successPalette, 30, 90);

  Color get warning => _toneOf(_warningPalette, 40, 80);

  Color get warningContainer => _toneOf(_warningPalette, 90, 30);

  Color get onWarningContainer => _toneOf(_warningPalette, 30, 90);

  Color get caution => _toneOf(_cautionPalette, 40, 80);

  Color get info => _toneOf(_infoPalette, 40, 80);

  Color? delayColor(int? delay) {
    if (delay == null) return null;
    if (delay < 0) return error;
    if (delay < 600) return success;
    return warning;
  }
}
