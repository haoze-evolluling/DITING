library;

import 'dart:convert';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/language_settings_bridge.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 「语言设置」页已重构为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/languagesettings/`。
///
/// Flutter 侧把中英文两套页面文案与主题快照下发给原生；原生切换语言后即时刷新
/// 本页文案，返回 Flutter 时再同步语言模式并重建整个应用语言。
Map<String, Object?> languageSettingsPayload(
  BuildContext context,
  ProviderContainer container,
) {
  Map<String, Object?> stringsOf(AppL10n l10n) => <String, Object?>{
    'title': l10n.languageTitle,
    'section': l10n.languageInterfaceSection,
    'rowTitle': l10n.languageTitle,
    'optionSystem': l10n.commonFollowSystem,
    'optionChinese': l10n.languageChinese,
    'optionEnglish': l10n.languageEnglish,
  };
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'showBack': true,
    'stringsZh': jsonEncode(stringsOf(lookupAppL10n(const Locale('zh')))),
    'stringsEn': jsonEncode(stringsOf(lookupAppL10n(const Locale('en')))),
  };
}

/// 启动「语言设置」Activity。
Future<void> openLanguageSettings(BuildContext context) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(languageSettingsBridgeProvider)
      .open(languageSettingsPayload(context, container));
}
