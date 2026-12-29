import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/dashboard/dashboard_models.dart';
import 'package:diting_android/widgets/dashboard/dashboard_card.dart';
import 'package:diting_android/widgets/dashboard/dashboard_density.dart';
import 'package:diting_android/widgets/dashboard/dashboard_format.dart';
import 'package:diting_android/widgets/dashboard/dashboard_style.dart';
import 'package:diting_android/state/dashboard_providers.dart';
import 'package:diting_android/state/primary_provider_providers.dart';
import 'package:diting_android/state/service_stats_visibility.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class StatusCard extends ConsumerStatefulWidget {
  const StatusCard({super.key, this.onDetail});

  final VoidCallback? onDetail;

  @override
  ConsumerState<StatusCard> createState() => _StatusCardState();
}

class _StatusCardState extends ConsumerState<StatusCard>
    with
        PageVisibilityMixin<StatusCard>,
        ServiceStatsVisibilityMixin<StatusCard> {
  @override
  Widget build(BuildContext context) {
    final core = ref.watch(coreStateProvider);
    final mode = ref.watch(workModeProvider);
    final primary = ref.watch(primaryProviderProvider);
    final scale = DashboardDensityScope.scaleOf(context);
    final colorScheme = context.colorScheme;
    final (tone, label) = switch (core) {
      CoreState.running => (DashboardChipTone.ok, core.label(context.l10n)),
      CoreState.starting => (DashboardChipTone.idle, core.label(context.l10n)),
      CoreState.failed => (DashboardChipTone.warn, core.label(context.l10n)),
      CoreState.stopped => (DashboardChipTone.idle, core.label(context.l10n)),
    };
    return DashboardCard(
      semanticLabel: context.l10n.statusTitle,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          DashboardCardHeader(
            glyph: TablerIcons.activity,
            title: context.l10n.statusTitle,
            leading: [DashboardChip(label: label, tone: tone, dot: true)],
            trailing: [
              if (widget.onDetail != null)
                DashboardIconButton(
                  glyph: TablerIcons.chevron_right,
                  tooltip: context.l10n.dashboardDetailTooltip,
                  onPressed: widget.onDetail,
                ),
            ],
          ),
          SizedBox(height: 12 * scale),
          Text(context.l10n.statusUptime, style: DashboardText.label(context)),
          SizedBox(height: 2 * scale),
          if (core.isRunning)
            Consumer(
              builder: (context, ref, _) => Text(
                ref.watch(serviceStatsProvider.select((s) => s.uptimeLabel)),
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: DashboardText.figure(
                  context,
                  AppTextRole.metricMedium,
                  color: colorScheme.onSurface,
                ),
              ),
            )
          else
            _UptimePlaceholder(scale: scale),
          SizedBox(height: 14 * scale),
          Row(
            spacing: 16,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Expanded(
                flex: 3,
                child: _StatusCell(
                  label: context.l10n.statusActiveProvider,
                  value: primary?.name ?? context.l10n.statusNotSelected,
                  hint: primary?.address,
                ),
              ),
              Expanded(
                flex: 2,
                child: Consumer(
                  builder: (context, ref, _) => _StatusCell(
                    label: context.l10n.statusTodayQueries,
                    value: dashboardCount(
                      ref.watch(serviceStatsProvider.select((s) => s.queries)),
                    ),
                    hint: mode.title(context.l10n),
                  ),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _UptimePlaceholder extends StatelessWidget {
  const _UptimePlaceholder({required this.scale});

  final double scale;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return SizedBox(
      height: AppTextRole.metricMedium.leadingOf(context) * scale,
      child: Align(
        alignment: Alignment.centerLeft,
        child: Container(
          width: 44 * scale,
          height: 5 * scale,
          decoration: BoxDecoration(
            color: colorScheme.onSurfaceVariant.withValues(alpha: 0.22),
            borderRadius: AppRadius.standard,
          ),
        ),
      ),
    );
  }
}

class _StatusCell extends StatelessWidget {
  const _StatusCell({required this.label, required this.value, this.hint});

  final String label;
  final String value;

  final String? hint;

  @override
  Widget build(BuildContext context) {
    final hint = this.hint;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      spacing: 2,
      children: [
        Text(
          label,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: DashboardText.label(context),
        ),
        Text(
          value,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: DashboardText.figure(context, AppTextRole.metricCompact),
        ),
        if (hint != null && hint.isNotEmpty)
          Text(
            hint,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: DashboardText.label(context),
          ),
      ],
    );
  }
}
