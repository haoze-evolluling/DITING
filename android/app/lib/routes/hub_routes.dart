import 'package:diting_android/data/native/troubleshooting_log_bridge.dart';
import 'package:diting_android/pages/hub/agent/agent_api_page.dart';
import 'package:diting_android/pages/hub/agent/agent_providers_page.dart';
import 'package:diting_android/pages/hub/agent/agent_settings_pages.dart';
import 'package:diting_android/pages/hub/rules/app_rules_page.dart';
import 'package:diting_android/pages/hub/rules/app_selection_pages.dart';
import 'package:diting_android/pages/hub/config/bootstrap_settings_page.dart';
import 'package:diting_android/pages/hub/network/ca_certificate_pages.dart';
import 'package:diting_android/pages/hub/storage/auto_cleanup_category_page.dart';
import 'package:diting_android/pages/hub/storage/auto_cleanup_page.dart';
import 'package:diting_android/pages/hub/storage/cache_settings_page.dart';
import 'package:diting_android/pages/hub/config/auto_backup_page.dart';
import 'package:diting_android/pages/hub/config/backup_history_page.dart';
import 'package:diting_android/pages/hub/config/config_transfer_io_page.dart';
import 'package:diting_android/pages/hub/config/config_transfer_page.dart';
import 'package:diting_android/pages/hub/config/config_transfer_webdav.dart';
import 'package:diting_android/pages/hub/storage/data_cleanup_category_page.dart';
import 'package:diting_android/pages/hub/storage/data_cleanup_page.dart';
import 'package:diting_android/pages/hub/troubleshooting/error_code_detail_page.dart';
import 'package:diting_android/pages/hub/feature_hub/hidden_features_page.dart';
import 'package:diting_android/pages/hub/network/http_inspection_advanced_page.dart';
import 'package:diting_android/pages/hub/network/http_inspection_bypass_page.dart';
import 'package:diting_android/pages/hub/network/http_inspection_host_scope_page.dart';
import 'package:diting_android/pages/hub/network/http_inspection_page.dart';
import 'package:diting_android/pages/hub/storage/log_retention_page.dart';
import 'package:diting_android/pages/hub/network/outbound_proxy_pages.dart';
import 'package:diting_android/pages/hub/network/outbound_proxy_targets_page.dart';
import 'package:diting_android/pages/hub/provider/provider_management_page.dart';
import 'package:diting_android/pages/hub/provider/provider_visibility_page.dart';
import 'package:diting_android/pages/hub/recognition/recognition_pages.dart';
import 'package:diting_android/pages/hub/rules/resolution_mode_page.dart';
import 'package:diting_android/pages/hub/rules/rule_control_page.dart';
import 'package:diting_android/pages/rules/block_pause_page.dart';
import 'package:diting_android/pages/rules/rule_test_page.dart';
import 'package:diting_android/pages/hub/subscription/subscription_tools_pages.dart';
import 'package:diting_android/pages/hub/troubleshooting/troubleshooting_log_content_page.dart';
import 'package:diting_android/pages/hub/troubleshooting/troubleshooting_page.dart';
import 'package:diting_android/routes/page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';

abstract final class HubPaths {
  static const providerManagement = '/hub/providers';
  static const bootstrap = '/hub/bootstrap';
  static const resolution = '/hub/resolution';
  static const cache = '/hub/cache';
  static const ruleControl = '/hub/rules';
  static const ruleTest = '/hub/rules/test';
  static const blockPause = '/hub/rules/pause';
  static const blockResponse = '/hub/rules/block-response';
  static const autoUpdate = '/hub/rules/auto-update';
  static const mirrorTemplates = '/hub/rules/mirrors';
  static const appRules = '/hub/app-rules';
  static const blockedApps = '/hub/blocked-apps';
  static const excludedApps = '/hub/excluded-apps';
  static const httpInspection = '/hub/https-inspection';
  static const httpInspectionApps = '/hub/https-inspection/apps';
  static const httpInspectionAdvanced = '/hub/https-inspection/advanced';
  static const httpInspectionHostScope = '/hub/https-inspection/host-scope';
  static const httpInspectionBypass = '/hub/https-inspection/bypass';
  static const caCertificate = '/hub/https-inspection/ca';
  static const caGuide = '/hub/https-inspection/ca/guide';
  static const outboundProxy = '/hub/outbound-proxy';
  static const outboundProxyApps = '/hub/outbound-proxy/apps';
  static const outboundProxyTargets = '/hub/outbound-proxy/targets';
  static const agentApi = '/hub/agent';
  static const agentProviders = '/hub/agent/providers';
  static const agentParams = '/hub/agent/params';
  static const providerVisibility = '/hub/provider-visibility';
  static const hiddenFeatures = '/hub/hidden-features';
  static const logRetention = '/hub/log-retention';
  static const autoCleanup = '/hub/log-retention/auto-cleanup';
  static const autoCleanupCategory = '$autoCleanup/:categoryId';
  static const troubleshooting = '/hub/troubleshooting';
  static const troubleshootingLogs = '/hub/troubleshooting/logs';
  static const troubleshootingEvents = '/hub/troubleshooting/events';
  static const errorCodes = '/hub/troubleshooting/errors';
  static const dataCleanup = '/hub/data-cleanup';
  static const dataCleanupCategory = '$dataCleanup/:categoryId';
  static const configTransfer = '/hub/config-transfer';
  static const configTransferIo = '/hub/config-transfer/io';
  static const configTransferAuto = '/hub/config-transfer/auto';
  static const configTransferHistory = '/hub/config-transfer/history';
  static const configTransferWebdav = '/hub/config-transfer/webdav';
  static const sponsorList = '/hub/sponsor-list';

