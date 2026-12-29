library;

import 'dart:async';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/theme/colors.dart';
import 'package:diting_android/app/theme/layout.dart';
import 'package:diting_android/data/native/theme_color_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/ui/haptic_feedback.dart';
import 'package:diting_android/ui/icons/icons.dart';
import 'package:flutter/foundation.dart' show listEquals;
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

LegacySettings _settings(Ref ref) => ref.read(legacySettingsProvider);

class ThemeModeNotifier extends Notifier<AppThemeMode> {
  @override
  AppThemeMode build() =>
      AppThemeMode.fromStorageValue(_settings(ref).themeModeRaw);

  void select(AppThemeMode mode) {
    state = mode;
    _settings(ref).setThemeModeRaw(mode.storageValue);
  }
}

final themeModeProvider = NotifierProvider<ThemeModeNotifier, AppThemeMode>(
  ThemeModeNotifier.new,
);

@immutable
class ThemeColorState {
  const ThemeColorState({required this.selected, required this.colors});

  final int? selected;

  final List<int> colors;

  bool get isDefault =>
      selected == null && listEquals(colors, defaultThemeColors);

  @override
  bool operator ==(Object other) =>
      identical(this, other) ||
      other is ThemeColorState &&
          other.selected == selected &&
          listEquals(other.colors, colors);

  @override
  int get hashCode => Object.hash(selected, Object.hashAll(colors));
}

List<int> _normalizeThemeColors(Iterable<int> colors) {
  final seen = <int>{};
  return [
    for (final color in colors)
      if (seen.add(color)) color,
  ];
}

class ThemeColorNotifier extends Notifier<ThemeColorState> {
  @override
  ThemeColorState build() {
    final settings = _settings(ref);
    final raw = settings.paletteRaw;
    final stored = settings.themeColors;
    final colors = _normalizeThemeColors(stored ?? defaultThemeColors);
    final selected = decodeThemeColor(raw);
    final legacy = isLegacyThemeColor(raw);
    if (legacy && selected != null && !colors.contains(selected)) {
      colors.add(selected);
    }
    if (legacy) {
      settings.setPaletteRaw(encodeThemeColor(selected));
    }
    if (stored == null || legacy) {
      settings.setThemeColors(colors);
    }
    return ThemeColorState(
      selected: selected,
      colors: List.unmodifiable(colors),
    );
  }

  void select(int? color) {
    state = ThemeColorState(selected: color, colors: state.colors);
    _settings(ref).setPaletteRaw(encodeThemeColor(color));
  }

  bool add(int color) {
    if (state.colors.contains(color) || state.colors.length >= maxThemeColors) {
      return false;
    }
    final colors = List<int>.unmodifiable([...state.colors, color]);
    state = ThemeColorState(selected: state.selected, colors: colors);
    _settings(ref).setThemeColors(colors);
    return true;
  }

  void remove(int color) {
    final colors = List<int>.unmodifiable(
      state.colors.where((item) => item != color),
    );
    state = ThemeColorState(
      selected: state.selected == color ? null : state.selected,
      colors: colors,
    );
    _settings(ref)
      ..setPaletteRaw(encodeThemeColor(state.selected))
      ..setThemeColors(colors);
  }

  void reset() {
    state = const ThemeColorState(
      selected: null,
      colors: defaultThemeColors,
    );
    _settings(ref)
      ..setPaletteRaw(encodeThemeColor(null))
      ..setThemeColors(defaultThemeColors);
  }
}

final themeColorProvider =
    NotifierProvider<ThemeColorNotifier, ThemeColorState>(
      ThemeColorNotifier.new,
    );

class SystemColorNotifier extends Notifier<Color?> {
  SystemColorNotifier({this.initial});

  final Color? initial;

  var _disposed = false;

  @override
  Color? build() {
    ref.onDispose(() => _disposed = true);
    if (initial case final color?) {
      return color;
    }
    unawaited(_load());
    return null;
  }

  Future<void> _load() async {
    final value = await ref.read(themeColorBridgeProvider).systemColor();
    if (_disposed || value == null) {
      return;
    }
    state = Color(value);
  }
}

