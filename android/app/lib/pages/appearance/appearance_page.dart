library;

import 'dart:convert';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/app/theme/colors.dart';
import 'package:diting_android/app/theme/layout.dart';
import 'package:diting_android/data/fonts/font_repository.dart';
import 'package:diting_android/data/native/theme_color_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/appearance_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

const String appearanceInitialMain = 'main';
const String appearanceInitialDayNight = 'dayNight';
const String appearanceInitialColor = 'color';
const String appearanceInitialHomeOpacity = 'homeOpacity';
const String appearanceInitialBottomBar = 'bottomBar';
const String appearanceInitialHomeSentence = 'homeSentence';
const String appearanceInitialNotification = 'notification';
const String appearanceInitialBackground = 'background';
const String appearanceInitialFeedbackMotion = 'feedbackMotion';
const String appearanceInitialLauncherIcon = 'launcherIcon';
const String appearanceInitialFontFamily = 'fontFamily';
const String appearanceInitialFontSize = 'fontSize';

/// 供原生 `AppearanceActivity` 渲染的主题快照：颜色由偏好直接推导，不依赖当前帧。
Future<Map<String, Object?>> buildAppearancePayload(
  BuildContext context,
  ProviderContainer container, {
  String initialScreen = appearanceInitialMain,
}) async {
  final media = MediaQuery.of(context);
  final locale = Localizations.maybeLocaleOf(context);
  final strings = _appearanceStrings(context, locale);
  final store = container.read(legacyPrefsStoreProvider);
  await store.reload();
  container.read(legacySettingsRevisionProvider.notifier).bump();

  final settings = container.read(legacySettingsProvider);
  var systemColor = container.read(systemColorProvider);
  if (systemColor == null) {
    final value = await container.read(themeColorBridgeProvider).systemColor();
    if (value != null) systemColor = Color(value);
  }
  final rawColors = settings.themeColors;
  final colors = <int>[];
  for (final color in rawColors ?? defaultThemeColors) {
    if (!colors.contains(color)) colors.add(color);
  }
  final selected = decodeThemeColor(settings.paletteRaw);
  if (isLegacyThemeColor(settings.paletteRaw) &&
      selected != null &&
      !colors.contains(selected)) {
    colors.add(selected);
  }
  final mode = AppThemeMode.fromStorageValue(settings.themeModeRaw);
  final platformDark =
      WidgetsBinding.instance.platformDispatcher.platformBrightness ==
      Brightness.dark;
  final dark = switch (mode) {
    AppThemeMode.light => false,
    AppThemeMode.dark => true,
    AppThemeMode.system => platformDark,
  };
  final brightness = dark ? Brightness.dark : Brightness.light;
  final seed = themeSeedOf(selected, systemColor);
  final scheme = seededColorScheme(
    seedColor: seed,
    brightness: brightness,
  ).toPureBlack(settings.pureBlackEnabled);
  final fontFamily = settings.fontFamily;
  final fonts = settings.importedFonts;
  final fontPath = fontPathOf(fonts, fontFamily);
  final swatches = <String, List<int>>{};
  void addSwatch(int argb) {
    final colorScheme = seededColorScheme(
      seedColor: Color(argb),
      brightness: brightness,
    );
    swatches['${argb & 0xFFFFFFFF}'] = [
      colorScheme.primary.toARGB32() & 0xFFFFFFFF,
      colorScheme.secondary.toARGB32() & 0xFFFFFFFF,
      colorScheme.tertiary.toARGB32() & 0xFFFFFFFF,
    ];
  }

  addSwatch(systemColor?.toARGB32() ?? defaultPrimaryColor.toARGB32());
  addSwatch(defaultPrimaryColor.toARGB32());
  for (final color in colors) {
    addSwatch(color);
  }

  return <String, Object?>{
    'initialScreen': initialScreen,
    'pageColor': SurfaceLevel.page.colorOf(scheme).toARGB32(),
    'cardColor': SurfaceLevel.card.colorOf(scheme).toARGB32(),
    'blockColor': SurfaceLevel.block.colorOf(scheme).toARGB32(),
    'insetColor': SurfaceLevel.inset.colorOf(scheme).toARGB32(),
    'floatingColor': SurfaceLevel.floatingOf(scheme).colorOf(scheme).toARGB32(),
    'onSurface': scheme.onSurface.toARGB32(),
    'onSurfaceVariant': scheme.onSurfaceVariant.toARGB32(),
    'primary': scheme.primary.toARGB32(),
    'onPrimary': scheme.onPrimary.toARGB32(),
    'primaryContainer': scheme.primaryContainer.toARGB32(),
    'secondary': scheme.secondary.toARGB32(),
    'onSecondary': scheme.onSecondary.toARGB32(),
    'onPrimaryContainer': scheme.onPrimaryContainer.toARGB32(),
    'secondaryContainer': scheme.secondaryContainer.toARGB32(),
    'onSecondaryContainer': scheme.onSecondaryContainer.toARGB32(),
    'tertiary': scheme.tertiary.toARGB32(),
    'tertiaryContainer': scheme.tertiaryContainer.toARGB32(),
    'error': scheme.error.toARGB32(),
    'onError': scheme.onError.toARGB32(),
    'errorContainer': scheme.errorContainer.toARGB32(),
    'onErrorContainer': scheme.onErrorContainer.toARGB32(),
    'success': scheme.success.toARGB32(),
    'successContainer': scheme.successContainer.toARGB32(),
    'onSuccessContainer': scheme.onSuccessContainer.toARGB32(),
    'warning': scheme.warning.toARGB32(),
    'warningContainer': scheme.warningContainer.toARGB32(),
    'onWarningContainer': scheme.onWarningContainer.toARGB32(),
    'destructive': scheme.destructive.toARGB32(),
    'outline': scheme.outline.toARGB32(),
    'outlineVariant': scheme.outlineVariant.toARGB32(),
    'surface': scheme.surface.toARGB32(),
    'surfaceContainerLowest': scheme.surfaceContainerLowest.toARGB32(),
    'inversePrimary': scheme.inversePrimary.toARGB32(),
    'surfaceContainerHigh': scheme.surfaceContainerHigh.toARGB32(),
    'surfaceContainerHighest': scheme.surfaceContainerHighest.toARGB32(),
    'shadow': scheme.shadow.toARGB32(),
    'scrim': scheme.scrim.toARGB32(),
    'brightnessDark': dark,
    'textScale': clampTextScale(settings.textScale),
    'topInset': media.padding.top,
    'listTopPadding': 72.0,
    'bottomInset': media.padding.bottom + 16.0,
    'showBack': true,
    'fontFamily': fontFamily,
    'fontPath': fontPath,
    'locale': locale?.toLanguageTag(),
    'swatchSchemesJson': jsonEncode(swatches),
    'stringsJson': jsonEncode(strings),
  };
}

