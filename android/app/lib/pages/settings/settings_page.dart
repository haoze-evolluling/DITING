library;

import 'dart:convert';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/fonts/font_repository.dart';
import 'package:diting_android/data/native/other_settings_bridge.dart';
import 'package:diting_android/pages/mode/mode_onboarding_page.dart';
import 'package:diting_android/pages/mode/mode_select_page.dart';
import 'package:diting_android/pages/system/developer_page.dart';
import 'package:diting_android/pages/system/language_settings_page.dart';
import 'package:diting_android/state/appearance_extra_providers.dart';
import 'package:diting_android/state/font_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

/// 「其他设置」页已重构为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/othersettings/`。
///
/// Flutter 侧只负责把主题、字号缩放、字体与本地化文案组装成界面快照并启动该
/// Activity；Activity 里的子入口动作会经 MainActivity 携带路由回到 Flutter 路由栈。
Map<String, Object?> otherSettingsPayload(
  BuildContext context,
  ProviderContainer container,
) {
  final scheme = Theme.of(context).colorScheme;
  final media = MediaQuery.of(context);
  final l10n = context.l10n;
  final fontFamily = container.read(selectedFontFamilyProvider);
  final fonts = container.read(importedFontsProvider);
  return <String, Object?>{
    'title': l10n.hubOtherSettings,
    'devOptions': l10n.devOptions,
    'runSection': l10n.settingsRunSection,
    'workMode': l10n.workModeSettingTitle,
    'guide': l10n.workModeGuideTitle,
    'systemSection': l10n.settingsSystemSection,
    'language': l10n.languageTitle,
    'pageColor': SurfaceLevel.page.colorOf(scheme).toARGB32(),
    'cardColor': SurfaceLevel.card.colorOf(scheme).toARGB32(),
    'insetColor': SurfaceLevel.inset.colorOf(scheme).toARGB32(),
    'onSurface': scheme.onSurface.toARGB32(),
    'onSurfaceVariant': scheme.onSurfaceVariant.toARGB32(),
    'textScale': media.textScaler.scale(1),
    'topInset': media.padding.top,
    'listTopPadding': context.appBarInset,
    'bottomInset': DockInsetScope.of(context),
    'showBack': ModalRoute.of(context)?.impliesAppBarDismissal ?? false,
    'fontFamily': fontFamily,
    'fontPath': fontPathOf(fonts, fontFamily),
    'subModeSelect': jsonEncode(
      modeSelectPayload(context, container, showBack: true),
    ),
    'subOnboarding': jsonEncode(
      modeOnboardingPayload(context, container, showBack: true),
    ),
    'subLanguage': jsonEncode(
      languageSettingsPayload(context, container),
    ),
    'subDeveloper': jsonEncode(
      developerPayload(context, container),
    ),
  };
}

/// 启动「其他设置」Activity。
Future<void> openOtherSettings(BuildContext context) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(otherSettingsBridgeProvider)
      .open(otherSettingsPayload(context, container));
}
