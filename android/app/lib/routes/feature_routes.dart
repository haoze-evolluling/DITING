import 'package:diting_android/pages/automation/automation_launcher_page.dart';
import 'package:diting_android/pages/health/health_page.dart';
import 'package:diting_android/pages/rules/rules_launcher_page.dart';
import 'package:diting_android/pages/network/dns64_page.dart';
import 'package:diting_android/pages/network/profiles/net_profile_page.dart';
import 'package:diting_android/pages/search/global_search_page.dart';
import 'package:diting_android/pages/server/server_launcher_page.dart';
import 'package:diting_android/pages/tools/tools_launcher_page.dart';
import 'package:diting_android/routes/page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:go_router/go_router.dart';

abstract final class ConfigPaths {
  static const userAgents = '/config/user-agents';
}

List<RouteBase> configRoutes() => [
  GoRoute(
    path: ConfigPaths.userAgents,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const AutomationLauncherPage(page: 'userAgents')),
  ),
];

abstract final class Dns64Paths {
  static const root = '/network/dns64';
}

List<RouteBase> dns64Routes() => [
  GoRoute(
    path: Dns64Paths.root,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const Dns64Page()),
  ),
];

abstract final class HealthPaths {
  static const root = '/health';
}

List<RouteBase> healthRoutes() => [
  GoRoute(
    path: HealthPaths.root,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const HealthPage()),
  ),
];

abstract final class NetworkProfilePaths {
  static const root = '/network/profiles';
}

List<RouteBase> networkProfileRoutes() => [
  GoRoute(
    path: NetworkProfilePaths.root,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const NetProfilePage()),
  ),
];

abstract final class SearchPaths {
  static const root = '/search';
}

List<RouteBase> searchRoutes() => [
  GoRoute(
    path: SearchPaths.root,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const GlobalSearchPage()),
  ),
];

abstract final class ServerPaths {
  static const settings = '/server/settings';
}

List<RouteBase> serverRoutes() => [
  GoRoute(
    path: ServerPaths.settings,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const ServerSettingsLauncherPage()),
  ),
];

abstract final class SubscriptionVersionPaths {
  static const root = '/hub/rules/versions';
}

List<RouteBase> subscriptionVersionRoutes() => [
  GoRoute(
    path: SubscriptionVersionPaths.root,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(
        state,
        const RulesLauncherPage(page: 'subscriptionVersions'),
      ),
  ),
];

abstract final class ToolPaths {
  static const speedTest = '/tools/speed-test';
  static const ping = '/tools/ping';
  static const dnsLookup = '/tools/dns-lookup';
  static const traceroute = '/tools/traceroute';
  static const dnsLeak = '/tools/dns-leak';
  static const captivePortal = '/tools/captive-portal';
}

List<RouteBase> toolsRoutes() => [
  GoRoute(
    path: ToolPaths.speedTest,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const ToolsLauncherPage(initialScreen: 'speedTest', standalone: true)),
  ),
  GoRoute(
    path: ToolPaths.ping,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const ToolsLauncherPage(initialScreen: 'ping', standalone: true)),
  ),
  GoRoute(
    path: ToolPaths.dnsLookup,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const ToolsLauncherPage(initialScreen: 'dnsLookup', standalone: true)),
  ),
  GoRoute(
    path: ToolPaths.traceroute,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const ToolsLauncherPage(initialScreen: 'traceroute', standalone: true)),
  ),
  GoRoute(
    path: ToolPaths.dnsLeak,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const ToolsLauncherPage(initialScreen: 'dnsLeak', standalone: true)),
  ),
  GoRoute(
    path: ToolPaths.captivePortal,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const ToolsLauncherPage(initialScreen: 'captivePortal', standalone: true)),
  ),
];
