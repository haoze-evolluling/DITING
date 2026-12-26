import 'package:diting_android/pages/automation/automation_launcher_page.dart';
import 'package:diting_android/routes/page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:go_router/go_router.dart';

abstract final class AutomationPaths {
  static const root = '/automation';
  static const profiles = '/automation/profiles';
  static const timetable = '/automation/timetable';
  static const onDemand = '/automation/on-demand';
  static String edit(String id) => '/automation/edit/$id';
}

List<RouteBase> automationRoutes() => [
  GoRoute(
    path: AutomationPaths.root,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      const AutomationLauncherPage(page: 'automation'),
    ),
  ),
  GoRoute(
    path: AutomationPaths.profiles,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      const AutomationLauncherPage(page: 'profiles'),
    ),
  ),
  GoRoute(
    path: AutomationPaths.timetable,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      const AutomationLauncherPage(page: 'timetable'),
    ),
  ),
  GoRoute(
    path: AutomationPaths.onDemand,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      const AutomationLauncherPage(page: 'onDemand'),
    ),
  ),
  GoRoute(
    path: '/automation/edit/:id',
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      AutomationLauncherPage(
        page: 'automationEdit',
        ruleId: state.pathParameters['id'] ?? 'new',
      ),
    ),
  ),
];
