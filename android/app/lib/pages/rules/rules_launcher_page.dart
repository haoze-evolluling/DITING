library;

import 'dart:convert';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/native/rules_pages_bridge.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/deep_link_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

String _t1(String Function(String) build, String name) =>
    build('__A__').replaceAll('__A__', '{$name}');

String _t2(
  String Function(String, String) build,
  String first,
  String second,
) => build('__A__', '__B__')
    .replaceAll('__A__', '{$first}')
    .replaceAll('__B__', '{$second}');

String _n1(String Function(int) build, String name) =>
    build(123456789).replaceAll('123456789', '{$name}');

String _n2(String Function(int, int) build, String first, String second) =>
    build(123456789, 987654321)
        .replaceAll('123456789', '{$first}')
        .replaceAll('987654321', '{$second}');

Map<String, String> _rulesPagesStrings(
  AppL10n l10n,
  UiLocalizations ui,
) {
  final s = <String, String>{
    'ruleKindBlockTitle': l10n.ruleKindBlockTitle,
    'ruleKindBlockSummary': l10n.ruleKindBlockSummary,
    'ruleKindAllowTitle': l10n.ruleKindAllowTitle,
    'ruleKindAllowSummary': l10n.ruleKindAllowSummary,
    'ruleKindRewriteTitle': l10n.ruleKindRewriteTitle,
    'ruleKindRewriteSummary': l10n.ruleKindRewriteSummary,
    'ruleSourceUser': l10n.ruleSourceUser,
    'ruleSourceSubscription': l10n.ruleSourceSubscription,
    'ruleSourcePreset': l10n.ruleSourcePreset,
    'rulePatternHint': l10n.rulePatternHint,
    'rulePatternRequired': l10n.rulePatternRequired,
    'ruleAllowNeedsAllowlist': l10n.ruleAllowNeedsAllowlist,
    'ruleAlreadyExists': l10n.ruleAlreadyExists,
    'ruleDomainHint': l10n.ruleDomainHint,
    'ruleTargetRequired': l10n.ruleTargetRequired,
    'ruleTargetHint': l10n.ruleTargetHint,
    'ruleImportant': l10n.ruleImportant,
    'ruleReadOnly': l10n.ruleReadOnly,
    'ruleEdit': l10n.ruleEdit,
    'ruleDelete': l10n.ruleDelete,
    'ruleTotal': l10n.ruleTotal,
    'ruleEnabled': l10n.ruleEnabled,
    'ruleRewriteEntries': l10n.ruleRewriteEntries,
    'ruleCustom': l10n.ruleCustom,
    'ruleAllowEditDefault': l10n.ruleAllowEditDefault,
    'ruleNoMatch': l10n.ruleNoMatch,
    'ruleNoMatchDescription': l10n.ruleNoMatchDescription,
    'ruleAll': l10n.ruleAll,
    'ruleEditDefaultPreset': l10n.ruleEditDefaultPreset,
    'ruleResetDefault': l10n.ruleResetDefault,
    'ruleResetMessage': l10n.ruleResetMessage,
    'rulePresetProtectedTitle': l10n.rulePresetProtectedTitle,
    'rulePresetProtectedMessage': l10n.rulePresetProtectedMessage,
    'ruleAllowEditTitle': l10n.ruleAllowEditTitle,
    'ruleAllowEditMessage': l10n.ruleAllowEditMessage,
    'ruleAllowEditConfirm': l10n.ruleAllowEditConfirm,
    'ruleClearCustomTitle': l10n.ruleClearCustomTitle,
    'commonClearAll': l10n.commonClearAll,
    'commonReset': l10n.commonReset,
    'formDelete': l10n.formDelete,
    'ruleAddForKind': _t1(l10n.ruleAddForKind, 'kind'),
    'ruleEditForKind': _t1(l10n.ruleEditForKind, 'kind'),
    'ruleDeletePresetMessage': _t1(l10n.ruleDeletePresetMessage, 'pattern'),
    'ruleDeleteSubscriptionMessage': l10n
        .ruleDeleteSubscriptionMessage('__A__', '__B__')
        .replaceAll('__A__', '{pattern}')
        .replaceAll('__B__', '{subscriptionName}'),
    'ruleDeleteUserMessage': _t1(l10n.ruleDeleteUserMessage, 'pattern'),
    'ruleClearCustomMessage': _t1(l10n.ruleClearCustomMessage, 'kind'),
    'ruleTally': _n2(l10n.ruleTally, 'matched', 'enabled'),
    'ruleNoRulesForKind': _t1(l10n.ruleNoRulesForKind, 'kind'),
    'ruleClearCustomForKind': _t1(l10n.ruleClearCustomForKind, 'kind'),
    'batchAddTitle': l10n.batchAddTitle,
    'batchTarget': l10n.batchTarget,
    'batchTargetTable': l10n.batchTargetTable,
    'batchPlaceholder': l10n.batchPlaceholder,
    'batchImportable': l10n.batchImportable,
    'batchDuplicated': l10n.batchDuplicated,
    'batchInvalid': l10n.batchInvalid,
    'batchInvalidHeader': l10n.batchInvalidHeader,
    'batchDuplicateHeader': l10n.batchDuplicateHeader,
    'batchImportDone': l10n.batchImportDone,
    'ruleBatchImported': l10n
        .ruleBatchImported('__A__', 123456789)
        .replaceAll('__A__', '{kindTitle}')
        .replaceAll('123456789', '{count}'),
    'ruleBatchSkippedDuplicates': _n1(
      l10n.ruleBatchSkippedDuplicates,
      'count',
    ),
    'ruleBatchAllowRejected': _n1(l10n.ruleBatchAllowRejected, 'count'),
    'ruleBatchImportCount': _n1(l10n.ruleBatchImportCount, 'count'),
    'ruleBatchMoreDuplicates': _n1(l10n.ruleBatchMoreDuplicates, 'count'),
    'ruleTestTitle': l10n.ruleTestTitle,
    'ruleTestDomainLabel': l10n.ruleTestDomainLabel,
    'ruleTestDomainHint': l10n.ruleTestDomainHint,
    'ruleTestRun': l10n.ruleTestRun,
    'ruleTestResultTitle': l10n.ruleTestResultTitle,
    'ruleTestActionBlock': l10n.ruleTestActionBlock,
    'ruleTestActionAllow': l10n.ruleTestActionAllow,
    'ruleTestActionPass': l10n.ruleTestActionPass,
    'ruleTestMatchedRule': l10n.ruleTestMatchedRule,
    'ruleTestReason': l10n.ruleTestReason,
    'ruleTestRewriteTitle': l10n.ruleTestRewriteTitle,
    'ruleTestNoRewrite': l10n.ruleTestNoRewrite,
    'ruleTestInvalidDomain': l10n.ruleTestInvalidDomain,
    'ruleTestFailed': l10n.ruleTestFailed,
    'ruleTestEmptyHint': l10n.ruleTestEmptyHint,
    'toolRecordType': l10n.toolRecordType,
    'blockPauseTitle': l10n.blockPauseTitle,
    'blockPauseRunningLabel': l10n.blockPauseRunningLabel,
    'blockPauseInactive': l10n.blockPauseInactive,
    'blockPauseStatusActiveHint': l10n.blockPauseStatusActiveHint,
    'blockPauseStatusPausedHint': l10n.blockPauseStatusPausedHint,
    'blockPauseResume': l10n.blockPauseResume,
    'blockPauseControlSectionTitle': l10n.blockPauseControlSectionTitle,
    'blockPauseDurationTitle': l10n.blockPauseDurationTitle,
    'blockPauseCustomOption': l10n.blockPauseCustomOption,
    'blockPauseCustomTitle': l10n.blockPauseCustomTitle,
    'blockPauseMinutesLabel': l10n.blockPauseMinutesLabel,
    'blockPauseMinutesHelper': l10n.blockPauseMinutesHelper,
    'blockPauseMinutesInvalid': l10n.blockPauseMinutesInvalid,
    'blockPauseAllowlistTitle': l10n.blockPauseAllowlistTitle,
    'blockPauseFailed': l10n.blockPauseFailed,
    'blockPausePresetOption': _n1(l10n.blockPausePresetOption, 'minutes'),
    'blockPauseMinutesValue': _n1(l10n.blockPauseMinutesValue, 'minutes'),
    'hubRuleControl': l10n.hubRuleControl,
    'ruleControlFilterSection': l10n.ruleControlFilterSection,
    'ruleControlDomainRules': l10n.ruleControlDomainRules,
    'ruleControlDomainRulesOn': l10n.ruleControlDomainRulesOn,
    'ruleControlDomainRulesOff': l10n.ruleControlDomainRulesOff,
    'ruleControlUrlRules': l10n.ruleControlUrlRules,
    'ruleControlUrlNotReadyCa': l10n.ruleControlUrlNotReadyCa,
    'ruleControlUrlNotReadyInspection': l10n.ruleControlUrlNotReadyInspection,
    'ruleControlUrlNotReadyApps': l10n.ruleControlUrlNotReadyApps,
    'ruleControlUrlPaused': l10n.ruleControlUrlPaused,
    'ruleControlUrlRunning': l10n.ruleControlUrlRunning,
    'ruleControlNotReady': l10n.ruleControlNotReady,
    'stateRunning': l10n.stateRunning,
    'ruleControlDiagnosticsSection': l10n.ruleControlDiagnosticsSection,
    'ruleControlControlSection': l10n.ruleControlControlSection,
    'ruleControlBlockResponse': l10n.ruleControlBlockResponse,
    'ruleControlDynamicSummary': _t1(l10n.ruleControlDynamicSummary, 'mode'),
    'ruleControlDomainSection': l10n.ruleControlDomainSection,
    'hubBlocklist': l10n.hubBlocklist,
    'hubAllowlist': l10n.hubAllowlist,
    'hubRewrite': l10n.hubRewrite,
    'hubModuleMore': l10n.hubModuleMore,
    'automationTitle': l10n.automationTitle,
    'hitRankingTitle': l10n.hitRankingTitle,
    'blockResponseFixedSection': l10n.blockResponseFixedSection,
    'blockResponseDynamicSection': l10n.blockResponseDynamicSection,
    'blockResponseEnableDynamic': l10n.blockResponseEnableDynamic,
    'blockResponseParameters': l10n.blockResponseParameters,
    'blockResponseParamsSummary': l10n
        .blockResponseParamsSummary(123456789, 987654321, 111222333)
        .replaceAll('123456789', '{threshold}')
        .replaceAll('987654321', '{window}')
        .replaceAll('111222333', '{duration}'),
    'blockResponseThresholdError': l10n.blockResponseThresholdError,
    'blockResponseWindowError': l10n.blockResponseWindowError,
    'blockResponseDurationError': l10n.blockResponseDurationError,
    'blockResponseThresholdLabel': l10n.blockResponseThresholdLabel,
    'blockResponseThresholdHelper': l10n.blockResponseThresholdHelper,
    'blockResponseWindowLabel': l10n.blockResponseWindowLabel,
    'blockResponseWindowHelper': l10n.blockResponseWindowHelper,
    'blockResponseDurationLabel': l10n.blockResponseDurationLabel,
    'blockResponseDurationHelper': l10n.blockResponseDurationHelper,
    'blockResponseNxdomain': l10n.blockResponseNxdomain,
    'blockResponseNodata': l10n.blockResponseNodata,
    'blockResponseRefused': l10n.blockResponseRefused,
    'blockResponseZeroAddress': l10n.blockResponseZeroAddress,
    'subsTitle': l10n.subsTitle,
    'subsUpdateAll': l10n.subsUpdateAll,
    'subsAdd': l10n.subsAdd,
    'subsCount': l10n.subsCount,
    'commonEnabled': l10n.commonEnabled,
    'subsRuleCount': l10n.subsRuleCount,
    'subsAbnormal': l10n.subsAbnormal,
    'subscriptionHealthCached': l10n.subscriptionHealthCached,
    'subscriptionHealthOk': l10n.subscriptionHealthOk,
    'subscriptionHealthUnchanged': l10n.subscriptionHealthUnchanged,
    'subscriptionHealthFailed': l10n.subscriptionHealthFailed,
    'subsUpdating': l10n.subsUpdating,
    'subsAllGroups': l10n.subsAllGroups,
    'subsGroupShort': l10n.subsGroupShort,
    'subsManageGroupsShort': l10n.subsManageGroupsShort,
    'subsTotal': _n1(l10n.subsTotal, 'count'),
    'subsGroupTotal': l10n
        .subsGroupTotal('__A__', 123456789)
        .replaceAll('__A__', '{groupName}')
        .replaceAll('123456789', '{count}'),
    'subsEmptyLabel': l10n.subsEmptyLabel,
    'subsEmptyDescription': l10n.subsEmptyDescription,
    'subsUpdateNow': l10n.subsUpdateNow,
    'subsReimport': l10n.subsReimport,
    'subsEdit': l10n.subsEdit,
    'subsRename': l10n.subsRename,
    'subsQrCode': l10n.subsQrCode,
    'subsDeleteTitle': l10n.subsDeleteTitle,
    'subsDeleteMessage': _t1(l10n.subsDeleteMessage, 'name'),
    'subsRenameTitle': l10n.subsRenameTitle,
    'subsNameRequired': l10n.subsNameRequired,
    'subsRuleCountValue': _t1(l10n.subsRuleCountValue, 'count'),
    'subsNeverUpdated': l10n.subsNeverUpdated,
    'subsConsecutiveFailures': _n1(l10n.subsConsecutiveFailures, 'count'),
    'subsLocalFileSubscription': l10n.subsLocalFileSubscription,
    'subsMirrorFallbackShort': l10n.subsMirrorFallbackShort,
    'subsMirrorNoFallback': l10n.subsMirrorNoFallback,
    'subsLastUpdateFailed': l10n.subsLastUpdateFailed,
    'subsRulesStored': l10n
        .subsRulesStored('__A__', '__B__')
        .replaceAll('__A__', '{action}')
        .replaceAll('__B__', '{ruleCount}'),
    'subsActionRemote': l10n.subsActionRemote,
    'subsActionLocal': l10n.subsActionLocal,
    'subsMirrorName': _t1(l10n.subsMirrorName, 'mirror'),
    'subsQrCodeHint': l10n.subsQrCodeHint,
    'commonCopy': l10n.commonCopy,
    'commonCopied': _t1(l10n.commonCopied, 'text'),
    'subsNewGroupTitle': l10n.subsNewGroupTitle,
    'subsGroupNameRequired': l10n.subsGroupNameRequired,
    'subsGroupRenameTitle': l10n.subsGroupRenameTitle,
    'subsGroupDeleteTitle': l10n.subsGroupDeleteTitle,
    'subsGroupDeleteMessage': _t1(l10n.subsGroupDeleteMessage, 'name'),
    'subsGroupDuplicate': l10n.subsGroupDuplicate,
    'subsManageGroupsTitle': l10n.subsManageGroupsTitle,
    'subsGroupsList': l10n.subsGroupsList,
    'subsGroupsEmpty': l10n.subsGroupsEmpty,
    'subsGroupsEmptyHint': l10n.subsGroupsEmptyHint,
    'subsGroupSubCount': _n1(l10n.subsGroupSubCount, 'count'),
    'commonEdit': l10n.commonEdit,
    'commonDelete': l10n.commonDelete,
    'commonCancel': l10n.commonCancel,
    'commonSave': l10n.commonSave,
    'uiCancel': ui.cancel,
    'uiClose': ui.close,
    'uiSubmit': ui.submit,
    'uiMore': ui.more,
    'uiReset': ui.reset,
    'commonGotIt': l10n.commonGotIt,
    'commonSuccess': l10n.commonSuccess,
    'errorSeverityInfo': l10n.errorSeverityInfo,
    'errorSeverityWarning': l10n.errorSeverityWarning,
    'errorSeverityError': l10n.errorSeverityError,
    'subsLargeConfirmTitle': l10n.subsLargeConfirmTitle,
    'subsLargeConfirmMessage': _t1(l10n.subsLargeConfirmMessage, 'mb'),
    'subsLargeConfirmAction': l10n.subsLargeConfirmAction,
    'subsNothingToUpdate': l10n.subsNothingToUpdate,
    'subsGroupLabel': l10n.subsGroupLabel,
    'subsInfoSection': l10n.subsInfoSection,
    'subsSourceRemoteDownload': l10n.subsSourceRemoteDownload,
    'subsSourceLocalPick': l10n.subsSourceLocalPick,
    'subsSourceOtherModePick': l10n.subsSourceOtherModePick,
    'subsMethodRemote': l10n.subsMethodRemote,
    'subsMethodLocal': l10n.subsMethodLocal,
    'subsMethodOtherMode': l10n.subsMethodOtherMode,
    'subsUrl': l10n.subsUrl,
    'subsNameOptional': l10n.subsNameOptional,
    'subsNameEmptyFileName': l10n.subsNameEmptyFileName,
    'subsNameEmptyUrlTail': l10n.subsNameEmptyUrlTail,
    'subsLocalRuleFile': l10n.subsLocalRuleFile,
    'subsPickFile': l10n.subsPickFile,
    'subsChoose': l10n.subsChoose,
    'subsChange': l10n.subsChange,
    'subsPickTxt': l10n.subsPickTxt,
    'subsNoPersistPermission': l10n.subsNoPersistPermission,
    'subsPickRuleFile': l10n.subsPickRuleFile,
    'subsMirrorTitle': l10n.subsMirrorTitle,
    'subsAddMirrorTemplate': l10n.subsAddMirrorTemplate,
    'subsUseMirrorTemplate': l10n.subsUseMirrorTemplate,
    'subsMirrorTemplate': l10n.subsMirrorTemplate,
    'subsMirrorFallback': l10n.subsMirrorFallback,
    'subsEffectiveUrl': l10n.subsEffectiveUrl,
    'subsNewGroupShort': l10n.subsNewGroupShort,
    'subsOtherModeFromMode': _t1(l10n.subsOtherModeFromMode, 'mode'),
    'subsOtherModeReady': _n1(l10n.subsOtherModeReady, 'count'),
    'subsOtherModeSelected': _n1(l10n.subsOtherModeSelected, 'count'),
    'subsOtherModeSelectAll': l10n.subsOtherModeSelectAll,
    'subsOtherModeClearAll': l10n.subsOtherModeClearAll,
    'subsOtherModeList': l10n.subsOtherModeList,
    'subsOtherModeAlready': l10n.subsOtherModeAlready,
    'subsOtherModeAllImported': l10n.subsOtherModeAllImported,
    'subsOtherModeEmptyTitle': _t1(l10n.subsOtherModeEmptyTitle, 'mode'),
    'subsOtherModeEmptyBody': _t1(l10n.subsOtherModeEmptyBody, 'mode'),
    'subsOtherModeLoadFailed': l10n.subsOtherModeLoadFailed,
    'subsOtherModeNoneSelected': l10n.subsOtherModeNoneSelected,
    'subsOtherModeImported': _n1(l10n.subsOtherModeImported, 'count'),
    'subsSaveTooltip': l10n.subsSaveTooltip,
    'subscriptionNotFound': l10n.subscriptionNotFound,
    'subscriptionSourceRemote': l10n.subscriptionSourceRemote,
    'subscriptionSourceLocal': l10n.subscriptionSourceLocal,
    'subscriptionUngrouped': l10n.subscriptionUngrouped,
    'subscriptionLocalRuleFile': l10n.subscriptionLocalRuleFile,
    'subscriptionPickRuleFile': l10n.subscriptionPickRuleFile,
    'subscriptionPickTxtFile': l10n.subscriptionPickTxtFile,
    'subscriptionThisFile': l10n.subscriptionThisFile,
    'subscriptionThisLink': l10n.subscriptionThisLink,
    'subscriptionAlreadyExistsNamed': l10n
        .subscriptionAlreadyExistsNamed('__A__', '__B__')
        .replaceAll('__A__', '{name}')
        .replaceAll('__B__', '{what}'),
    'subscriptionDatabaseMissing': l10n.subscriptionDatabaseMissing,
    'subscriptionDatabaseUnavailable': l10n.subscriptionDatabaseUnavailable,
    'subscriptionRuleDbUnavailable': l10n.subscriptionRuleDbUnavailable,
    'subscriptionUpdateFailed': l10n.subscriptionUpdateFailed,
    'subscriptionLocalFileUnreadable': l10n.subscriptionLocalFileUnreadable,
    'subscriptionLocalRuleDbUnavailable':
        l10n.subscriptionLocalRuleDbUnavailable,
    'subscriptionNothingToUpdate': l10n.subscriptionNothingToUpdate,
    'subscriptionUpdatedCount': _n1(l10n.subscriptionUpdatedCount, 'count'),
    'subscriptionUnchangedCount': _n1(
      l10n.subscriptionUnchangedCount,
      'count',
    ),
    'subscriptionSkippedCount': _n1(l10n.subscriptionSkippedCount, 'count'),
    'subscriptionFailedCount': _n1(l10n.subscriptionFailedCount, 'count'),
    'subsErrEmpty': l10n.subsErrEmpty,
    'subsErrNotHttp': l10n.subsErrNotHttp,
    'subsErrNoHost': l10n.subsErrNoHost,
    'subsErrBadFormat': l10n.subsErrBadFormat,
    'subsErrMirrorPlaceholder': _t1(l10n.subsErrMirrorPlaceholder, 'list'),
    'subsErrRawUrlInvalid': l10n.subsErrRawUrlInvalid,
    'subsErrMirrorScheme': l10n.subsErrMirrorScheme,
    'subsErrUrlUnavailable': l10n.subsErrUrlUnavailable,
    'subsErrTls': l10n.subsErrTls,
    'subsErrEmptyResponse': l10n.subsErrEmptyResponse,
    'subsErrTimeout': _n1(l10n.subsErrTimeout, 'seconds'),
    'workModeNormalTitle': l10n.workModeNormalTitle,
    'workModeExpressTitle': l10n.workModeExpressTitle,
    'workModeServerTitle': l10n.workModeServerTitle,
    'ruleVersionsTitle': l10n.ruleVersionsTitle,
    'ruleVersionsPick': l10n.ruleVersionsPick,
    'ruleVersionsHistory': l10n.ruleVersionsHistory,
    'ruleVersionsUnavailable': l10n.ruleVersionsUnavailable,
    'ruleVersionsCurrent': l10n.ruleVersionsCurrent,
    'ruleVersionsCompare': l10n.ruleVersionsCompare,
    'ruleVersionsRollback': l10n.ruleVersionsRollback,
    'ruleVersionsDiffTitle': l10n.ruleVersionsDiffTitle,
    'ruleVersionsAdded': l10n.ruleVersionsAdded,
    'ruleVersionsRemoved': l10n.ruleVersionsRemoved,
    'ruleVersionsRollbackConfirm': l10n.ruleVersionsRollbackConfirm,
    'ruleVersionsRollbackDone': l10n.ruleVersionsRollbackDone,
    'ruleVersionsRuleCount': _n1(l10n.ruleVersionsRuleCount, 'count'),
    'ruleVersionsDiffSummary': _n2(
      l10n.ruleVersionsDiffSummary,
      'added',
      'removed',
    ),
    'autoUpdateTitle': l10n.autoUpdateTitle,
    'autoUpdateSection': l10n.autoUpdateSection,
    'autoUpdateRulesSwitch': l10n.autoUpdateRulesSwitch,
    'autoUpdateIntervalSection': l10n.autoUpdateIntervalSection,
    'autoUpdateCustomInterval': l10n.autoUpdateCustomInterval,
    'autoUpdateCustomHint': l10n.autoUpdateCustomHint,
    'autoUpdateTimedSection': l10n.autoUpdateTimedSection,
    'autoUpdateStatusSection': l10n.autoUpdateStatusSection,
    'autoUpdateNext': l10n.autoUpdateNext,
    'autoUpdateLast': l10n.autoUpdateLast,
    'autoUpdateNoRunYet': l10n.autoUpdateNoRunYet,
    'autoUpdateGroupsSection': l10n.autoUpdateGroupsSection,
    'autoUpdateReadingGroups': l10n.autoUpdateReadingGroups,
    'autoUpdateNoGroups': l10n.autoUpdateNoGroups,
    'autoUpdateNoGroupsSubtitle': l10n.autoUpdateNoGroupsSubtitle,
    'autoUpdateReadingSubs': l10n.autoUpdateReadingSubs,
    'autoUpdateNoCandidates': l10n.autoUpdateNoCandidates,
    'autoUpdateDueNow': l10n.autoUpdateDueNow,
    'autoUpdateDisabled': l10n.autoUpdateDisabled,
    'autoUpdateNoSubscriptions': l10n.autoUpdateNoSubscriptions,
    'autoUpdateIntervalLabel': l10n.autoUpdateIntervalLabel,
    'autoUpdateIntervalHelper': l10n.autoUpdateIntervalHelper,
    'autoUpdateEveryHours': _n1(l10n.autoUpdateEveryHours, 'hours'),
    'autoUpdateDailyAt': _t1(l10n.autoUpdateDailyAt, 'time'),
    'autoUpdateEveryOtherDayAt': _t1(l10n.autoUpdateEveryOtherDayAt, 'time'),
    'autoUpdateRunCount': _n1(l10n.autoUpdateRunCount, 'count'),
    'autoUpdateRemainingHours': _n2(
      l10n.autoUpdateRemainingHours,
      'hours',
      'minutes',
    ),
    'autoUpdateRemainingMinutes': _n1(
      l10n.autoUpdateRemainingMinutes,
      'minutes',
    ),
    'autoUpdateNextAt': _t2(l10n.autoUpdateNextAt, 'moment', 'left'),
    'autoUpdateMoment': l10n
        .autoUpdateMoment(123456789, 987654321, '__A__')
        .replaceAll('123456789', '{month}')
        .replaceAll('987654321', '{day}')
        .replaceAll('__A__', '{time}'),
    'mirrorTplTitle': l10n.mirrorTplTitle,
    'mirrorTplAdd': l10n.mirrorTplAdd,
    'mirrorTplActions': l10n.mirrorTplActions,
    'mirrorTplFormatExample': l10n.mirrorTplFormatExample,
    'mirrorTplSaved': l10n.mirrorTplSaved,
    'mirrorTplReadFailed': l10n.mirrorTplReadFailed,
    'mirrorTplReadFailedSubtitle': l10n.mirrorTplReadFailedSubtitle,
    'mirrorTplReading': l10n.mirrorTplReading,
    'mirrorTplEmpty': l10n.mirrorTplEmpty,
    'mirrorTplDuplicate': l10n.mirrorTplDuplicate,
    'mirrorTplDuplicateSave': l10n.mirrorTplDuplicateSave,
    'mirrorTplFormatTitle': l10n.mirrorTplFormatTitle,
    'mirrorTplFormatIntro': l10n.mirrorTplFormatIntro,
    'mirrorTplNameLabel': l10n.mirrorTplNameLabel,
    'mirrorTplNameHint': l10n.mirrorTplNameHint,
    'mirrorTplAddressLabel': l10n.mirrorTplAddressLabel,
    'mirrorTplInvalid': l10n.mirrorTplInvalid,
    'mirrorTplAddTitle': l10n.mirrorTplAddTitle,
    'mirrorTplEditTitle': l10n.mirrorTplEditTitle,
    'mirrorGlobal': l10n.mirrorGlobal,
    'mirrorDefault': l10n.mirrorDefault,
    'mirrorTemplate': l10n.mirrorTemplate,
    'mirrorTplSavedCount': _n1(l10n.mirrorTplSavedCount, 'count'),
    'mirrorTplFormatUrl': _t1(l10n.mirrorTplFormatUrl, 'token'),
    'mirrorTplFormatScheme': _t1(l10n.mirrorTplFormatScheme, 'token'),
    'mirrorTplFormatUrlEncoded': _t1(
      l10n.mirrorTplFormatUrlEncoded,
      'token',
    ),
    'mirrorTplFormatHost': _t1(l10n.mirrorTplFormatHost, 'token'),
    'mirrorTplFormatPath': _t1(l10n.mirrorTplFormatPath, 'token'),
    'mirrorTplFormatPathAndQuery': _t1(
      l10n.mirrorTplFormatPathAndQuery,
      'token',
    ),
    'mirrorTplFormatSample': _t1(l10n.mirrorTplFormatSample, 'token'),
    'mirrorTplFormatPlaceholders': l10n
        .mirrorTplFormatPlaceholders(
          '__A__',
          '__B__',
          '__C__',
          '__D__',
          '__E__',
          '__F__',
        )
        .replaceAll('__A__', '{url}')
        .replaceAll('__B__', '{scheme}')
        .replaceAll('__C__', '{urlEncoded}')
        .replaceAll('__D__', '{host}')
        .replaceAll('__E__', '{path}')
        .replaceAll('__F__', '{pathAndQuery}'),
    'customResourcesTitle': l10n.customResourcesTitle,
  };
  return s;
}

