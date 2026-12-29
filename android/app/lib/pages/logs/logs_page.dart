import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/widgets/dashboard/dashboard_density.dart';
import 'package:diting_android/pages/logs/log_dashboard_board.dart';
import 'package:diting_android/pages/logs/logs_shared.dart';
import 'package:diting_android/routes/routes.dart';
import 'package:diting_android/state/log_dashboard_layout_providers.dart';
import 'package:diting_android/state/log_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:diting_android/state/settings_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

class LogsPage extends ConsumerStatefulWidget {
  const LogsPage({super.key});

  @override
  ConsumerState<LogsPage> createState() => _LogsPageState();
}

class _LogsPageState extends ConsumerState<LogsPage>
    with
        PageVisibilityMixin<LogsPage>,
        LogPollingMixin<LogsPage>,
        LogScopeVisibilityMixin<LogsPage> {
  @override
  List<LogDataScope> get logScopes => const [
    LogDataScope.dashboard,
    LogDataScope.logStats,
    LogDataScope.trafficSnapshot,
  ];

  @override
  void onPageVisibilityChanged(bool visible) {
    super.onPageVisibilityChanged(visible);
    syncLogScopes(visible);
  }

  @override
  void dispose() {
    detachLogScopes();
    super.dispose();
  }

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      if (ref.read(workModeProvider) == AppWorkMode.server) return;
      ref.read(powerProvider.notifier).syncStatus();
    });
  }

  @override
  Widget build(BuildContext context) {
    final mode = ref.watch(logModeProvider);
    final editing = ref.watch(logDashboardEditingProvider);
    return DashboardDensityScopeHost(
      child: CommonScaffold(
        title: editing
            ? context.l10n.homeEditDashboard
            : context.l10n.logsDashboardTitle,
        primaryAction: IconButtonData(
          glyph: editing ? TablerIcons.check : TablerIcons.layout_grid_add,
          tooltip: editing
              ? context.l10n.homeDone
              : context.l10n.homeEditDashboard,
          onPressed: () =>
              ref.read(logDashboardEditingProvider.notifier).toggle(),
        ),
        actions: [
          if (!editing) ...[
            IconButton(
              tooltip: context.l10n.logsModeTooltip,
              onPressed: () => context.push(HubPaths.logRetention),
              icon: const Icon(TablerIcons.adjustments),
            ),
            const LogRefreshButton(),
          ],
        ],
        body: PageBody(
          children: [
            const SizedBox(height: 8),
            LogDashboardBoard(mode: mode),
            const SizedBox(height: 8),
          ],
        ),
      ),
    );
  }
}
