library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/app_rules_bridge.dart';
import 'package:diting_android/data/native/compose_page_payload.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// 「应用规则」页及其子页面（禁止联网应用、排除应用）已迁移为独立的 Android
/// Activity（Kotlin + Jetpack Compose），界面代码见
/// `android/app/src/main/kotlin/com/haoze/diting/apprules/`。
///
/// Flutter 侧只负责把主题快照与本地化文案下发给原生；规则库读写仍复用 Flutter
/// 侧既有 `RuleRepository`（含 Rust 侧的 identity 计算与索引刷新），由原生发起调用。
Map<String, Object?> appRulesPayload(
  BuildContext context,
  ProviderContainer container, {
  String initialScreen = 'main',
}) {
  final l10n = context.l10n;
  final ui = UiLocalizations.of(context);
  String count(String Function(String) build) =>
      build('123456789').replaceAll('123456789', '{count}');
  String countInt(String Function(int) build) =>
      build(123456789).replaceAll('123456789', '{count}');
  return <String, Object?>{
    ...composePageChromePayload(context, container),
    'initialScreen': initialScreen,
    'titleMain': l10n.hubAppRules,
    'titleBlocked': l10n.appBlockTitle,
    'titleExcluded': l10n.appExcludeTitle,
    'masterSection': l10n.appRulesMasterSection,
    'masterToggle': l10n.appRulesMasterToggle,
    'noConfigured': l10n.appRulesNoConfigured,
    'configuredSummary': l10n
        .appRulesConfiguredSummary(123456789, 987654321)
        .replaceAll('123456789', '{apps}')
        .replaceAll('987654321', '{domains}'),
    'moduleMore': l10n.hubModuleMore,
    'blockedApps': l10n.hubBlockedApps,
    'excludedApps': l10n.hubExcludedApps,
    'appsCount': countInt(l10n.appRulesAppsCount),
    'configuredChip': l10n.appRulesConfigured,
    'systemChip': l10n.appRulesSystem,
    'allowCount': l10n
        .appRulesAllowCount('{pkg}', 123456789)
        .replaceAll('123456789', '{count}')
        .replaceAll('{pkg}', '{package}'),
    'noConfigurableApps': l10n.appRulesNoConfigurableApps,
    'search': ui.search,
    'clearSearch': ui.clearSearch,
    'noMatch': l10n.appSelectionNoMatch,
    'filter': l10n.commonFilter,
    'sort': l10n.commonSort,
    'uiSort': l10n.uiSort,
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
    'save': l10n.commonSave,
    'discard': l10n.commonDiscard,
    'cancel': l10n.commonCancel,
    'delete': l10n.commonDelete,
    'saveChangesTitle': l10n.commonSaveChangesTitle,
    'saveChangesMessage': l10n.commonSaveChangesMessageFor(l10n.hubAppRules),
    'appRulesSaved': l10n.appRulesSaved,
    'ruleExists': l10n.appRulesRuleExists,
    'ruleAdded': l10n.appRulesRuleAdded('{kind}'),
    'ruleKindBlock': l10n.ruleKindBlockTitle,
    'ruleKindAllow': l10n.ruleKindAllowTitle,
    'addDomainTitle': l10n.appRulesAddDomainTitle,
    'domainLabel': l10n.appRulesDomain,
    'domainHint': l10n.appRulesDomainHint,
    'domainFieldHint': 'api.example.com',
    'appRulesCancel': l10n.appRulesCancel,
    'add': l10n.appRulesAdd,
    'addAllowDomain': l10n.appRulesAddAllowDomain,
    'allowDomainTitle': countInt(l10n.appRulesAllowDomainTitle),
    'noAllowDomains': l10n.appRulesNoAllowDomains,
    'noAllowDomainsSubtitle': l10n.appRulesNoAllowDomainsSubtitle,
    'deleteTooltip': l10n.appRulesDelete,
    'dnsScopeSection': l10n.appRulesDnsScopeSection,
    'scopedCount': countInt(l10n.appRulesScopedCount),
    'addDnsRule': l10n.appRulesAddDnsRule,
    'readingRules': l10n.appRulesReadingRules,
    'wait': l10n.appRulesWait,
    'ruleDbUnreadable': l10n.appRulesRuleDbUnreadable,
    'ruleDbUnavailable': l10n.appRulesRuleDbUnavailable,
    'noScopedRules': l10n.appRulesNoScopedRules,
    'noScopedRulesSubtitle': l10n.appRulesNoScopedRulesSubtitle,
    'allowlistRow': l10n.appRulesAllowlistRow,
    'blocklistRow': l10n.appRulesBlocklistRow,
    'important': l10n.appRulesImportant,
    'disable': l10n.appRulesDisable,
    'enable': l10n.appRulesEnable,
    'deleteRuleTitle': l10n.appRulesDeleteRuleTitle,
    'addRuleTitle': l10n.appRulesAddRuleTitle,
    'ruleDomainHint': l10n.appRulesRuleDomainHint,
    'ruleFieldHint': 'ads.example.com',
    'blocklist': l10n.appRulesBlocklist,
    'allowlist': l10n.appRulesAllowlist,
    'isolationSection': l10n.appRulesIsolationSection,
    'fullBlockToggle': l10n.appRulesFullBlockToggle,
    'fullBlockOnTitle': l10n.appRulesFullBlockOnTitle,
    'fullBlockOnBody': l10n.appRulesFullBlockOnBody,
    'fullBlockOn': l10n.appRulesFullBlockOn,
    'fullBlockOff': l10n.appRulesFullBlockOff,
    'selectionSave': l10n.appSelectionSave,
    'selectionSaveTitle': l10n.appSelectionSaveTitle,
    'selectionSaveBody': l10n.appSelectionSaveBody('{title}'),
    'selectionSaved': l10n.appSelectionSaved,
    'selectionNoAppsAvailable': l10n.appSelectionNoAppsAvailable,
    'selectionNoAppsYet': l10n.appSelectionNoAppsYet,
    'selectionCount': count(l10n.appSelectionCount),
    'selectionSwitch': l10n.appSelectionSwitch,
    'blockToggle': l10n.appBlockToggle,
    'blockToggleEmpty': l10n.appBlockToggleEmpty,
    'blockSelection': l10n.appBlockSelection,
    'excludeSelection': l10n.appExcludeSelection,
    'appListUnavailable': l10n.appListUnavailable,
    'grantPermission': l10n.commonGrantPermission,
    'rulesDbUnavailable': l10n.rulesDbUnavailable,
    'noticeInfo': l10n.errorSeverityInfo,
    'noticeSuccess': l10n.commonSuccess,
    'noticeWarning': l10n.errorSeverityWarning,
    'noticeError': l10n.errorSeverityError,
    'gotIt': l10n.commonGotIt,
  };
}

/// 启动「应用规则」Activity。
Future<void> openAppRules(
  BuildContext context, {
  String initialScreen = 'main',
}) async {
  final container = ProviderScope.containerOf(context, listen: false);
  await container
      .read(appRulesBridgeProvider)
      .open(
        appRulesPayload(context, container, initialScreen: initialScreen),
      );
}

/// 通过路由进入「应用规则」时的宿主页：立即打开原生 Activity，返回 Flutter 后收起当前路由。
class AppRulesLauncherPage extends ConsumerStatefulWidget {
  const AppRulesLauncherPage({super.key, this.initialScreen = 'main'});

  final String initialScreen;

  @override
  ConsumerState<AppRulesLauncherPage> createState() =>
      _AppRulesLauncherPageState();
}

class _AppRulesLauncherPageState extends ConsumerState<AppRulesLauncherPage> {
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
      await openAppRules(context, initialScreen: widget.initialScreen);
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
