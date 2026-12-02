import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/logs/log_dashboard_widgets.dart';
import 'package:diting_android/widgets/dashboard/dashboard_density.dart';
import 'package:diting_android/widgets/dashboard/dashboard_edit_list.dart';
import 'package:diting_android/widgets/dashboard/dashboard_style.dart';
import 'package:diting_android/pages/logs/log_dashboard_cards.dart';
import 'package:diting_android/state/hub_settings_providers.dart';
import 'package:diting_android/state/log_dashboard_layout_providers.dart';
import 'package:diting_android/state/settings_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class LogDashboardBoard extends ConsumerWidget {
  const LogDashboardBoard({super.key, required this.mode});

  final LegacyLogMode mode;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final widgets = ref.watch(visibleLogDashboardWidgetsProvider(mode));
    final editing = ref.watch(logDashboardEditingProvider);
    final side = dashboardMobileSideOf(MediaQuery.sizeOf(context).width);
    final Widget body;
    if (editing) {
      body = _EditingBoard(mode: mode, widgets: widgets);
    } else if (widgets.isEmpty) {
      body = Padding(
        padding: const EdgeInsets.only(top: 40),
        child: NullStatus(
          illustration: NullStatusIllustration.data,
          label: context.l10n.dashboardEmptyLabel,
          description: context.l10n.dashboardEmptyDescription,
          action: FilledButton.tonal(
            onPressed: () =>
                ref.read(logDashboardEditingProvider.notifier).enter(),
            child: Text(context.l10n.dashboardEnterEditMode),
          ),
        ),
      );
    } else {
      body = Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: dashboardCardGap,
        children: [
          for (final widget in widgets)
            KeyedSubtree(
              key: ValueKey(widget),
              child: buildLogDashboardCard(context, widget, mode),
            ),
        ],
      );
    }
    return Padding(
      padding: EdgeInsets.symmetric(horizontal: side),
      child: body,
    );
  }
}

class _EditingBoard extends ConsumerWidget {
  const _EditingBoard({required this.mode, required this.widgets});

  final LegacyLogMode mode;
  final List<LogDashboardWidget> widgets;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final colorScheme = context.colorScheme;
    final notifier = ref.read(logDashboardWidgetsProvider(mode).notifier);
    return DashboardEditList<LogDashboardWidget>(
      items: widgets,
      hint: Container(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
        decoration: ShapeDecoration(
          color: colorScheme.primaryContainer,
          shape: AppShape.standard,
        ),
        child: Text(
          context.l10n.logDashboardEditHint(mode.label(context.l10n)),
          style: AppTextRole.caption
              .of(context)
              .copyWith(color: colorScheme.onPrimaryContainer),
        ),
      ),
      onReorder: (oldIndex, newIndex) =>
          notifier.moveVisible(widgets, oldIndex, newIndex),
      onRemove: (widget) => notifier.remove(widget),
      itemBuilder: (context, widget) =>
          buildLogDashboardCard(context, widget, mode, interactive: false),
      labelOf: (context, widget) => widget.label(context.l10n),
      onAdd: () => showSheet<void>(
        context: context,
        builder: (_) => LogDashboardAddSheet(mode: mode),
      ),
    );
  }
}

class LogDashboardAddSheet extends ConsumerWidget {
  const LogDashboardAddSheet({super.key, required this.mode});

  final LegacyLogMode mode;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final stored = ref.watch(logDashboardWidgetsProvider(mode));
    final showAi = ref.watch(agentKeyConfiguredProvider);
    final notifier = ref.read(logDashboardWidgetsProvider(mode).notifier);
    final available = [
      for (final widget in logDashboardCatalogOf(mode))
        if (!stored.contains(widget) &&
            (showAi || widget != LogDashboardWidget.aiInsight))
          widget,
    ];
    return CommonScaffold(
      title: context.l10n.dashboardAddCard,
      actions: [
        TextButton(
          onPressed: notifier.reset,
          child: Text(context.l10n.dashboardRestoreDefaults),
        ),
      ],
      body: available.isEmpty
          ? AppBarClearance(
              child: Center(
                child: NullStatus(
                  illustration: NullStatusIllustration.data,
                  label: context.l10n.dashboardAllCardsAdded,
                  description: context.l10n.dashboardAllCardsAddedDescription,
                ),
              ),
            )
          : ListView(
              padding: EdgeInsets.only(
                top: context.contentTopPadding,
                bottom: 24,
              ),
              children: [
                ListHeader(title: context.l10n.dashboardAvailableCards),
                for (final widget in available)
                  ListItem(
                    title: Text(widget.label(context.l10n)),
                    subtitle: Text(widget.description(context.l10n)),
                    trailing: const Icon(TablerIcons.circle_plus, size: 20),
                    onTap: () {
                      notifier.add(widget);
                      Navigator.of(context).maybePop();
                    },
                  ),
                ListFooter(text: context.l10n.logDashboardModeFooter),
              ],
            ),
    );
  }
}
