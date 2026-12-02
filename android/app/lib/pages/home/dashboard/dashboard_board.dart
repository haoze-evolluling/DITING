import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/dashboard/dashboard_models.dart';
import 'package:diting_android/pages/home/dashboard/cards/intranet_ip_card.dart';
import 'package:diting_android/pages/home/dashboard/cards/memory_card.dart';
import 'package:diting_android/pages/home/dashboard/cards/network_speed_card.dart';
import 'package:diting_android/pages/home/dashboard/cards/provider_card.dart';
import 'package:diting_android/pages/home/dashboard/cards/resolution_card.dart';
import 'package:diting_android/pages/home/dashboard/cards/site_latency_card.dart';
import 'package:diting_android/pages/home/dashboard/cards/status_card.dart';
import 'package:diting_android/widgets/dashboard/dashboard_card.dart';
import 'package:diting_android/widgets/dashboard/dashboard_density.dart';
import 'package:diting_android/widgets/dashboard/dashboard_edit_list.dart';
import 'package:diting_android/widgets/dashboard/dashboard_style.dart';
import 'package:diting_android/pages/home/dashboard/edit/dashboard_edit_sheet.dart';
import 'package:diting_android/state/dashboard_providers.dart';
import 'package:diting_android/widgets/notice.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class DashboardCardActions {
  const DashboardCardActions({this.onOpenDetail});

  static const none = DashboardCardActions();

  final ValueChanged<DashboardWidget>? onOpenDetail;

  VoidCallback? detailOf(DashboardWidget widget) {
    final open = onOpenDetail;
    if (open == null) return null;
    return () => open(widget);
  }
}

Widget buildDashboardCard(
  DashboardWidget widget,
  DashboardCardActions actions,
) {
  return switch (widget) {
    DashboardWidget.provider => const ProviderCard(),
    DashboardWidget.resolution => const ResolutionCard(),
    DashboardWidget.status => StatusCard(onDetail: actions.detailOf(widget)),
    DashboardWidget.networkSpeed => NetworkSpeedCard(
      onDetail: actions.detailOf(widget),
    ),
    DashboardWidget.siteLatency => SiteLatencyCard(
      onDetail: actions.detailOf(widget),
    ),
    DashboardWidget.memoryInfo => MemoryCard(
      onDetail: actions.detailOf(widget),
    ),
    DashboardWidget.intranetIp => IntranetIpCard(
      onDetail: actions.detailOf(widget),
    ),
  };
}

class DashboardBoard extends ConsumerWidget {
  const DashboardBoard({super.key, this.actions = DashboardCardActions.none});

  final DashboardCardActions actions;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final widgets = ref.watch(visibleDashboardWidgetsProvider);
    final editing = ref.watch(dashboardEditingProvider);
    final side = dashboardMobileSideOf(MediaQuery.sizeOf(context).width);
    if (editing) {
      return _EditingBoard(widgets: widgets, side: side);
    }
    if (widgets.isEmpty) {
      return _EmptyBoard(side: side);
    }
    return Padding(
      padding: EdgeInsets.symmetric(horizontal: side),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: dashboardCardGap,
        children: [
          for (final widget in widgets)
            DashboardCardEntrance(
              key: ValueKey(widget),
              child: buildDashboardCard(widget, actions),
            ),
        ],
      ),
    );
  }
}

class _EmptyBoard extends ConsumerWidget {
  const _EmptyBoard({required this.side});

  final double side;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return Padding(
      padding: EdgeInsets.fromLTRB(side, 40, side, 0),
      child: NullStatus(
        illustration: NullStatusIllustration.data,
        label: context.l10n.dashboardEmptyLabel,
        description: context.l10n.dashboardEmptyDescription,
        action: FilledButton.tonal(
          onPressed: () => ref.read(dashboardEditingProvider.notifier).enter(),
          child: Text(context.l10n.dashboardEnterEditMode),
        ),
      ),
    );
  }
}

class _EditingBoard extends ConsumerWidget {
  const _EditingBoard({required this.widgets, required this.side});

  final List<DashboardWidget> widgets;
  final double side;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final colorScheme = context.colorScheme;
    return Padding(
      padding: EdgeInsets.symmetric(horizontal: side),
      child: DashboardEditList<DashboardWidget>(
        items: widgets,
        hint: InlineNotice(
          message: context.l10n.dashboardEditHint,
          glyph: TablerIcons.info_circle,
          color: colorScheme.primaryContainer,
          foregroundColor: colorScheme.onPrimaryContainer,
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
        ),
        onReorder: (oldIndex, newIndex) => ref
            .read(dashboardWidgetsProvider.notifier)
            .moveVisible(widgets, oldIndex, newIndex),
        onRemove: (widget) =>
            ref.read(dashboardWidgetsProvider.notifier).remove(widget),
        itemBuilder: (context, widget) =>
            buildDashboardCard(widget, DashboardCardActions.none),
        onAdd: () => showSheet<void>(
          context: context,
          builder: (_) => const DashboardEditSheet(),
        ),
      ),
    );
  }
}