  static String resolutionMode(String id) => '$resolution/$id';

  static String dataCleanupCategoryOf(String id) =>
      '$dataCleanup/${Uri.encodeComponent(id)}';

  static String autoCleanupCategoryOf(String id) =>
      '$autoCleanup/${Uri.encodeComponent(id)}';

  static String troubleshootingLogContent(String kind, String name) =>
      '$troubleshootingLogs/${Uri.encodeComponent(kind)}/'
      '${Uri.encodeComponent(name)}';
}

GoRoute _route(String path, Widget page) => GoRoute(
  path: path,
  parentNavigatorKey: rootNavigatorKey,
  pageBuilder: (context, state) => androidDefaultPage(state, page),
);

List<RouteBase> hubRoutes() => [
  _route(HubPaths.providerManagement, const ProviderManagementPage()),
  _route(HubPaths.bootstrap, const BootstrapSettingsPage()),
  _route(HubPaths.resolution, const ResolutionModePage()),
  GoRoute(
    path: '${HubPaths.resolution}/:modeId',
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      ResolutionModeConfigPage(
        modeId: state.pathParameters['modeId'] ?? 'single',
      ),
    ),
  ),
  _route(HubPaths.cache, const CacheSettingsPage()),
  _route(HubPaths.ruleControl, const RuleControlPage()),
  GoRoute(
    path: HubPaths.ruleTest,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      RuleTestPage(initialDomain: state.uri.queryParameters['domain']),
    ),
  ),
  _route(HubPaths.blockPause, const BlockPausePage()),
  _route(HubPaths.blockResponse, const BlockResponsePage()),
  _route(HubPaths.autoUpdate, const AutoUpdateSettingsPage()),
  _route(HubPaths.mirrorTemplates, const MirrorTemplatesPage()),
  _route(HubPaths.appRules, const AppRulesPage()),
  _route(HubPaths.blockedApps, const BlockedAppsPage()),
  _route(HubPaths.excludedApps, const ExcludedAppsPage()),
  _route(HubPaths.httpInspection, const HttpInspectionPage()),
  _route(HubPaths.httpInspectionApps, const HttpInspectionAppsPage()),
  _route(HubPaths.httpInspectionAdvanced, const HttpInspectionAdvancedPage()),
  _route(HubPaths.httpInspectionHostScope, const HttpInspectionHostScopePage()),
  _route(HubPaths.httpInspectionBypass, const HttpInspectionBypassPage()),
  _route(HubPaths.caCertificate, const CaCertificatePage()),
  _route(HubPaths.caGuide, const CaCertificateGuidePage()),
  _route(HubPaths.outboundProxy, const OutboundProxyPage()),
  _route(HubPaths.outboundProxyApps, const OutboundProxyAppsPage()),
  _route(HubPaths.outboundProxyTargets, const OutboundProxyTargetsPage()),
  _route(HubPaths.agentApi, const AgentApiPage()),
  _route(HubPaths.agentProviders, const AgentProvidersPage()),
  _route(HubPaths.agentParams, const AgentParamsPage()),
  _route(HubPaths.providerVisibility, const ProviderVisibilityPage()),
  _route(HubPaths.hiddenFeatures, const HiddenFeaturesPage()),
  _route(HubPaths.logRetention, const LogRetentionPage()),
  _route(HubPaths.autoCleanup, const AutoCleanupPage()),
  GoRoute(
    path: HubPaths.autoCleanupCategory,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      AutoCleanupCategoryPage(
        categoryId: state.pathParameters['categoryId'] ?? '',
      ),
    ),
  ),
  _route(HubPaths.troubleshooting, const TroubleshootingPage()),
  _route(
    HubPaths.troubleshootingLogs,
    const TroubleshootingPage(initialTab: TroubleshootingTab.logs),
  ),
  _route(
    HubPaths.troubleshootingEvents,
    const TroubleshootingPage(initialTab: TroubleshootingTab.issues),
  ),
  _route(
    HubPaths.errorCodes,
    const TroubleshootingPage(initialTab: TroubleshootingTab.codes),
  ),
  GoRoute(
    path: '${HubPaths.errorCodes}/:code',
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      ErrorCodeDetailPage(code: state.pathParameters['code'] ?? ''),
    ),
  ),
  GoRoute(
    path: '${HubPaths.troubleshootingLogs}/:kind/:name',
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      TroubleshootingLogContentPage(
        kind:
            TroubleshootLogKind.fromTag(state.pathParameters['kind']) ??
            TroubleshootLogKind.runtime,
        name: state.pathParameters['name'] ?? '',
      ),
    ),
  ),
  _route(HubPaths.dataCleanup, const DataCleanupPage()),
  GoRoute(
    path: HubPaths.dataCleanupCategory,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      DataCleanupCategoryPage(
        categoryId: state.pathParameters['categoryId'] ?? 'runtime',
      ),
    ),
  ),
  _route(HubPaths.configTransfer, const ConfigTransferPage()),
  _route(HubPaths.configTransferIo, const ConfigTransferIoPage()),
  _route(HubPaths.configTransferAuto, const AutoBackupPage()),
  _route(HubPaths.configTransferHistory, const BackupHistoryPage()),
  _route(HubPaths.configTransferWebdav, const ConfigTransferWebdavPage()),
  _route(HubPaths.sponsorList, const SponsorListPage()),
];