Map<String, String> _appearanceStrings(
  BuildContext context,
  Locale? locale,
) {
  final l10n = context.l10n;
  final zh = (locale?.languageCode ?? 'zh') == 'zh';
  String template(String key) => switch (key) {
    'fontFamilyDeleteConfirm' =>
      zh ? '删除「{name}」后，使用该字体的界面会回退到系统默认。' : 'After deleting "{name}", the interface falls back to the system default font.',
    'appearanceFontSizeCurrent' => zh ? '当前 {percent}%' : '{percent}% now',
    'appearanceFontImported' => zh ? '已导入 {name}' : 'Imported {name}',
    'appearanceFontDeleted' => zh ? '已删除 {name}' : 'Deleted {name}',
    'appearanceBottomBarMax' =>
      zh ? '底栏最多 {max} 项' : 'At most {max} bottom bar items',
    'appearanceBottomBarHeader' =>
      zh ? '底栏项（{count}/{max}）' : 'Bottom bar items ({count}/{max})',
    'appearanceBottomBarSelected' =>
      zh ? '已选 {count} 项，可配置 2–4 项' : '{count} selected; 2–4 are allowed',
    'backgroundGallerySubtitle' =>
      zh ? '已添加 {count} 张，最多 {max} 张' : '{count} added, up to {max}',
    'backgroundGallerySelected' => zh ? '已选择 {count} 张' : '{count} selected',
    'backgroundGalleryLimit' =>
      zh ? '图库已满，最多 {count} 张' : 'Gallery is full, up to {count} images',
    _ => '',
  };
  return {
    'appearanceTitle': l10n.appearanceTitle,
    'appearanceThemeSection': l10n.appearanceThemeSection,
    'dayNightTitle': l10n.dayNightTitle,
    'dayNightInfoLabel': l10n.dayNightInfoLabel,
    'appearancePaletteTitle': l10n.appearancePaletteTitle,
    'appearancePaletteInfoLabel': l10n.appearancePaletteInfoLabel,
    'appearanceDynamicColor': l10n.appearanceDynamicColor,
    'appearanceAddColor': l10n.appearanceAddColor,
    'appearanceColor': l10n.appearanceColor,
    'appearanceColorFormatError': l10n.appearanceColorFormatError,
    'appearanceColorExists': l10n.appearanceColorExists,
    'appearanceColorDeleteTitle': l10n.appearanceColorDeleteTitle,
    'appearanceColorDeleteMessage': l10n.appearanceColorDeleteMessage,
    'launcherIconTitle': l10n.launcherIconTitle,
    'launcherIconInfoLabel': l10n.launcherIconInfoLabel,
    'launcherIconDefault': l10n.launcherIconDefault,
    'launcherIconDefaultDescription': l10n.launcherIconDefaultDescription,
    'launcherIconAdguard': l10n.launcherIconAdguard,
    'launcherIconAdguardDescription': l10n.launcherIconAdguardDescription,
    'launcherIconApplied': l10n.launcherIconApplied,
    'launcherIconApplyFailed': l10n.launcherIconApplyFailed,
    'appearanceLayoutSection': l10n.appearanceLayoutSection,
    'appearanceFontSection': l10n.appearanceFontSection,
    'fontSystemDefault': l10n.fontSystemDefault,
    'homeOpacityTitle': l10n.homeOpacityTitle,
    'homeOpacityComponents': l10n.homeOpacityComponents,
    'homeOpacityText': l10n.homeOpacityText,
    'homeLayerPowerButton': l10n.homeLayerPowerButton,
    'homeLayerPoem': l10n.homeLayerPoem,
    'bottomBarCustomTitle': l10n.bottomBarCustomTitle,
    'bottomBarDisabled': l10n.bottomBarDisabled,
    'bottomBarHome': l10n.bottomBarHome,
    'bottomBarFeatureHub': l10n.bottomBarFeatureHub,
    'bottomBarLogDashboard': l10n.bottomBarLogDashboard,
    'bottomBarAppTraffic': l10n.bottomBarAppTraffic,
    'bottomBarNetworkTools': l10n.bottomBarNetworkTools,
    'bottomBarSettings': l10n.bottomBarSettings,
    'bottomBarMinimumHint': l10n.bottomBarMinimumHint,
    'appearanceBottomBarStyle': l10n.appearanceBottomBarStyle,
    'appearanceBottomBarStyleFloating': l10n.appearanceBottomBarStyleFloating,
    'appearanceBottomBarStyleDocked': l10n.appearanceBottomBarStyleDocked,
    'bottomBarStyleFloating': l10n.bottomBarStyleFloating,
    'bottomBarStyleDocked': l10n.bottomBarStyleDocked,
    'appearanceBackgroundSection': l10n.appearanceBackgroundSection,
    'backgroundTitle': l10n.backgroundTitle,
    'backgroundSection': l10n.backgroundSection,
    'backgroundEnable': l10n.backgroundEnable,
    'backgroundEmpty': l10n.backgroundEmpty,
    'backgroundEmptyDescription': l10n.backgroundEmptyDescription,
    'backgroundAddImage': l10n.backgroundAddImage,
    'backgroundGallery': l10n.backgroundGallery,
    'backgroundEffectSection': l10n.backgroundEffectSection,
    'backgroundEffectTop': l10n.backgroundEffectTop,
    'backgroundEffectClear': l10n.backgroundEffectClear,
    'backgroundEffectMuted': l10n.backgroundEffectMuted,
    'backgroundEffectBlur': l10n.backgroundEffectBlur,
    'backgroundEffectFade': l10n.backgroundEffectFade,
    'backgroundEffectOriginal': l10n.backgroundEffectOriginal,
    'backgroundFocusSection': l10n.backgroundFocusSection,
    'backgroundAdjustSection': l10n.backgroundAdjustSection,
    'backgroundFade': l10n.backgroundFade,
    'backgroundTitleFade': l10n.backgroundTitleFade,
    'backgroundBlurValue': l10n.backgroundBlurValue,
    'backgroundOpacitySection': l10n.backgroundOpacitySection,
    'backgroundCardOpacity': l10n.backgroundCardOpacity,
    'backgroundAuto': l10n.backgroundAuto,
    'backgroundResetAuto': l10n.backgroundResetAuto,
    'backgroundLegible': l10n.backgroundLegible,
    'backgroundSeparate': l10n.backgroundSeparate,
    'backgroundGalleryDelete': l10n.backgroundGalleryDelete,
    'backgroundGalleryEdit': l10n.backgroundGalleryEdit,
    'backgroundImageInUse': l10n.backgroundImageInUse,
    'backgroundDeleteTitle': l10n.backgroundDeleteTitle,
    'backgroundDeleteConfirm': l10n.backgroundDeleteConfirm,
    'backgroundImportFailed': l10n.backgroundImportFailed,
    'appearanceFeedbackMotionTitle': l10n.appearanceFeedbackMotionTitle,
    'appearanceFeedbackSection': l10n.appearanceFeedbackSection,
    'appearancePureBlack': l10n.appearancePureBlack,
    'appearanceHaptic': l10n.appearanceHaptic,
    'appearanceMotionSection': l10n.appearanceMotionSection,
    'appearanceTabTransition': l10n.appearanceTabTransition,
    'appearanceLiquidGlass': l10n.appearanceLiquidGlass,
    'tabTransitionNone': l10n.tabTransitionNone,
    'tabTransitionFade': l10n.tabTransitionFade,
    'tabTransitionSlide': l10n.tabTransitionSlide,
    'tabTransitionScale': l10n.tabTransitionScale,
    'glassModeUltra': l10n.glassModeUltra,
    'commonOff': l10n.commonOff,
    'appearanceHomeNotificationSection':
      l10n.appearanceHomeNotificationSection,
    'homeSentenceTitle': l10n.homeSentenceTitle,
    'appearanceNotification': l10n.appearanceNotification,
    'notificationPersistentSection': l10n.notificationPersistentSection,
    'notificationPersistent': l10n.notificationPersistent,
    'notificationStatsSection': l10n.notificationStatsSection,
    'notificationStatsEmpty': l10n.notificationStatsEmpty,
    'notificationStatsHidden': l10n.notificationStatsHidden,
    'notificationStatTotal': l10n.notificationStatTotal,
    'logPassed': l10n.logPassed,
    'logFiltered': l10n.logFiltered,
    'commonFailed': l10n.commonFailed,
    'logCacheHits': l10n.logCacheHits,
    'commonRewrite': l10n.commonRewrite,
    'notificationStatSpeed': l10n.notificationStatSpeed,
    'notificationTextSection': l10n.notificationTextSection,
    'notificationTextRunning': l10n.notificationTextRunning,
    'notificationTextStopped': l10n.notificationTextStopped,
    'notificationTextHint': l10n.notificationTextHint,
    'notificationPermissions': l10n.notificationPermissions,
    'notificationSystemPermission': l10n.notificationSystemPermission,
    'fontFamilyTitle': l10n.fontFamilyTitle,
    'appearanceFontSizeLabel': l10n.appearanceFontSizeLabel,
    'fontFamilyImport': l10n.fontFamilyImport,
    'fontFamilyReading': l10n.fontFamilyReading,
    'fontFamilyPickFile': l10n.fontFamilyPickFile,
    'fontFamilyDeleteTitle': l10n.fontFamilyDeleteTitle,
    'fontSizeRestoreDefaults': l10n.fontSizeRestoreDefaults,
    'fontSizePresets': l10n.fontSizePresets,
    'fontSizePreview': l10n.fontSizePreview,
    'fontSizeSmall': l10n.fontSizeSmall,
    'fontSizeStandard': l10n.fontSizeStandard,
    'fontSizeLarge': l10n.fontSizeLarge,
    'fontSizeExtraLarge': l10n.fontSizeExtraLarge,
    'appearancePoem': l10n.appearancePoem,
    'appearancePoemBody': l10n.appearancePoemBody,
    'commonFollowSystem': l10n.commonFollowSystem,
    'themeModeLight': l10n.themeModeLight,
    'themeModeDark': l10n.themeModeDark,
    'commonEnabled': l10n.commonEnabled,
    'commonDisabled': l10n.commonDisabled,
    'commonDelete': l10n.commonDelete,
    'commonCancel': l10n.commonCancel,
    'uiCancel': l10n.uiCancel,
    'commonSave': l10n.commonSave,
    'fontCustomName': l10n.fontCustomName,
    'fontReadFailed': l10n.fontReadFailed,
    'fontParseFailed': l10n.fontParseFailed,
    'commonReset': l10n.commonReset,
    'commonSelectAll': l10n.commonSelectAll,
    'commonGotIt': l10n.commonGotIt,
    'errorSeverityInfo': l10n.errorSeverityInfo,
    'errorSeverityWarning': l10n.errorSeverityWarning,
    'errorSeverityError': l10n.errorSeverityError,
    'commonSuccess': l10n.commonSuccess,
    'taglineRunning': l10n.taglineRunning,
    'taglineStopped': l10n.taglineStopped,
    for (final key in const [
      'fontFamilyDeleteConfirm',
      'appearanceFontSizeCurrent',
      'appearanceFontImported',
      'appearanceFontDeleted',
      'appearanceBottomBarMax',
      'appearanceBottomBarHeader',
      'appearanceBottomBarSelected',
      'backgroundGallerySubtitle',
      'backgroundGallerySelected',
      'backgroundGalleryLimit',
    ])
      key: template(key),
  };
}
