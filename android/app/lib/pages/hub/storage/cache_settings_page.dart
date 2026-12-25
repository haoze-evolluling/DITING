library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/dns_pages_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// 「DNS 缓存」设置页已迁移为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/dnspages/`。
Map<String, Object?> dnsCachePayload(
  BuildContext context,
  ProviderContainer container,
) {
  final l10n = context.l10n;
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'title': l10n.cacheSettingsTitle,
    'section': l10n.cacheSection,
    'localDns': l10n.cacheLocalDns,
    'presetSection': l10n.cachePresetSection,
    'conservativeName': l10n.cachePresetConservativeName,
    'conservativeSummary': l10n.cachePresetConservativeSummary,
    'standardName': l10n.cachePresetStandardName,
    'standardSummary': l10n.cachePresetStandardSummary,
    'aggressiveName': l10n.cachePresetAggressiveName,
    'aggressiveSummary': l10n.cachePresetAggressiveSummary,
    'customName': l10n.cachePresetCustomName,
    'customSummary': l10n.cachePresetCustomSummary,
    'multiplier': l10n.cachePresetMultiplier('{value}'),
    'example': l10n
        .cachePresetExample(123456789, 987654321)
        .replaceAll('123456789', '{upstream}')
        .replaceAll('987654321', '{cached}'),
    'recommended': l10n.cachePresetRecommended,
    'customScaleLabel': l10n.cacheCustomScaleLabel,
    'customScaleHint': l10n.cacheCustomScaleHint,
  };
}

/// 启动「DNS 缓存」Activity。
Future<void> openDnsCache(BuildContext context) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(dnsPagesBridgeProvider)
      .open('openCache', dnsCachePayload(context, container));
}

/// 通过路由进入「DNS 缓存」时的宿主页：立即打开原生 Activity，返回 Flutter 后收起当前路由。
class DnsCacheLauncherPage extends ConsumerStatefulWidget {
  const DnsCacheLauncherPage({super.key});

  @override
  ConsumerState<DnsCacheLauncherPage> createState() =>
      _DnsCacheLauncherPageState();
}

class _DnsCacheLauncherPageState extends ConsumerState<DnsCacheLauncherPage> {
  bool _dispatched = false;
  bool _opened = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _open());
  }

  Future<void> _open() async {
    if (_dispatched || !mounted) return;
    _dispatched = true;
    try {
      _opened = true;
      await openDnsCache(context);
    } finally {
      _dispatched = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(nativePrefsSyncProvider, (_, _) {
      if (!mounted || !_opened) return;
      _opened = false;
      if (context.canPop()) {
        context.pop();
      } else {
        context.go('/');
      }
    });
    return ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
  }
}
