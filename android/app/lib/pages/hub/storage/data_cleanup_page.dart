library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/cleanup/cleanup_categories.dart';
import 'package:diting_android/data/cleanup/cleanup_models.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/data_cleanup_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// 「数据清理」及其分类页已迁移为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/datacleanup/`。
Map<String, Object?> dataCleanupPayload(
  BuildContext context,
  ProviderContainer container, {
  required String screen,
  String categoryId = 'runtime',
}) {
  final l10n = context.l10n;
  Map<String, Object?> actionPayload(CleanupAction action) => {
    'name': action.name,
    'title': action.title(l10n),
    'confirm': action.confirmText(l10n),
    'exitsApp': action.exitsApp,
  };
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'screen': screen,
    'categoryId': categoryId,
    'categories': [
      for (final category in CleanupCategory.values)
        {
          'id': category.id,
          'title': category.title(l10n),
          'actions': [for (final action in category.actions) actionPayload(action)],
        },
    ],
    'danger': actionPayload(CleanupAction.allData),
    'strings': <String, Object?>{
      'title': l10n.devDataCleanup,
      'categorySection': l10n.cleanupCategorySection,
      'itemsSection': l10n.cleanupCategoryItemsSection,
      'dangerSection': l10n.cleanupDangerSection,
      'running': l10n.cleanupRunning('{title}'),
      'itemCount': l10n
          .cleanupCategoryItemsCount(0)
          .replaceFirst('0', '{count}'),
      'restartTitle': l10n.cleanupRestartTitle,
      'restartBody': l10n.cleanupRestartBody,
      'quitNow': l10n.devQuitNow,
      'commonConfirm': l10n.commonConfirm,
      'cancel': l10n.uiCancel,
      'infoTitle': l10n.errorSeverityInfo,
      'successTitle': l10n.commonSuccess,
      'warningTitle': l10n.errorSeverityWarning,
      'errorTitle': l10n.errorSeverityError,
      'gotIt': l10n.commonGotIt,
    },
  };
}

class DataCleanupLauncherPage extends StatelessWidget {
  const DataCleanupLauncherPage({super.key});

  @override
  Widget build(BuildContext context) =>
      const _DataCleanupLauncher(method: 'openDataCleanup', screen: 'main');
}

class DataCleanupCategoryLauncherPage extends StatelessWidget {
  const DataCleanupCategoryLauncherPage({super.key, required this.categoryId});

  final String categoryId;

  @override
  Widget build(BuildContext context) => _DataCleanupLauncher(
    method: 'openDataCleanupCategory',
    screen: 'category',
    categoryId: categoryId,
  );
}

class _DataCleanupLauncher extends ConsumerStatefulWidget {
  const _DataCleanupLauncher({
    required this.method,
    required this.screen,
    this.categoryId = 'runtime',
  });

  final String method;
  final String screen;
  final String categoryId;

  @override
  ConsumerState<_DataCleanupLauncher> createState() =>
      _DataCleanupLauncherState();
}

class _DataCleanupLauncherState extends ConsumerState<_DataCleanupLauncher> {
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
      final container = ProviderScope.containerOf(context, listen: false);
      await container
          .read(dataCleanupBridgeProvider)
          .open(
            widget.method,
            dataCleanupPayload(
              context,
              container,
              screen: widget.screen,
              categoryId: widget.categoryId,
            ),
          );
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
