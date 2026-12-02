import 'package:diting_android/pages/hub/subscription/subscription_version_page.dart';
import 'package:diting_android/routes/page.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:go_router/go_router.dart';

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