final systemColorProvider = NotifierProvider<SystemColorNotifier, Color?>(
  SystemColorNotifier.new,
);

final themeSeedProvider = Provider<Color>((ref) {
  final selected = ref.watch(themeColorProvider).selected;
  return themeSeedOf(selected, ref.watch(systemColorProvider));
});

class PureBlackNotifier extends Notifier<bool> {
  @override
  bool build() => _settings(ref).pureBlackEnabled;

  void toggle(bool value) {
    state = value;
    _settings(ref).setPureBlackEnabled(value);
  }
}

final pureBlackProvider = NotifierProvider<PureBlackNotifier, bool>(
  PureBlackNotifier.new,
);

class TextScaleNotifier extends Notifier<double> {
  @override
  double build() => clampTextScale(_settings(ref).textScale);

  void set(double value) {
    state = clampTextScale(value);
    _settings(ref).setTextScale(state);
  }
}

final textScaleProvider = NotifierProvider<TextScaleNotifier, double>(
  TextScaleNotifier.new,
);

enum HomeLayer {
  powerButton('home_power_button_opacity'),
  poem('home_poem_opacity');

  const HomeLayer(this.storageKey);

  String label(AppL10n l10n) => switch (this) {
    HomeLayer.powerButton => l10n.homeLayerPowerButton,
    HomeLayer.poem => l10n.homeLayerPoem,
  };

  final String storageKey;
}

class HomeOpacityNotifier extends Notifier<Map<HomeLayer, double>> {
  static const _defaults = {HomeLayer.powerButton: 1.0, HomeLayer.poem: 1.0};

  @override
  Map<HomeLayer, double> build() {
    final settings = _settings(ref);
    return {
      for (final layer in HomeLayer.values)
        layer: settings.homeOpacity(layer.storageKey),
    };
  }

  void set(HomeLayer layer, double value) {
    final clamped = value.clamp(0.1, 1.0);
    state = {...state, layer: clamped};
    _settings(ref).setHomeOpacity(layer.storageKey, clamped);
  }

  void resetAll() {
    state = _defaults;
    final settings = _settings(ref);
    for (final layer in HomeLayer.values) {
      settings.setHomeOpacity(layer.storageKey, 1);
    }
  }
}

final homeOpacityProvider =
    NotifierProvider<HomeOpacityNotifier, Map<HomeLayer, double>>(
      HomeOpacityNotifier.new,
    );

class HomeSentenceNotifier
    extends Notifier<({String running, String stopped})> {
  @override
  ({String running, String stopped}) build() => _settings(ref).homeSentences;

  void set({String? running, String? stopped}) {
    state = (
      running: running ?? state.running,
      stopped: stopped ?? state.stopped,
    );
    _settings(ref)
        .setHomeSentences(running: state.running, stopped: state.stopped);
  }

  void reset() {
    state = (
      running: LegacySettings.defaultRunningSentence(currentL10n),
      stopped: LegacySettings.defaultStoppedSentence(currentL10n),
    );
    _settings(ref)
        .setHomeSentences(running: state.running, stopped: state.stopped);
  }
}

final homeSentenceProvider =
    NotifierProvider<HomeSentenceNotifier, ({String running, String stopped})>(
      HomeSentenceNotifier.new,
    );

enum BottomBarDestination {
  home(
    'home',
    TablerIcons.layout_dashboard,
    TablerIcons.layout_dashboard_filled,
  ),
  featureHub('feature_hub', TablerIcons.puzzle, TablerIcons.puzzle_filled),
  logDashboard('log_dashboard', TablerIcons.logs),
  appTraffic(
    'app_traffic_stats',
    TablerIcons.chart_pie,
    TablerIcons.chart_pie_filled,
  ),
  networkTools('network_tools', TablerIcons.tools),
  settings('settings', TablerIcons.settings, TablerIcons.settings_filled);

  const BottomBarDestination(this.storageValue, this.icon, [this.filledIcon]);

