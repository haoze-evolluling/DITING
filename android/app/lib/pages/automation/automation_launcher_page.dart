library;

import 'dart:convert';

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/automation_pages_bridge.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

final automationPagesBridgeProvider = Provider<AutomationPagesBridge>(
  (ref) => AutomationPagesBridge(),
);

Map<String, String> _automationStrings(BuildContext context) {
  final l10n = context.l10n;
  final narrow = MaterialLocalizations.of(context).narrowWeekdays;
  String intTemplate(String text, String token) =>
      text.replaceFirst('-1', token);
  return <String, String>{
    'automationTitle': l10n.automationTitle,
    'automationAdd': l10n.automationAdd,
    'automationRunNow': l10n.automationRunNow,
    'automationRunResult': intTemplate(l10n.automationRunResult(-1), '{count}'),
    'automationOverviewSummary': l10n
        .automationOverviewSummary(-1, -2)
        .replaceFirst('-1', '{total}')
        .replaceFirst('-2', '{enabled}'),
    'automationOverviewHint': l10n.automationOverviewHint,
    'automationOverviewEmptyTitle': l10n.automationOverviewEmptyTitle,
    'automationOverviewEmptyHint': l10n.automationOverviewEmptyHint,
    'automationRulesSection': l10n.automationRulesSection,
    'automationSettingsSection': l10n.automationSettingsSection,
    'automationHistory': l10n.automationHistory,
    'automationHistoryEmpty': l10n.automationHistoryEmpty,
    'automationTriggerManual': l10n.automationTriggerManual,
    'automationTriggerSchedule': l10n.automationTriggerSchedule,
    'automationTriggerNetwork': l10n.automationTriggerNetwork,
    'automationTriggerState': l10n.automationTriggerState,
    'automationRuleFallbackName': l10n.automationRuleFallbackName,
    'automationPriorityShort': intTemplate(
      l10n.automationPriorityShort(-1),
      '{value}',
    ),
    'automationActionCount': intTemplate(
      l10n.automationActionCount(-1),
      '{value}',
    ),
    'automationExternalTitle': l10n.automationExternalTitle,
    'automationNewTitle': l10n.automationNewTitle,
    'automationEditTitle': l10n.automationEditTitle,
    'automationDelete': l10n.automationDelete,
    'automationSave': l10n.automationSave,
    'automationRuleName': l10n.automationRuleName,
    'automationPriority': l10n.automationPriority,
    'automationTrigger': l10n.automationTrigger,
    'automationMatch': l10n.automationMatch,
    'automationMatchAll': l10n.automationMatchAll,
    'automationMatchAny': l10n.automationMatchAny,
    'automationActions': l10n.automationActions,
    'automationActionPause': l10n.automationActionPause,
    'automationMinutes': l10n.automationMinutes,
    'automationScheduleStart': l10n.automationScheduleStart,
    'automationScheduleEnd': l10n.automationScheduleEnd,
    'profilesTitle': l10n.profilesTitle,
    'profilesAdd': l10n.profilesAdd,
    'profilesListSection': l10n.profilesListSection,
    'profilesApply': l10n.profilesApply,
    'profilesDelete': l10n.profilesDelete,
    'profilesName': l10n.profilesName,
    'profilesUpstreamSet': l10n.profilesUpstreamSet,
    'profilesCancel': l10n.profilesCancel,
    'profilesSave': l10n.profilesSave,
    'profilesApplied': l10n.profilesApplied('{name}'),
    'timetableTitle': l10n.timetableTitle,
    'timetableAdd': l10n.timetableAdd,
    'netProfileTitle': l10n.netProfileTitle,
    'configItemCount': intTemplate(l10n.configItemCount(-1), '{count}'),
    'configDelete': l10n.configDelete,
    'workModeSettingTitle': l10n.workModeSettingTitle,
    'workModeNormalTitle': l10n.workModeNormalTitle,
    'workModeExpressTitle': l10n.workModeExpressTitle,
    'odTitle': l10n.odTitle,
    'odApplyNow': l10n.odApplyNow,
    'odEnable': l10n.odEnable,
    'odDisableBody': l10n.odDisableBody,
    'odDisabledHint': l10n.odDisabledHint,
    'odAllowlist': l10n.odAllowlist,
    'odNoSsid': l10n.odNoSsid,
    'odCellular': l10n.odCellular,
    'odKindsNone': l10n.odKindsNone,
    'odDelayValue': l10n.odDelayValue('{ms}'),
    'odDecision': l10n.odDecision,
    'odStateDisabled': l10n.odStateDisabled,
    'odStateUnknown': l10n.odStateUnknown,
    'odStateNoWifi': l10n.odStateNoWifi,
    'odStateMatched': l10n.odStateMatched('{ssid}'),
    'odStateUnmatched': l10n.odStateUnmatched,
    'odPillDisabled': l10n.odPillDisabled,
    'odPillUnknown': l10n.odPillUnknown,
    'odPillNoWifi': l10n.odPillNoWifi,
    'odPillWillStart': l10n.odPillWillStart,
    'odPillWillNotStart': l10n.odPillWillNotStart,
    'odCurrentNetwork': l10n.odCurrentNetwork,
    'odWifiName': l10n.odWifiName,
    'odReadAgain': l10n.odReadAgain,
    'odPermission': l10n.odPermission,
    'odNotGranted': l10n.odNotGranted,
    'odCapNoPermission': l10n.odCapNoPermission,
    'odCapCurrent': l10n.odCapCurrent('{name}'),
    'odPrerequisites': l10n.odPrerequisites,
    'odIgnoreBattery': l10n.odIgnoreBattery,
    'odBatteryJoined': l10n.odBatteryJoined,
    'odBatteryNotJoined': l10n.odBatteryNotJoined,
    'odBatteryJoinedHint': l10n.odBatteryJoinedHint,
    'odBatteryStillOff': l10n.odBatteryStillOff,
    'odBatteryUnsupportedHint': l10n.odBatteryUnsupportedHint,
    'odEditSsidTooltip': l10n.odEditSsidTooltip('{ssid}'),
    'odDeleteSsidTooltip': l10n.odDeleteSsidTooltip('{ssid}'),
    'onDemandDisabled': l10n.onDemandDisabled,
    'onDemandUnknownSsid': l10n.onDemandUnknownSsid,
    'onDemandSameNetwork': l10n.onDemandSameNetwork,
    'onDemandNoWifi': l10n.onDemandNoWifi,
    'onDemandStarted': l10n.onDemandStarted,
    'onDemandAlreadyRunning': l10n.onDemandAlreadyRunning,
    'onDemandStopped': l10n.onDemandStopped,
    'onDemandAlreadyStopped': l10n.onDemandAlreadyStopped,
    'onDemandBusy': l10n.onDemandBusy,
    'onDemandNeedsConsent': l10n.onDemandNeedsConsent,
    'ssidAdd': l10n.ssidAdd,
    'ssidEdit': l10n.ssidEdit,
    'ssidSave': l10n.ssidSave,
    'ssidInvalid': l10n.ssidInvalid,
    'ssidEmptyError': l10n.ssidEmptyError,
    'ssidHint': l10n.ssidHint,
    'ssidExample': l10n.ssidExample,
    'ssidConnection': l10n.ssidConnection,
    'ssidCellular': l10n.ssidCellular,
    'ssidDelay': l10n.ssidDelay,
    'ssidStartDelay': l10n.ssidStartDelay,
    'ssidImmediate': l10n.ssidImmediate,
    'commonName': l10n.commonName,
    'customResourcesTitle': l10n.customResourcesTitle,
    'uaAdd': l10n.uaAdd,
    'uaEdit': l10n.uaEdit,
    'uaDeleteTitle': l10n.uaDeleteTitle,
    'uaDeleteBody': l10n.uaDeleteBody,
    'uaCurrent': l10n.uaCurrent,
    'uaAll': l10n.uaAll,
    'uaNoOverride': l10n.uaNoOverride,
    'uaNoOverrideBody': l10n.uaNoOverrideBody,
    'uaBuiltin': l10n.uaBuiltin,
    'uaCustom': l10n.uaCustom,
    'uaHint': l10n.uaHint,
    'uaNameLabel': l10n.uaNameLabel,
    'uaNameHint': l10n.uaNameHint,
    'uaEmptyError': l10n.uaEmptyError,
    'uaDuplicateError': l10n.uaDuplicateError,
    'uiCancel': l10n.uiCancel,
    'commonCancel': l10n.commonCancel,
    'commonDelete': l10n.commonDelete,
    'commonSave': l10n.commonSave,
    'commonGotIt': l10n.commonGotIt,
    'commonSuccess': l10n.commonSuccess,
    'errorSeverityInfo': l10n.errorSeverityInfo,
    'errorSeverityWarning': l10n.errorSeverityWarning,
    'errorSeverityError': l10n.errorSeverityError,
    for (var iso = 1; iso <= 7; iso++) 'weekdayNarrow$iso': narrow[iso % 7],
  };
}

/// 原生「自动化与配置」页面载荷：主题快照 + 页面标识 + 全部文案（含 `{name}` 模板）。
Map<String, Object?> automationPagePayload(
  BuildContext context,
  ProviderContainer container, {
  required String page,
  String? ruleId,
}) {
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'page': page,
    if (ruleId != null && ruleId.isNotEmpty) 'ruleId': ruleId,
    'stringsJson': jsonEncode(_automationStrings(context)),
  };
}

class AutomationLauncherPage extends ConsumerStatefulWidget {
  const AutomationLauncherPage({
    super.key,
    required this.page,
    this.ruleId,
  });

  final String page;
  final String? ruleId;

  @override
  ConsumerState<AutomationLauncherPage> createState() =>
      _AutomationLauncherPageState();
}

class _AutomationLauncherPageState
    extends ConsumerState<AutomationLauncherPage> {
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
          .read(automationPagesBridgeProvider)
          .open(
            automationPagePayload(
              context,
              container,
              page: widget.page,
              ruleId: widget.ruleId,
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
