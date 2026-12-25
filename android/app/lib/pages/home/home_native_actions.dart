library;

import 'package:diting_android/data/dashboard/dashboard_models.dart';
import 'package:diting_android/pages/mode/mode_select_page.dart';
import 'package:diting_android/routes/home_detail_routes.dart';
import 'package:diting_android/state/appearance_providers.dart';
import 'package:diting_android/state/dashboard_providers.dart';
import 'package:diting_android/state/home_dashboard_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

/// 原生「首页」Activity 委托的交互动作：复用 Flutter 侧既有实现。
///
/// 返回值里 `flutter: true` 表示该动作由 Flutter 承接界面（原生侧随即结束本页）。
Future<Map<String, Object?>> handleHomeTabAction(
  BuildContext context,
  ProviderContainer container,
  String action,
  Map<String, Object?> args,
) async {
  switch (action) {
    case 'togglePower':
      await container.read(powerProvider.notifier).toggle();
      return const <String, Object?>{'ok': true};
    case 'setDashboardEditing':
      container
          .read(dashboardEditingProvider.notifier)
          .set(args['value'] == true);
      return const <String, Object?>{'ok': true};
    case 'setDashboardWidgets':
      final kinds = (args['kinds'] as List<Object?>? ?? const <Object?>[])
          .cast<String?>();
      container
          .read(dashboardWidgetsProvider.notifier)
          .replace([
            for (final kind in kinds)
              for (final widget in DashboardWidget.values)
                if (widget.name == kind) widget,
          ]);
      return const <String, Object?>{'ok': true};
    case 'restoreDefaultWidgets':
      container.read(dashboardWidgetsProvider.notifier).reset();
      return const <String, Object?>{'ok': true};
    case 'selectResolution':
      final id = args['id'] as String? ?? '';
      final mode = ResolutionMode.values
          .where((value) => value.storageValue == id)
          .firstOrNull;
      if (mode == null) return const <String, Object?>{'ok': false};
      container.read(resolutionModeProvider.notifier).select(mode);
      return const <String, Object?>{'ok': true};
    case 'reloadSiteLatency':
      await container.read(homeSiteLatencyProvider.notifier).probe();
      return const <String, Object?>{'ok': true};
    case 'openHomeDetail':
      final kind = args['kind'] as String? ?? '';
      final widget = DashboardWidget.values
          .where((value) => value.name == kind)
          .firstOrNull;
      final path = widget == null ? null : homeDetailPathOf(widget);
      if (path == null) return const <String, Object?>{'ok': false};
      context.push(path);
      return const <String, Object?>{'ok': true, 'flutter': true};
    case 'selectProvider':
      container
          .read(selectedProviderProvider.notifier)
          .select(args['id'] as String? ?? '');
      return const <String, Object?>{'ok': true};
    case 'toggleRaceProvider':
      final ok = container
          .read(raceProvidersProvider.notifier)
          .toggle(args['id'] as String? ?? '');
      return <String, Object?>{'ok': ok};
    case 'openRoute':
      final route = args['route'] as String? ?? '';
      if (route.isEmpty) return const <String, Object?>{'ok': false};
      context.push(route);
      return const <String, Object?>{'ok': true, 'flutter': true};
    case 'openModeSelect':
      await openModeSelect(context);
      return const <String, Object?>{'ok': true, 'flutter': true};
    default:
      return const <String, Object?>{};
  }
}
