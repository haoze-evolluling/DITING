library;

import 'package:diting_android/pages/about/about_page.dart';
import 'package:diting_android/pages/appearance/foreground_background_page.dart';
import 'package:diting_android/pages/hub/config/config_transfer_page.dart';
import 'package:diting_android/pages/hub/provider/provider_management_page.dart';
import 'package:diting_android/pages/hub/provider/provider_visibility_page.dart';
import 'package:diting_android/pages/hub/rules/resolution_mode_page.dart';
import 'package:diting_android/pages/hub/storage/cache_settings_page.dart';
import 'package:diting_android/pages/hub/rules/app_rules_page.dart';
import 'package:diting_android/pages/hub/feature_hub/hidden_features_page.dart';
import 'package:diting_android/pages/mode/mode_onboarding_page.dart';
import 'package:diting_android/pages/mode/mode_select_page.dart';
import 'package:diting_android/pages/system/developer_page.dart';
import 'package:diting_android/pages/system/language_settings_page.dart';
import 'package:diting_android/pages/hub/network/http_inspection_page.dart';
import 'package:diting_android/pages/hub/network/outbound_proxy_page.dart';
import 'package:diting_android/pages/network/connection_monitor_page.dart';
import 'package:diting_android/pages/network/connection_rate_limit_page.dart';
import 'package:diting_android/pages/network/privacy_suite_page.dart';
import 'package:diting_android/pages/settings/settings_page.dart';
import 'package:flutter/widgets.dart';
import 'package:go_router/go_router.dart';

abstract final class Routes {
  static const home = '/';
  static const hub = '/hub';
  static const logs = '/logs';
  static const traffic = '/traffic';
  static const tools = '/tools';
  static const settings = '/settings';

  static const rules = '/rules';
  static const batchEditor = '/rules/batch';
  static const subscriptions = '/subscriptions';
  static const about = '/about';
  static const modeSelect = '/mode/select';
  static const modeOnboarding = '/mode/onboarding';

  static String rulesOf(String kind) => '$rules/$kind';
}

const branchOrder = <String>[
  Routes.home,
  Routes.hub,
  Routes.logs,
  Routes.traffic,
  Routes.tools,
];

int branchIndexOf(String location) {
  var bestIndex = 0;
  var bestLength = -1;
  for (var index = 0; index < branchOrder.length; index++) {
    final prefix = branchOrder[index];
    if (!location.startsWith(prefix)) continue;
    final isBoundary =
        location.length == prefix.length ||
        prefix.endsWith('/') ||
        location[prefix.length] == '/';
    if (!isBoundary) continue;
    if (prefix.length > bestLength) {
      bestLength = prefix.length;
      bestIndex = index;
    }
  }
  return bestIndex;
}

String branchLocationOf(int index) =>
    index >= 0 && index < branchOrder.length ? branchOrder[index] : Routes.home;

bool isBranchRoot(String location) {
  for (final root in branchOrder) {
    if (root == location) return true;
  }
  return false;
}

bool goToBranch(BuildContext context, String location) {
  final shell = StatefulNavigationShell.maybeOf(context);
  if (shell == null) {
    return false;
  }
  shell.goBranch(branchIndexOf(location));
  return true;
}

