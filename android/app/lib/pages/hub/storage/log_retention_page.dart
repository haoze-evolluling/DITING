library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/log_mode_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// 「日志模式」及其子页面（自动清理）已迁移为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/logmode/`。
Map<String, Object?> logModePayload(
  BuildContext context,
  ProviderContainer container, {
  required String screen,
  String categoryId = 'dnsLogs',
}) {
  final l10n = context.l10n;
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'screen': screen,
    'categoryId': categoryId,
    'strings': <String, Object?>{
      'title': l10n.logRetentionTitle,
      'dnsLogs': l10n.logRetentionDnsLogs,
      'overlay': l10n.logRetentionOverlay,
      'overlayLogs': l10n.logRetentionOverlayLogs,
      'cleanup': l10n.logRetentionCleanup,
      'autoCleanup': l10n.logRetentionAutoCleanup,
      'modeAll': l10n.logModeAllLabel,
      'modeBlocked': l10n.logModeBlockedLabel,
      'modeOff': l10n.logModeOffLabel,
      'sizeTitle': l10n.floatingLogSizeTitle,
      'sizeSmall': l10n.floatingLogSizeSmall,
      'sizeMedium': l10n.floatingLogSizeMedium,
      'sizeLarge': l10n.floatingLogSizeLarge,
      'opacity': l10n.floatingLogOpacity,
      'permissionTitle': l10n.floatingLogPermissionTitle,
      'permissionGranted': l10n.floatingLogPermissionGranted,
      'permissionMissing': l10n.floatingLogPermissionMissing,
      'autoTitle': l10n.autoCleanupTitle,
      'categoriesSection': l10n.autoCleanupCategoriesSection,
      'disabled': l10n.autoCleanupDisabled,
      'everyDay': l10n.autoCleanupEveryDay,
      'cycle': l10n.autoCleanupCycleDays(0).replaceFirst('0', '{days}'),
      'cycleTitle': l10n.autoCleanupCycle,
      'time': l10n.autoCleanupTime,
      'policy': l10n.autoCleanupPolicy,
      'enabled': l10n.autoCleanupEnabled,
      'useDays': l10n.autoCleanupUseDays,
      'keepDays': l10n.autoCleanupKeepDays,
      'daysUnit': l10n.autoCleanupDaysUnit,
      'useMaxRows': l10n.autoCleanupUseMaxRows,
      'useMaxFiles': l10n.autoCleanupUseMaxFiles,
      'maxRows': l10n.autoCleanupMaxRows,
      'maxFiles': l10n.autoCleanupMaxFiles,
      'rowsUnit': l10n.autoCleanupRowsUnit,
      'filesUnit': l10n.autoCleanupFilesUnit,
      'policyDays': l10n.autoCleanupPolicyDays(0).replaceFirst('0', '{days}'),
      'policyDaysFiles': l10n
          .autoCleanupPolicyDaysFiles(0)
          .replaceFirst('0', '{days}'),
      'policyRows': l10n.autoCleanupPolicyRows(0).replaceFirst('0', '{count}'),
      'policyFiles': l10n
          .autoCleanupPolicyFiles(0)
          .replaceFirst('0', '{count}'),
      'summary': l10n.autoCleanupSummary('{schedule}', '{policy}'),
      'policyRequired': l10n.autoCleanupPolicyRequired,
      'range': l10n
          .autoCleanupRange(0, 0)
          .replaceFirst('0', '{min}')
          .replaceFirst('0', '{max}'),
      'fileNote': l10n.autoCleanupFileNote,
      'interval': l10n.autoCleanupInterval,
      'categoryDnsLogs': l10n.autoCleanupCategoryDnsLogs,
      'categoryHttpLogs': l10n.autoCleanupCategoryHttpLogs,
      'categoryRaceLogs': l10n.autoCleanupCategoryRaceLogs,
      'categoryBootstrapLogs': l10n.autoCleanupCategoryBootstrapLogs,
      'categoryTrafficStats': l10n.autoCleanupCategoryTrafficStats,
      'categoryRuntimeLogs': l10n.autoCleanupCategoryRuntimeLogs,
      'categoryCrashLogs': l10n.autoCleanupCategoryCrashLogs,
      'categoryDnsCache': l10n.autoCleanupCategoryDnsCache,
      'commonConfirm': l10n.commonConfirm,
      'commonCancel': l10n.commonCancel,
    },
  };
}

class LogRetentionLauncherPage extends StatelessWidget {
  const LogRetentionLauncherPage({super.key});

  @override
  Widget build(BuildContext context) =>
      const _LogModeLauncher(method: 'openLogMode', screen: 'main');
}

class AutoCleanupLauncherPage extends StatelessWidget {
  const AutoCleanupLauncherPage({super.key});

  @override
  Widget build(BuildContext context) =>
      const _LogModeLauncher(method: 'openAutoCleanup', screen: 'autoCleanup');
}

class AutoCleanupCategoryLauncherPage extends StatelessWidget {
  const AutoCleanupCategoryLauncherPage({
    super.key,
    required this.categoryId,
  });

  final String categoryId;

  @override
  Widget build(BuildContext context) => _LogModeLauncher(
    method: 'openAutoCleanupCategory',
    screen: 'autoCleanupCategory',
    categoryId: categoryId,
  );
}

class _LogModeLauncher extends ConsumerStatefulWidget {
  const _LogModeLauncher({
    required this.method,
    required this.screen,
    this.categoryId = '',
  });

  final String method;
  final String screen;
  final String categoryId;

  @override
  ConsumerState<_LogModeLauncher> createState() => _LogModeLauncherState();
}

class _LogModeLauncherState extends ConsumerState<_LogModeLauncher> {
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
          .read(logModeBridgeProvider)
          .open(
            widget.method,
            logModePayload(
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
