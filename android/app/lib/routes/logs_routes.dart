library;

import 'package:diting_android/pages/logs/logs_launcher_page.dart';
import 'package:diting_android/routes/page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:go_router/go_router.dart';

abstract final class LogPaths {
  static const cache = '/logs/cache';

  static const race = '/logs/race';

  static const bootstrap = '/logs/bootstrap';

  static const subscriptionStats = '/logs/subscription-stats';

  static const hitRanking = '/logs/hit-ranking';
}

List<RouteBase> logsRoutes() => [
  GoRoute(
    path: LogPaths.cache,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      const LogsSubpageLauncherPage(screen: 'cache'),
    ),
  ),
  GoRoute(
    path: LogPaths.race,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      const LogsSubpageLauncherPage(screen: 'race'),
    ),
  ),
  GoRoute(
    path: LogPaths.bootstrap,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      const LogsSubpageLauncherPage(screen: 'bootstrap'),
    ),
  ),
  GoRoute(
    path: LogPaths.subscriptionStats,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      const LogsSubpageLauncherPage(screen: 'subscriptionStats'),
    ),
  ),
  GoRoute(
    path: LogPaths.hitRanking,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      const LogsSubpageLauncherPage(screen: 'hitRanking'),
    ),
  ),
];
