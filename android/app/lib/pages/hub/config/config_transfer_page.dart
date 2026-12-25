library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/config_transfer_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/pages/hub/config/config_transfer_requests.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// 「备份与迁移」页及其全部子页面（配置导入导出、自动备份、备份历史、
/// WebDAV 云同步）已迁移为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/configtransfer/`。
///
/// Flutter 侧只负责把主题快照、本地化文案与当前自动备份/历史/WebDAV 状态下发给原生；
/// 导出、导入、立即备份、恢复与 WebDAV 操作仍复用 Flutter 侧既有实现，
/// 并由原生侧发起调用。
Map<String, Object?> configTransferPayload(
  BuildContext context,
  ProviderContainer container, {
  String initialScreen = 'main',
}) {
  final l10n = context.l10n;
  final ui = UiLocalizations.of(context);
  final zh = Localizations.maybeLocaleOf(context)?.languageCode == 'zh';
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    ...configTransferStatePayload(container, l10n),
    'initialScreen': initialScreen,
    'titleMain': l10n.transferTitle,
    'titleIo': l10n.transferIoTitle,
    'titleAuto': l10n.transferAutoBackupSection,
    'titleHistory': l10n.transferHistoryTitle,
    'titleWebdav': l10n.transferWebdav,
    'autoDisabled': l10n.transferAutoDisabled,
    'historyEmpty': l10n.transferHistoryEmpty,
    'historyEmptyHint': l10n.transferHistoryEmptyHint,
    'historyLoading': l10n.transferHistoryLoading,
    'historyLoadFailed': l10n.transferHistoryLoadFailed,
    'historySection': l10n.transferHistorySection,
    'historyRestoreTitle': l10n.transferHistoryRestoreTitle,
    'historyRestoreBodyTemplate': l10n.transferHistoryRestoreBody('{time}'),
    'ioSelectAll': l10n.commonSelectAll,
    'ioDeselectAll': l10n.transferDeselectAll,
    'ioSectionAppConfig': l10n.transferSectionAppConfig,
    'ioSectionRules': l10n.transferSectionRules,
    'ioSectionAppControl': l10n.transferSectionAppControl,
    'ioSectionPersonal': l10n.transferSectionPersonal,
    'ioSectionImportExport': l10n.transferImportExportSection,
    'ioExport': l10n.transferExportJson,
    'ioExportHintNone': l10n.transferExportHintNone,
    // 以占位数字取得含数量的模板，由原生侧替换为实际数量。
    'ioExportHintTemplate': l10n
        .transferExportHintCount(123456789)
        .replaceAll('123456789', '{count}'),
    'ioImport': l10n.transferImportJson,
    'ioBusyExporting': l10n.transferBusyExporting,
    'ioBusyPickingImport': l10n.transferBusyPickingImport,
    'ioImportTitle': l10n.transferImportTitle,
    'ioImportCancelled': l10n.transferImportCancelled,
    'groupProviders': l10n.backupGroupProviders,
    'groupBootstrap': l10n.backupGroupBootstrap,
    'groupCache': l10n.backupGroupCache,
    'groupOutbound': l10n.backupGroupOutbound,
    'groupSubscriptions': l10n.backupGroupSubscriptions,
    'groupDomainRules': l10n.backupGroupDomainRules,
    'groupRewriteDomain': l10n.backupGroupRewriteDomain,
    'groupRewriteCname': l10n.backupGroupRewriteCname,
    'groupAddressRules': l10n.backupGroupAddressRules,
    'groupExcluded': l10n.backupGroupExcluded,
    'groupBlocked': l10n.backupGroupBlocked,
    'groupAllowlist': l10n.backupGroupAllowlist,
    'groupHttpInspection': l10n.backupGroupHttpInspection,
    'groupAppearance': l10n.backupGroupAppearance,
    'groupSystem': l10n.backupGroupSystem,
    'autoSettingsSection': l10n.transferAutoBackupSettingsSection,
    'autoSwitch': l10n.transferAutoBackupSwitch,
    'autoInterval': l10n.transferAutoBackupInterval,
    'autoIntervalDialogTitle': l10n.transferAutoBackupIntervalDialogTitle,
    'autoHoursUnit': l10n.transferAutoBackupHoursUnit,
    'autoIntervalInvalid': l10n.transferAutoBackupIntervalInvalid(
      LegacyBackupSettings.minAutoBackupIntervalHours,
      LegacyBackupSettings.maxAutoBackupIntervalHours,
    ),
    'autoRetention': l10n.transferAutoBackupRetention,
    'autoRetentionDialogTitle': l10n.transferAutoBackupRetentionDialogTitle,
    'autoDaysUnit': l10n.transferAutoBackupDaysUnit,
    'autoRetentionInvalid': l10n.transferAutoBackupRetentionInvalid(
      LegacyBackupSettings.minAutoBackupRetentionDays,
      LegacyBackupSettings.maxAutoBackupRetentionDays,
    ),
    'autoStatus': l10n.transferAutoBackupStatus,
    'autoNever': l10n.transferAutoBackupNever,
    'autoNow': l10n.transferAutoBackupNow,
    'autoBusy': l10n.transferAutoBackupBusy,
    'autoRestoreLast': l10n.transferAutoBackupRestoreLast,
    'autoRestoreNoBackup': l10n.transferAutoBackupRestoreNoBackup,
    'autoRestoreConfirmTitle': l10n.transferAutoBackupRestoreConfirmTitle,
    'autoRestoreConfirmBodyTemplate': l10n.transferAutoBackupRestoreConfirmBody(
      '{time}',
    ),
    'restore': l10n.transferRestore,
    'autoRestoreBusy': l10n.transferAutoBackupRestoreBusy,
    'restoreResultTitle': l10n.transferRestoreResultTitle,
    'restoreDoneChip': l10n.transferRestoreDoneChip,
    'restoreFailedChip': l10n.transferRestoreFailedChip,
    'webdavClearConfig': l10n.webdavClearConfig,
    'webdavServer': l10n.webdavServer,
    'webdavUsername': l10n.webdavUsername,
    'webdavPassword': l10n.webdavPassword,
    'webdavPath': l10n.webdavPath,
    'webdavTest': l10n.webdavTest,
    'webdavUpload': l10n.webdavUpload,
    'webdavDownload': l10n.webdavDownload,
    'webdavHintIdle': l10n.webdavHintIdle,
    'webdavHintConnecting': l10n.webdavHintConnecting,
    'webdavHintConnected': l10n.webdavHintConnected,
    'webdavHintFailed': l10n.webdavHintFailed,
    'davStatusIdle': l10n.davStatusIdle,
    'davStatusConnecting': l10n.davStatusConnecting,
    'davStatusConnected': l10n.davStatusConnected,
    'davStatusFailed': l10n.davStatusFailed,
    'showPassword': ui.showPassword,
    'hidePassword': ui.hidePassword,
    'cancel': l10n.commonCancel,
    'confirm': l10n.commonConfirm,
    'done': l10n.transferDone,
    'submit': ui.submit,
    'gotIt': l10n.commonGotIt,
    'noticeInfo': l10n.errorSeverityInfo,
    'noticeSuccess': l10n.commonSuccess,
    'noticeWarning': l10n.errorSeverityWarning,
    'noticeError': l10n.errorSeverityError,
    'genericRetry': zh ? '操作失败，请稍后重试' : 'Operation failed, please try again later',
  };
}

/// 启动「备份与迁移」Activity。
Future<void> openConfigTransferPage(
  BuildContext context, {
  String initialScreen = 'main',
}) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(configTransferBridgeProvider)
      .open(
        configTransferPayload(
          context,
          container,
          initialScreen: initialScreen,
        ),
      );
}

/// 通过路由进入「备份与迁移」时的宿主页：立即打开原生 Activity，返回 Flutter 后收起当前路由。
class ConfigTransferLauncherPage extends ConsumerStatefulWidget {
  const ConfigTransferLauncherPage({super.key, this.initialScreen = 'main'});

  final String initialScreen;

  @override
  ConsumerState<ConfigTransferLauncherPage> createState() =>
      _ConfigTransferLauncherPageState();
}

class _ConfigTransferLauncherPageState
    extends ConsumerState<ConfigTransferLauncherPage> {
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
      await openConfigTransferPage(context, initialScreen: widget.initialScreen);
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