Map<String, Object?> rulesPagesPayload(
  BuildContext context,
  ProviderContainer container, {
  required String page,
  String? kind,
  int? subscriptionId,
  String? prefillUrl,
  String? domain,
}) {
  final l10n = context.l10n;
  final ui = UiLocalizations.of(context);
  final material = MaterialLocalizations.of(context);
  final strings = _rulesPagesStrings(l10n, ui)
    ..['materialOk'] = material.okButtonLabel
    ..['materialCancel'] = material.cancelButtonLabel
    ..['materialTimePickerTitle'] = material.timePickerDialHelpText;
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'page': page,
    'kind': ?kind,
    'subscriptionId': ?subscriptionId,
    if (prefillUrl != null && prefillUrl.isNotEmpty) 'prefillUrl': prefillUrl,
    if (domain != null && domain.isNotEmpty) 'domain': domain,
    'stringsJson': jsonEncode(strings),
  };
}

Future<void> openRulesPage(
  BuildContext context, {
  required String page,
  String? kind,
  int? subscriptionId,
  String? prefillUrl,
  String? domain,
}) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(rulesPagesBridgeProvider)
      .open(
        rulesPagesPayload(
          context,
          container,
          page: page,
          kind: kind,
          subscriptionId: subscriptionId,
          prefillUrl: prefillUrl,
          domain: domain,
        ),
      );
}

/// 通过路由进入「规则与订阅」页面时的宿主页：立即打开原生 Activity，返回 Flutter 后收起当前路由。
class RulesLauncherPage extends ConsumerStatefulWidget {
  const RulesLauncherPage({
    super.key,
    required this.page,
    this.kind,
    this.subscriptionId,
    this.prefillUrl,
    this.domain,
  });

  final String page;
  final String? kind;
  final int? subscriptionId;
  final String? prefillUrl;
  final String? domain;

  @override
  ConsumerState<RulesLauncherPage> createState() => _RulesLauncherPageState();
}

class _RulesLauncherPageState extends ConsumerState<RulesLauncherPage> {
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
      var prefill = widget.prefillUrl;
      if (widget.page == 'subscriptions' && prefill == null) {
        final pending = ref.read(pendingSubscriptionImportProvider);
        if (pending != null && pending.isNotEmpty) {
          ref.read(pendingSubscriptionImportProvider.notifier).clear();
          prefill = pending;
        }
      }
      await openRulesPage(
        context,
        page: widget.page,
        kind: widget.kind,
        subscriptionId: widget.subscriptionId,
        prefillUrl: prefill,
        domain: widget.domain,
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
