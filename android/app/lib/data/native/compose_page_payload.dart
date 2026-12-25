library;

import 'package:diting_android/data/fonts/font_repository.dart';
import 'package:diting_android/state/appearance_extra_providers.dart';
import 'package:diting_android/state/font_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

/// 原生 Compose 页面共享的界面快照字段：主题色、字号缩放、字体与窗口边距。
///
/// 与 `OutboundProxyUiState` / `OtherSettingsUiState` 消费的键名保持一致。
Map<String, Object?> composePageChromePayload(
  BuildContext context,
  ProviderContainer container,
) {
  final scheme = Theme.of(context).colorScheme;
  final media = MediaQuery.of(context);
  final fontFamily = container.read(selectedFontFamilyProvider);
  final fonts = container.read(importedFontsProvider);
  return <String, Object?>{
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
    'surface': scheme.surface.toARGB32(),
    'surfaceContainerHigh': scheme.surfaceContainerHigh.toARGB32(),
    'surfaceContainerHighest': scheme.surfaceContainerHighest.toARGB32(),
    'shadow': scheme.shadow.toARGB32(),
    'scrim': scheme.scrim.toARGB32(),
    'brightnessDark': scheme.brightness == Brightness.dark,
    'textScale': media.textScaler.scale(1),
    'topInset': media.padding.top,
    'listTopPadding': context.appBarInset,
    'bottomInset': DockInsetScope.of(context),
    'showBack': true,
    'fontFamily': fontFamily,
    'fontPath': fontPathOf(fonts, fontFamily),
    'locale': Localizations.maybeLocaleOf(context)?.toLanguageTag(),
  };
}
