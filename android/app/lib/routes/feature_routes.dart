import 'package:diting_android/pages/config/user_agents_page.dart';
import 'package:diting_android/pages/health/health_page.dart';
import 'package:diting_android/pages/hub/subscription/subscription_version_page.dart';
import 'package:diting_android/pages/network/connection_monitor_page.dart';
import 'package:diting_android/pages/network/connection_rate_limit_page.dart';
import 'package:diting_android/pages/network/dns64_page.dart';
import 'package:diting_android/pages/network/network_diagnostics_page.dart';
import 'package:diting_android/pages/network/privacy_suite_page.dart';
import 'package:diting_android/pages/network/profiles/net_profile_page.dart';
import 'package:diting_android/pages/search/global_search_page.dart';
import 'package:diting_android/pages/server/server_settings_page.dart';
import 'package:diting_android/pages/tools/tools_page.dart';
import 'package:diting_android/routes/page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:go_router/go_router.dart';

/// 单页功能入口的路由：配置、网络工具、搜索、服务器等。
abstract final class ConfigPaths {
  static const userAgents = '/config/user-agents';
}

List<RouteBase> configRoutes() => [
  GoRoute(
    path: ConfigPaths.userAgents,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const UserAgentsConfigPage()),
  ),
];

abstract final class ConnectionRateLimitPaths {
  static const root = '/network/connection-rate-limit';
}

List<RouteBase> connectionRateLimitRoutes() => [
  GoRoute(
    path: ConnectionRateLimitPaths.root,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const ConnectionRateLimitPage()),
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

abstract final class FlowPaths {
  static const root = '/network/flow';
}

List<RouteBase> flowRoutes() => [
  GoRoute(
    path: FlowPaths.root,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const ConnectionMonitorPage()),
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

abstract final class NetworkDiagnosticsPaths {
  static const root = '/network/diagnostics';
}

List<RouteBase> networkDiagnosticsRoutes() => [
  GoRoute(
    path: NetworkDiagnosticsPaths.root,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const NetworkDiagnosticsPage()),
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

abstract final class PrivacySuitePaths {
  static const root = '/network/privacy';
}

List<RouteBase> privacySuiteRoutes() => [
  GoRoute(
    path: PrivacySuitePaths.root,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const PrivacySuitePage()),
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

/// 服务器模式保留的专属模块入口。
abstract final class ServerPaths {
  static const settings = '/server/settings';
}

List<RouteBase> serverRoutes() => [
  GoRoute(
    path: ServerPaths.settings,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const ServerSettingsPage()),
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
        androidDefaultPage(state, const SubscriptionVersionPage()),
  ),
];

abstract final class ToolPaths {
  static const speedTest = '/tools/speed-test';
  static const ping = '/tools/ping';
  static const dnsLookup = '/tools/dns-lookup';
  static const traceroute = '/tools/traceroute';
}

List<RouteBase> toolsRoutes() => [
  GoRoute(
    path: ToolPaths.speedTest,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const SpeedTestPage()),
  ),
  GoRoute(
    path: ToolPaths.ping,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const PingTestPage()),
  ),
  GoRoute(
    path: ToolPaths.dnsLookup,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const DnsLookupPage()),
  ),
  GoRoute(
    path: ToolPaths.traceroute,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) =>
        androidDefaultPage(state, const TraceroutePage()),
  ),
];
