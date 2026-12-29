import 'package:diting_android/app/l10n/l10n.dart';
import 'package:material_ui/material_ui.dart';

const defaultPrimaryColor = Color(0xFF007AFF);

const defaultThemeColors = <int>[
  0xFF1E293B,
  0xFF1976D2,
  0xFF00897B,
  0xFFE91E63,
  0xFF7B1FA2,
  0xFFD97706,
  0xFF4F46E5,
  0xFF008FB6,
  0xFF388E3C,
  0xFF827717,
  0xFF795548,
];

const maxThemeColors = 16;

const legacyThemeColorSeeds = <String, int>{
  'purple': 0xFFAF52DE,
  'blue': 0xFF007AFF,
  'cyan': 0xFF32ADE6,
  'green': 0xFF34C759,
  'orange': 0xFFFF9500,
  'red': 0xFFFF3B30,
  'pink': 0xFFFF2D55,
  'indigo': 0xFFD4A017,
};

int? decodeThemeColor(String? raw) {
  final value = raw?.trim();
  if (value == null ||
      value.isEmpty ||
      value == 'system' ||
      value == 'dynamic') {
    return null;
  }
  if (value.startsWith('#')) {
    final parsed = int.tryParse(value.substring(1), radix: 16);
    return parsed == null ? null : parsed & 0xFFFFFFFF;
  }
  return legacyThemeColorSeeds[value];
}

String encodeThemeColor(int? color) => color == null
    ? 'system'
    : '#${(color & 0xFFFFFFFF).toRadixString(16).padLeft(8, '0').toUpperCase()}';

bool isLegacyThemeColor(String? raw) {
  final value = raw?.trim();
  return value != null &&
      value.isNotEmpty &&
      value != 'system' &&
      value != 'dynamic' &&
      !value.startsWith('#');
}

String themeColorHex(int color) {
  final value = color & 0xFFFFFFFF;
  final alpha = (value >> 24) & 0xFF;
  final rgb = (value & 0xFFFFFF)
      .toRadixString(16)
      .padLeft(6, '0')
      .toUpperCase();
  if (alpha == 0xFF) {
    return '#$rgb';
  }
  final alphaHex = alpha.toRadixString(16).padLeft(2, '0').toUpperCase();
  return '#$alphaHex$rgb';
}

String themeColorLabel(
  AppL10n l10n,
  int? selected, {
  required bool dynamic,
}) {
  if (selected == null) {
    return dynamic ? l10n.appearanceDynamicColor : l10n.commonFollowSystem;
  }
  return themeColorHex(selected);
}

Color themeSeedOf(int? selected, Color? systemColor) =>
    selected == null ? (systemColor ?? defaultPrimaryColor) : Color(selected);

enum AppThemeMode {
  system('system'),
  light('light'),
  dark('dark');

  const AppThemeMode(this.storageValue);

  String label(AppL10n l10n) => switch (this) {
    AppThemeMode.system => l10n.commonFollowSystem,
    AppThemeMode.light => l10n.themeModeLight,
    AppThemeMode.dark => l10n.themeModeDark,
  };

  final String storageValue;

  static AppThemeMode fromStorageValue(String? value) => values.firstWhere(
    (mode) => mode.storageValue == value,
    orElse: () => system,
  );
}
