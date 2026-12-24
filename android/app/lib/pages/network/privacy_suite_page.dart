library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/network_pages_bridge.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 「隐私保护」页已重构为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/networkpages/`。
///
/// Flutter 侧只负责把主题、字号缩放、字体与本地化文案组装成界面快照并启动该
/// Activity；开关读写由原生侧直接完成。
Map<String, Object?> privacySuitePayload(
  BuildContext context,
  ProviderContainer container,
) {
  final l10n = context.l10n;
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'title': l10n.privacySuiteTitle,
    'section': l10n.privacyDnsSection,
    'blockHttpsSvcb': l10n.privacyBlockHttpsSvcb,
    'rebinding': l10n.privacyRebinding,
  };
}

/// 启动「隐私保护」Activity。
Future<void> openPrivacySuite(BuildContext context) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(networkPagesBridgeProvider)
      .openPrivacy(privacySuitePayload(context, container));
}
