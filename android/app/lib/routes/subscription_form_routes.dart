import 'package:diting_android/pages/rules/rules_launcher_page.dart';
import 'package:diting_android/routes/page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:go_router/go_router.dart';

abstract final class SubscriptionFormPaths {
  static const add = '/subscriptions/add';
  static const editPattern = '/subscriptions/edit/:id';

  static String editOf(int id) => '/subscriptions/edit/$id';

  static String addPrefilled(String url) =>
      Uri(path: add, queryParameters: {'url': url}).toString();
}

List<RouteBase> subscriptionFormRoutes() => [
  GoRoute(
    path: SubscriptionFormPaths.add,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      RulesLauncherPage(
        page: 'subscriptionEdit',
        prefillUrl: state.uri.queryParameters['url'],
      ),
    ),
  ),
  GoRoute(
    path: SubscriptionFormPaths.editPattern,
    parentNavigatorKey: rootNavigatorKey,
    pageBuilder: (context, state) => androidDefaultPage(
      state,
      RulesLauncherPage(
        page: 'subscriptionEdit',
        subscriptionId: int.tryParse(state.pathParameters['id'] ?? ''),
      ),
    ),
  ),
];
