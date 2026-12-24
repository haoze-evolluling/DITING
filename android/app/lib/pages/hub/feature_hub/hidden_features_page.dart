library;

import 'dart:convert';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/hidden_features_bridge.dart';
import 'package:diting_android/state/feature_hub_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 「隐藏功能」页已重构为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/hiddenfeatures/`。
///
/// Flutter 侧只负责把主题、字号缩放、字体、当前模式下的功能分组与本地化文案组装成
/// 界面快照并启动该 Activity；隐藏集合由原生侧直接读写 SharedPreferences。
Map<String, Object?> hiddenFeaturesPayload(
  BuildContext context,
  ProviderContainer container,
) {
  final l10n = context.l10n;
  final mode = container.read(workModeProvider);
  final groups = hiddenFeaturesByCategory(
    l10n: l10n,
    excludedKeys: excludedFeatureKeysFor(mode),
  );
  final sections = <Map<String, Object?>>[
    for (final entry in groups.entries)
      <String, Object?>{
        'title': entry.key,
        'items': [
          for (final feature in entry.value)
            <String, Object?>{
              'key': feature.key,
              'title': feature.title,
              'glyph': feature.glyphName,
            },
        ],
      },
  ];
  final seedKeys = hiddenKeysOfCategories(
    simpleModeHiddenCategoryIds,
    l10n: l10n,
  ).toList()..sort();
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'title': l10n.hiddenFeaturesTitle,
    'reset': l10n.hiddenFeaturesReset,
    'sections': jsonEncode(sections),
    'simpleSeedKeys': jsonEncode(seedKeys),
  };
}

/// 启动「隐藏功能」Activity。
Future<void> openHiddenFeatures(BuildContext context) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(hiddenFeaturesBridgeProvider)
      .open(hiddenFeaturesPayload(context, container));
}
