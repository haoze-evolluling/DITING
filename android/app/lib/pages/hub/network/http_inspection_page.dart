library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/native_error.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/https_inspection_page_bridge.dart';
import 'package:diting_android/ui/l10n.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 「HTTPS 检查」页已重构为独立的 Android Activity（Kotlin + Jetpack Compose），
/// 主页面、CA 证书、指南、高级设置、绕过规则、域名范围与目标应用选择都在该
/// Activity 内实现，界面代码见
/// `android/app/src/main/kotlin/com/haoze/diting/httpsinspection/`。
///
/// Flutter 侧只负责把主题、字号缩放、字体、本地化文案与入口子页面组装成界面快照并
/// 启动该 Activity；配置读写与证书状态刷新由原生侧直接完成。
Map<String, Object?> httpsInspectionPayload(
  BuildContext context,
  ProviderContainer container, {
  String initialScreen = 'main',
}) {
  final l10n = context.l10n;
  final ui = UiLocalizations.of(context);
  final caError = presentNativeError(
    PlatformException(code: 'ca_operation_failed'),
    source: 'ca_bridge',
  );
  final hostScopeMalformed = presentNativeError(
    const FormatException('malformed host scope answer'),
    domain: 'CF',
    source: 'mitm_host_scope',
  );
  final hostScopeTransport = presentNativeError(
    PlatformException(code: 'mitm_host_scope_failed'),
    source: 'mitm_host_scope',
  );
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'initialScreen': initialScreen,
    'title': l10n.hubHttpsInspection,
    'groupStatus': l10n.httpInspGroupStatus,
    'groupSettings': l10n.httpInspGroupSettings,
    'checkingCa': l10n.httpInspCheckingCa,
    'enable': l10n.httpInspEnable,
    'caCert': l10n.httpInspCaCert,
    'caStatusMissing': l10n.caCertStatusMissing,
    'caStatusUntrusted': l10n.caCertStatusUntrusted,
    'caStatusTrusted': l10n.caCertStatusTrusted,
    'targetApps': l10n.httpInspTargetApps,
    'noApps': l10n.httpInspNoApps,
    'noAppsHint': l10n.httpInspNoAppsHint,
    'selectedApps': l10n
        .httpInspSelectedApps(123456789)
        .replaceAll('123456789', '{count}'),
    'selectedHint': l10n
        .httpInspSelectedHint(123456789)
        .replaceAll('123456789', '{count}'),
    'hostScopePageTitle': l10n.httpInspHostScopePageTitle,
    'hostScopeEmptySubtitle': l10n.httpInspHostScopeEmptySubtitle,
    'ruleCount': l10n
        .httpInspRuleCount(123456789)
        .replaceAll('123456789', '{count}'),
    'bypassPageTitle': l10n.httpInspBypassPageTitle,
    'bypassEmpty': l10n.httpInspBypassEmpty,
    'advancedTitle': l10n.httpInspAdvancedTitle,
    'needEnable': l10n.httpInspNeedEnable,
    'advancedNone': l10n.httpInspAdvancedNone,
    'advancedSummary': l10n.httpInspAdvancedSummary('{items}'),
    'advancedUrlShort': l10n.httpInspAdvancedUrlShort,
    'advancedHttp3Short': l10n.httpInspAdvancedHttp3Short,
    'advancedDotShort': l10n.httpInspAdvancedDotShort,
    'caRequiredTitle': l10n.httpInspCaRequiredTitle,
    'caRequiredBody': l10n.httpInspCaRequiredBody('{problem}'),
    'goInstall': l10n.httpInspGoInstall,
    'caReadingBody': l10n.httpInspCaReadingBody,
    'caMissing': l10n.httpInspCaMissing,
    'caNotInstalled': l10n.httpInspCaNotInstalled,
    'caReadyShort': l10n.httpInspCaReadyShort,
    'needDomainRulesTitle': l10n.httpInspNeedDomainRulesTitle,
    'needDomainRulesBody': l10n.httpInspNeedDomainRulesBody,
    'enableAll': l10n.httpInspEnableAll,
    'cancel': l10n.uiCancel,
    'later': l10n.commonLater,
    'gotIt': l10n.commonGotIt,
    'add': l10n.bypassAdd,
    'delete': l10n.commonDelete,
    'copy': l10n.commonCopy,
    'close': l10n.uiClose,
    'unknownReason': l10n.commonUnknownReason,
    'noticeInfo': l10n.errorSeverityInfo,
    'noticeSuccess': l10n.commonSuccess,
    'noticeWarning': l10n.errorSeverityWarning,
    'noticeError': l10n.errorSeverityError,
    'caTitle': l10n.caCertTitle,
    'caSectionStatus': l10n.caCertSectionStatus,
    'caRootStatus': l10n.caCertRootStatus,
    'caVerified': l10n.caCertVerified,
    'caUnverified': l10n.caCertUnverified,
    'caReadFailed': l10n.caCertReadFailed,
    'caFingerprint': l10n.caCertFingerprint,
    'caNoFingerprint': l10n.caCertNoFingerprint,
    'caFingerprintSubtitle': l10n.caCertFingerprintSubtitle,
    'caViewPem': l10n.caCertViewPem,
    'caSectionActions': l10n.caCertSectionActions,
    'caGuide': l10n.caCertGuide,
    'caDownload': l10n.caCertDownload,
    'caInstalled': l10n.caCertInstalled,
    'caNotInstalledLabel': l10n.caCertNotInstalled,
    'caNoCertificate': l10n.caCertNoCertificate,
    'caRegenerate': l10n.caCertRegenerate,
    'caDownloadsDir': l10n.caCertDownloadsDir,
    'caSaveFailed': l10n.caCertSaveFailed('{error}'),
    'caSavedHint': l10n.caCertSavedHint('{name}'),
    'caRegenerateTitle': l10n.caCertRegenerateTitle,
    'caRegenerateBody': l10n.caCertRegenerateBody,
    'caRegenerateAction': l10n.caCertRegenerateAction,
    'caGenerateFailed': l10n.caCertGenerateFailed('{error}'),
    'caGenerated': l10n.caCertGenerated,
    'caFingerprintTitle': l10n.caCertFingerprintTitle,
    'caFingerprintCopied': l10n.caCertFingerprintCopied,
    'caPemTitle': l10n.caCertPemTitle,
    'caPemCopied': l10n.caCertPemCopied,
    'caOperationError': caError,
    'caGuideTitle': l10n.caCertGuideTitle,
    'caWhyTitle': l10n.caCertWhyTitle,
    'caWhyBody': l10n.caCertWhyBody,
    'caStepsTitle': l10n.caCertStepsTitle,
    'caStep1': l10n.caCertStep1,
    'caStep2': l10n.caCertStep2,
    'caStep3': l10n.caCertStep3,
    'caStep4': l10n.caCertStep4,
    'caWhichAppsTitle': l10n.caCertWhichAppsTitle,
    'caWhichAppsBody': l10n.caCertWhichAppsBody,
    'caWhichAppsWarning': l10n.caCertWhichAppsWarning,
    'caRiskTitle': l10n.caCertRiskTitle,
    'caRiskWarning': l10n.caCertRiskWarning,
    'caRiskPinning': l10n.caCertRiskPinning,
    'protocolSection': l10n.httpInspProtocolSection,
    'blockHttp3': l10n.httpInspBlockHttp3,
    'blockHttp3Subtitle': l10n.httpInspBlockHttp3Subtitle,
    'blockDot': l10n.httpInspBlockDot,
    'blockDotSubtitle': l10n.httpInspBlockDotSubtitle,
    'bypassTitle': l10n
        .httpInspBypassTitle(123456789)
        .replaceAll('123456789', '{count}'),
    'bypassAddTitle': l10n.bypassAddTitle,
    'bypassSuffix': l10n.bypassSuffix,
    'bypassSuffixBody': l10n.bypassSuffixBody,
    'hostScopeTitle': l10n
        .httpInspHostScopeTitle(123456789)
        .replaceAll('123456789', '{count}'),
    'hostScopeEmpty': l10n.httpInspHostScopeEmpty,
    'hostScopeRowSubtitle': l10n.httpInspHostScopeRowSubtitle,
    'hostScopeExcludeSubtitle': l10n.httpInspHostScopeExcludeRowSubtitle,
    'hostScopeAddTitle': l10n.httpInspHostScopeAddTitle,
    'hostScopeAdd': l10n.httpInspHostScopeAdd,
    'hostScopeField': l10n.httpInspHostScopeField,
    'hostScopeHelper': l10n.httpInspHostScopeHelper,
    'hostScopeOrderHint': l10n.httpInspHostScopeOrderHint,
    'hostScopeAccepted': l10n
        .httpInspHostScopeAccepted(123456789)
        .replaceAll('123456789', '{count}'),
    'hostScopeRejected': l10n
        .httpInspHostScopeRejected(123456789, '{detail}')
        .replaceAll('123456789', '{count}'),
    'hostScopeSavedOnly': l10n.httpInspHostScopeSavedOnly,
    'hostScopeApplyFailed': l10n.httpInspHostScopeApplyFailed('{reason}'),
    'hostScopeDuplicate': l10n.httpInspHostScopeDuplicate,
    'hostScopeMalformed': hostScopeMalformed,
    'hostScopeTransport': hostScopeTransport,
    'appsTitle': l10n.httpInspAppsTitle,
    'selectVisible': l10n.httpInspSelectVisible,
    'deselectVisible': l10n.httpInspDeselectVisible,
    'appsCount': l10n
        .httpInspAppsCount(123456789, 987654321)
        .replaceAll('123456789', '{selected}')
        .replaceAll('987654321', '{visible}'),
    'search': ui.search,
    'clearSearch': ui.clearSearch,
    'noAppsAvailable': l10n.appSelectionNoAppsAvailable,
    'noMatch': l10n.appSelectionNoMatch,
    'filter': l10n.commonFilter,
    'sort': l10n.commonSort,
    'filterAll': l10n.appListFilterAll,
    'filterSystem': l10n.appListFilterSystem,
    'filterUser': l10n.appListFilterUser,
    'filterSelected': l10n.appListFilterSelected,
    'sortLabelAsc': l10n.appListSortLabelAsc,
    'sortLabelDesc': l10n.appListSortLabelDesc,
    'sortPackageAsc': l10n.appListSortPackageAsc,
    'sortPackageDesc': l10n.appListSortPackageDesc,
    'selectAll': l10n.commonSelectAll,
    'clear': l10n.commonClear,
    'invert': l10n.commonInvertSelection,
  };
}

/// 启动「HTTPS 检查」Activity。
Future<void> openHttpsInspection(
  BuildContext context, {
  String initialScreen = 'main',
}) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(httpsInspectionPageBridgeProvider)
      .open(
        httpsInspectionPayload(
          context,
          container,
          initialScreen: initialScreen,
        ),
      );
}
