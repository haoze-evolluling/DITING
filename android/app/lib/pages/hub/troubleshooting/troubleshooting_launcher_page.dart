library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/troubleshooting_page_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// 「故障排查」及其子页面已迁移为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 界面代码见 `android/app/src/main/kotlin/com/haoze/diting/troubleshooting/`。
Map<String, Object?> troubleshootingPayload(
  BuildContext context,
  ProviderContainer container, {
  required String screen,
  String initialTab = 'issues',
  String code = '',
  String logKind = 'runtime',
  String logName = '',
}) {
  final l10n = context.l10n;
  String count(String text) => text.replaceFirst('0', '{count}');
  final dropped = l10n.troubleshootDropped(0, '{failed}', 0, '{split}');
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'screen': screen,
    'initialTab': initialTab,
    'code': code,
    'logKind': logKind,
    'logName': logName,
    'strings': <String, Object?>{
      'title': l10n.troubleshootTitle,
      'tabEvents': l10n.troubleshootEventsTitle,
      'tabCodes': l10n.errorCodesTitle,
      'tabLogs': l10n.troubleshootLogsTitle,
      'menuRefresh': l10n.troubleshootLogsRefresh,
      'menuExportEvents': l10n.troubleshootEventsExport,
      'menuExportReport': l10n.errorReportExport,
      'menuShareAll': l10n.troubleshootLogsShareAll,
      'menuDownloadAll': l10n.troubleshootLogsDownloadAll,
      'menuClearAll': l10n.troubleshootLogsClearAll,
      'commonCancel': l10n.troubleshootCancel,
      'commonDelete': l10n.commonDelete,
      'commonConfirm': l10n.commonConfirm,
      'gotIt': l10n.commonGotIt,
      'infoTitle': l10n.errorSeverityInfo,
      'successTitle': l10n.commonSuccess,
      'warningTitle': l10n.errorSeverityWarning,
      'errorTitle': l10n.errorSeverityError,
      'logsShare': l10n.troubleshootLogsShare,
      'logsShared': l10n.troubleshootLogsShared,
      'logsShareFailed': l10n.troubleshootLogsShareFailed,
      'logsDeleted': l10n.troubleshootLogsDeleted,
      'logsDeleteFailed': l10n.troubleshootLogsDeleteFailed,
      'logsDeleteTitle': l10n.troubleshootLogsDeleteTitle,
      'logsDeleteBody': l10n.troubleshootLogsDeleteBody('{name}'),
      'logsClearAllTitle': l10n.troubleshootLogsClearAllTitle,
      'logsClearAllBody': l10n.troubleshootLogsClearAllBody,
      'logsClearedAll': l10n
          .troubleshootLogsClearedAll(0, 0)
          .replaceFirst('0', '{runtime}')
          .replaceFirst('0', '{crash}'),
      'logsEmpty': l10n.troubleshootLogsEmpty,
      'logsEmptyBody': l10n.troubleshootLogsEmptyBody,
      'logsReading': l10n.troubleshootLogsReading,
      'logsAll': l10n.troubleshootLogsAll,
      'logsCount': count(l10n.troubleshootLogsCount(0)),
      'logsKindRuntime': l10n.troubleshootLogKindRuntime,
      'logsKindCrash': l10n.troubleshootLogKindCrash,
      'logsDetailInfo': l10n.troubleshootLogsDetailInfo,
      'logsActions': l10n.troubleshootLogsActions,
      'logsFileName': l10n.troubleshootLogsFileName,
      'logsFileType': l10n.troubleshootLogsFileType,
      'logsFileSize': l10n.troubleshootLogsFileSize,
      'logsModifiedAt': l10n.troubleshootLogsModifiedAt,
      'logsLogContent': l10n.troubleshootLogsLogContent,
      'logsViewContent': l10n.troubleshootLogsViewContent,
      'logsViewContentBody': l10n.troubleshootLogsViewContentBody,
      'logsEmptyContent': l10n.troubleshootLogsEmptyContent,
      'logsTruncated': l10n.troubleshootLogsTruncated,
      'logsDownload': l10n.troubleshootLogsDownload,
      'logsDownloadAll': l10n.troubleshootLogsDownloadAll,
      'logsDownloadsDir': l10n.troubleshootLogsDownloadsDir,
      'logsDownloaded': l10n.troubleshootLogsDownloaded('{path}'),
      'logsDownloadedCount': count(l10n.troubleshootLogsDownloadedCount(0)),
      'logsDownloadFailed': l10n.troubleshootLogsDownloadFailed,
      'recordLogs': l10n.troubleshootRecordLogs,
      'detailMode': l10n.troubleshootDetailMode,
      'readingStatus': l10n.troubleshootReadingStatus,
      'recording': l10n.troubleshootRecording('{size}'),
      'stoppedWithLogs': l10n.troubleshootStoppedWithLogs('{size}'),
      'stoppedNoLogs': l10n.troubleshootStoppedNoLogs,
      'stoppedToast': l10n.troubleshootStoppedToast,
      'startTitle': l10n.troubleshootStartTitle,
      'confirmStart': l10n.troubleshootConfirmStart,
      'startBody': l10n.troubleshootStartBody,
      'startedToast': l10n.troubleshootStartedToast,
      'startFailedToast': l10n.troubleshootStartFailedToast,
      'localDb': l10n.troubleshootLocalDb,
      'writeStatus': l10n.troubleshootWriteStatus,
      'readingHealth': l10n.troubleshootReadingHealth,
      'healthy': l10n.troubleshootHealthy,
      'healthyDetail': l10n.troubleshootHealthyDetail('{detail}', '{mode}'),
      'dropped': '$dropped{reason}',
      'overflow': l10n.troubleshootOverflow,
      'tableMissing': l10n.troubleshootTableMissing,
      'noDatabase': l10n.troubleshootNoDatabase,
      'closed': l10n.troubleshootClosed,
      'captureWarning': l10n.troubleshootCaptureWarning,
      'eventsRecentTitle': l10n.troubleshootEventsRecentTitle,
      'eventsEmpty': l10n.troubleshootEventsEmpty,
      'eventsEmptyBody': l10n.troubleshootEventsEmptyBody,
      'eventsAll': l10n.troubleshootEventsAll,
      'eventsWarnPlus': l10n.troubleshootEventsWarnPlus,
      'eventsErrorOnly': l10n.troubleshootEventsErrorOnly,
      'eventsModuleAll': l10n.troubleshootEventsModuleAll,
      'eventsCount': count(l10n.troubleshootEventsCount(0)),
      'eventsAnomaly': count(l10n.troubleshootEventsAnomaly(0)),
      'eventsStatTotal': l10n.troubleshootEventsStatTotal,
      'eventsStatError': l10n.troubleshootEventsStatError,
      'eventsNoMatch': l10n.troubleshootEventsNoMatch,
      'eventsLevel': l10n.troubleshootEventsLevel,
      'eventsModule': l10n.troubleshootEventsModule,
      'codesSearchHint': l10n.errorCodesSearchHint,
      'codesAll': l10n.errorCodesAll,
      'codesRegistered': l10n.errorCodesRegistered,
      'errorRecentTitle': l10n.errorRecentTitle,
      'codesCatalog': l10n.errorCodesCatalog,
      'codesCount': count(l10n.errorCodesCount(0)),
      'codesNoMatch': l10n.errorCodesNoMatch,
      'codesNoMatchBody': l10n.errorCodesNoMatchBody,
      'detailsTitle': l10n.errorDetailsTitle,
      'codeUnknown': l10n.errorCodeUnknown,
      'codeUnknownBody': l10n.errorCodeUnknownBody,
      'errorCode': l10n.errorCode,
      'errorModule': l10n.errorModule,
      'errorReason': l10n.errorReason,
      'errorSeverity': l10n.errorSeverity,
      'errorRetryable': l10n.errorRetryable,
      'retryableYes': l10n.errorRetryableYes,
      'retryableNo': l10n.errorRetryableNo,
      'errorMeaning': l10n.errorMeaning,
      'errorAction': l10n.errorAction,
      'errorActions': l10n.errorActions,
      'copyCode': l10n.errorCopyCode,
      'codeCopied': l10n.errorCodeCopied,
      'domainDns': l10n.errorDomainDns,
      'domainNetwork': l10n.errorDomainNetwork,
      'domainRules': l10n.errorDomainRules,
      'domainDatabase': l10n.errorDomainDatabase,
      'domainSystem': l10n.errorDomainSystem,
      'domainConfig': l10n.errorDomainConfig,
      'domainAgent': l10n.errorDomainAgent,
      'domainUpdate': l10n.errorDomainUpdate,
      'domainUi': l10n.errorDomainUi,
      'domainUnknown': l10n.errorDomainUnknown,
      'severityInfo': l10n.errorSeverityInfo,
      'severityWarning': l10n.errorSeverityWarning,
      'severityError': l10n.errorSeverityError,
      'severityFatal': l10n.errorSeverityFatal,
      'reportTitle': l10n.errorReportTitle,
      'reportIntro': l10n.errorReportIntro,
      'reportDescription': l10n.errorReportDescription,
      'reportDescriptionHint': l10n.errorReportDescriptionHint,
      'reportIncludeEvents': l10n.errorReportIncludeEvents,
      'reportExport': l10n.errorReportExport,
      'reportExported': l10n.errorReportExported,
      'reportFailed': l10n.errorReportFailed,
    },
  };
}

