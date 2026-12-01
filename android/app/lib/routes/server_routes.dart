import 'package:diting_android/pages/server/server_settings_page.dart';
import 'package:diting_android/routes/page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:go_router/go_router.dart';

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