  String label(AppL10n l10n) => switch (this) {
    BottomBarDestination.home => l10n.bottomBarHome,
    BottomBarDestination.featureHub => l10n.bottomBarFeatureHub,
    BottomBarDestination.logDashboard => l10n.bottomBarLogDashboard,
    BottomBarDestination.appTraffic => l10n.bottomBarAppTraffic,
    BottomBarDestination.networkTools => l10n.bottomBarNetworkTools,
    BottomBarDestination.settings => l10n.bottomBarSettings,
  };

  final String storageValue;

  final IconData icon;
  final IconData? filledIcon;

  static BottomBarDestination? fromStorageValue(String value) {
    for (final destination in values) {
      if (destination.storageValue == value) {
        return destination;
      }
    }
    return null;
  }
}

class BottomBarNotifier extends Notifier<List<BottomBarDestination>> {
  static const _defaults = [
    BottomBarDestination.home,
    BottomBarDestination.featureHub,
    BottomBarDestination.logDashboard,
  ];

  @override
  List<BottomBarDestination> build() {
    final restored = [
      for (final id in _settings(ref).bottomBarIds)
        ?BottomBarDestination.fromStorageValue(id),
    ];
    return restored.length < 2 ? _defaults : restored;
  }

  void _save(List<BottomBarDestination> destinations) {
    _settings(ref).setBottomBarIds([
      for (final destination in destinations) destination.storageValue,
    ]);
  }

  bool toggle(BottomBarDestination destination) {
    final current = state;
    if (current.contains(destination)) {
      if (current.length <= 2) {
        return false;
      }
      state = [...current]..remove(destination);
      _save(state);
      return true;
    }
    if (current.length >= maxDockDestinations) {
      return false;
    }
    state = [...current, destination];
    _save(state);
    return true;
  }

  void move(int oldIndex, int newIndex) {
    final length = state.length;
    if (oldIndex < 0 ||
        oldIndex >= length ||
        newIndex < 0 ||
        newIndex >= length ||
        newIndex == oldIndex) {
      return;
    }
    final next = [...state];
    next.insert(newIndex, next.removeAt(oldIndex));
    state = next;
    _save(next);
  }

  void reset() {
    state = _defaults;
    _save(_defaults);
  }
}

final bottomBarProvider =
    NotifierProvider<BottomBarNotifier, List<BottomBarDestination>>(
      BottomBarNotifier.new,
    );

class HapticNotifier extends Notifier<bool> {
  @override
  bool build() => _settings(ref).hapticEnabled;

  void toggle(bool value) {
    final enabling = !state && value;
    state = value;
    _settings(ref).setHapticEnabled(value);
    if (enabling) {
      AppHaptics.enabled();
    }
  }
}

final hapticProvider = NotifierProvider<HapticNotifier, bool>(
  HapticNotifier.new,
);

enum ResolutionMode {
  single('single'),
  smart('smart_prediction'),
  parallel('parallel_race'),
  primaryBackup('primary_backup');

  const ResolutionMode(this.storageValue);

  String label(AppL10n l10n) => switch (this) {
    ResolutionMode.single => l10n.resolutionModeSingle,
    ResolutionMode.smart => l10n.resolutionModeSmart,
    ResolutionMode.parallel => l10n.resolutionModeParallel,
    ResolutionMode.primaryBackup => l10n.resolutionModePrimaryBackup,
  };

  final String storageValue;

  bool get isSingle => this == single;

  static ResolutionMode fromStorageValue(String? value) => values.firstWhere(
    (mode) => mode.storageValue == value,
    orElse: () => single,
  );
}

class ResolutionModeNotifier extends Notifier<ResolutionMode> {
  @override
  ResolutionMode build() {
    ref.watch(legacySettingsProvider);
    return ResolutionMode.fromStorageValue(
      _settings(ref).dataset.resolutionModeRaw,
    );
  }

  void select(ResolutionMode mode) {
    state = mode;
    _settings(ref).dataset.setResolutionModeRaw(mode.storageValue);
  }
}

final resolutionModeProvider =
    NotifierProvider<ResolutionModeNotifier, ResolutionMode>(
      ResolutionModeNotifier.new,
    );