class TroubleshootingLauncherPage extends StatelessWidget {
  const TroubleshootingLauncherPage({super.key, this.initialTab = 'issues'});

  final String initialTab;

  @override
  Widget build(BuildContext context) => _TroubleshootingLauncher(
    method: 'openTroubleshooting',
    screen: 'main',
    initialTab: initialTab,
  );
}

class ErrorCodeDetailLauncherPage extends StatelessWidget {
  const ErrorCodeDetailLauncherPage({super.key, required this.code});

  final String code;

  @override
  Widget build(BuildContext context) => _TroubleshootingLauncher(
    method: 'openErrorCodeDetail',
    screen: 'codeDetail',
    code: code,
  );
}

class TroubleshootingLogContentLauncherPage extends StatelessWidget {
  const TroubleshootingLogContentLauncherPage({
    super.key,
    required this.kind,
    required this.name,
  });

  final String kind;
  final String name;

  @override
  Widget build(BuildContext context) => _TroubleshootingLauncher(
    method: 'openLogContent',
    screen: 'logContent',
    logKind: kind,
    logName: name,
  );
}

class _TroubleshootingLauncher extends ConsumerStatefulWidget {
  const _TroubleshootingLauncher({
    required this.method,
    required this.screen,
    this.initialTab = 'issues',
    this.code = '',
    this.logKind = 'runtime',
    this.logName = '',
  });

  final String method;
  final String screen;
  final String initialTab;
  final String code;
  final String logKind;
  final String logName;

  @override
  ConsumerState<_TroubleshootingLauncher> createState() =>
      _TroubleshootingLauncherState();
}

class _TroubleshootingLauncherState
    extends ConsumerState<_TroubleshootingLauncher> {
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
          .read(troubleshootingPageBridgeProvider)
          .open(
            widget.method,
            troubleshootingPayload(
              context,
              container,
              screen: widget.screen,
              initialTab: widget.initialTab,
              code: widget.code,
              logKind: widget.logKind,
              logName: widget.logName,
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
