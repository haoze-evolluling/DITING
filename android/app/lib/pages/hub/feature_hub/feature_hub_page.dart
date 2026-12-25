import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/tab_pages_bridge.dart';
import 'package:diting_android/state/feature_hub_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/glyph_lookup.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

/// 「功能中心」页已迁移为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/featurehub/`。
Map<String, Object?> featureHubPayload(
  BuildContext context,
  ProviderContainer container,
) {
  final l10n = context.l10n;
  final categories = container.read(visibleFeatureCategoriesProvider(l10n));
  final showHint = container.read(logLongPressHintProvider);
  final hint = l10n.featureHubLongPress;
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    ...tabDockPayload(container, l10n, TabPageKey.hub),
    'page': TabPageKey.hub,
    'title': l10n.bottomBarFeatureHub,
    'searchTooltip': l10n.searchTitle,
    'categories': [
      for (final category in categories)
        {
          'title': category.title,
          'cards': [
            for (final card in category.cards)
              {
                'title': card.title,
                'description': card.description,
                'glyph': glyphByName(card.glyphName).codePoint,
                'route': card.route,
                'longPressRoute': card.longPressRoute,
                'hint': card.longPressRoute != null && showHint ? hint : null,
              },
          ],
        },
    ],
  };
}

/// 功能中心页的启动页：本页内容由原生 Activity 承载。
class FeatureHubLauncherPage extends ConsumerStatefulWidget {
  const FeatureHubLauncherPage({super.key});

  @override
  ConsumerState<FeatureHubLauncherPage> createState() =>
      _FeatureHubLauncherPageState();
}

class _FeatureHubLauncherPageState
    extends ConsumerState<FeatureHubLauncherPage>
    with PageVisibilityMixin<FeatureHubLauncherPage> {
  bool _dispatching = false;

  @override
  void onPageVisibilityChanged(bool visible) {
    if (!visible) return;
    WidgetsBinding.instance.addPostFrameCallback((_) => _open());
  }

  Future<void> _open() async {
    if (_dispatching || !mounted) return;
    _dispatching = true;
    try {
      final container = ProviderScope.containerOf(context, listen: false);
      await container
          .read(tabPagesBridgeProvider)
          .open(featureHubPayload(context, container));
    } finally {
      _dispatching = false;
    }
  }

  @override
  Widget build(BuildContext context) =>
      ColoredBox(color: Theme.of(context).colorScheme.surfaceContainer);
}