void openLocation(BuildContext context, String location) {
  // 「前后台行为」及其子页面（IPv6、自定义路由、排除路由）由独立原生 Activity 承载。
  if (location == '/settings/background') {
    openForegroundBackground(context);
    return;
  }
  if (location == '/settings/ipv6') {
    openForegroundBackground(context, initialScreen: 'ipv6');
    return;
  }
  if (location == '/settings/route-include') {
    openForegroundBackground(context, initialScreen: 'routeInclude');
    return;
  }
  if (location == '/settings/route-exclude') {
    openForegroundBackground(context, initialScreen: 'routeExclude');
    return;
  }
  // 「其他设置」已是一个独立的原生 Activity，不再走 Flutter 路由。
  if (location == Routes.settings) {
    openOtherSettings(context);
    return;
  }
  // 「关于」及其子页面（更新设置、致谢、免责声明、赞助、赞助者名单）由独立原生 Activity 承载。
  if (location == Routes.about) {
    openAboutPage(context);
    return;
  }
  if (location == '/sponsor') {
    openAboutPage(context, initialScreen: 'sponsor');
    return;
  }
  if (location == '/about/credits') {
    openAboutPage(context, initialScreen: 'credits');
    return;
  }
  if (location == '/about/update') {
    openAboutPage(context, initialScreen: 'update');
    return;
  }
  if (location == '/hub/sponsor-list') {
    openAboutPage(context, initialScreen: 'sponsorList');
    return;
  }
  // 「备份与迁移」及其全部子页面同样由独立的原生 Activity 承载。
  if (location == '/hub/config-transfer' ||
      location.startsWith('/hub/config-transfer/')) {
    openConfigTransferPage(
      context,
      initialScreen: switch (location) {
        '/hub/config-transfer/io' => 'io',
        '/hub/config-transfer/auto' => 'auto',
        '/hub/config-transfer/history' => 'history',
        '/hub/config-transfer/webdav' => 'webdav',
        _ => 'main',
      },
    );
    return;
  }
  // 「应用规则」及其子页面（禁止联网应用、排除应用）由独立原生 Activity 承载。
  if (location == '/hub/app-rules' ||
      location == '/hub/blocked-apps' ||
      location == '/hub/excluded-apps') {
    openAppRules(
      context,
      initialScreen: switch (location) {
        '/hub/blocked-apps' => 'blockedApps',
        '/hub/excluded-apps' => 'excludedApps',
        _ => 'main',
      },
    );
    return;
  }
  // 「解析服务商 / 解析策略 / DNS 缓存 / 服务显示」由独立原生 Activity 承载。
  if (location == '/hub/providers') {
    openDnsProviderManagement(context);
    return;
  }
  if (location == '/hub/resolution') {
    openDnsResolution(context);
    return;
  }
  if (location.startsWith('/hub/resolution/')) {
    openDnsResolution(
      context,
      modeId: location.substring('/hub/resolution/'.length),
    );
    return;
  }
  if (location == '/hub/cache') {
    openDnsCache(context);
    return;
  }
  if (location == '/hub/provider-visibility') {
    openProviderVisibility(context);
    return;
  }
  // 「出站代理」同样是独立的原生 Activity。
  if (location == '/hub/outbound-proxy') {
    openOutboundProxy(context);
    return;
  }
  // 「HTTPS 检查」及其全部子页面也由独立的原生 Activity 承载。
  if (location == '/hub/https-inspection' ||
      location.startsWith('/hub/https-inspection/')) {
    openHttpsInspection(
      context,
      initialScreen: switch (location) {
        '/hub/https-inspection/apps' => 'apps',
        '/hub/https-inspection/advanced' => 'advanced',
        '/hub/https-inspection/host-scope' => 'hostScope',
        '/hub/https-inspection/bypass' => 'bypass',
        '/hub/https-inspection/ca' => 'ca',
        '/hub/https-inspection/ca/guide' => 'caGuide',
        _ => 'main',
      },
    );
    return;
  }
  // 「隐藏功能」同样由独立的原生 Activity 承载。
  if (location == '/hub/hidden-features') {
    openHiddenFeatures(context);
    return;
  }
  // 「连接限速 / 隐私保护 / 连接监控」也由独立的原生 Activity 承载。
  if (location == '/network/connection-rate-limit') {
    openConnectionRateLimit(context);
    return;
  }
  if (location == '/network/privacy') {
    openPrivacySuite(context);
    return;
  }
  if (location == '/network/flow') {
    openConnectionMonitor(context);
    return;
  }
  // 「运行模式 / 使用向导 / 语言设置 / 开发者选项」均为独立原生 Activity。
  if (location == Routes.modeSelect) {
    openModeSelect(context);
    return;
  }
  if (location == Routes.modeOnboarding) {
    openModeOnboarding(context);
    return;
  }
  if (location == '/settings/language') {
    openLanguageSettings(context);
    return;
  }
  if (location == '/developer') {
    openDeveloperSettings(context);
    return;
  }
  if (isBranchRoot(location) && goToBranch(context, location)) {
    return;
  }
  context.push(location);
}
