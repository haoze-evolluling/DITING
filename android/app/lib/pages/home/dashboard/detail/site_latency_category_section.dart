library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/native/diagnostics_bridge.dart';
import 'package:diting_android/data/dashboard/site_latency_categories.dart';
import 'package:diting_android/data/dashboard/site_latency_targets.dart';
import 'package:diting_android/pages/home/dashboard/cards/site_latency_sheet.dart';
import 'package:diting_android/widgets/dashboard/dashboard_style.dart';
import 'package:diting_android/pages/home/dashboard/detail/dashboard_detail_parts.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:material_ui/material_ui.dart';

class SiteLatencyCategorySection extends StatelessWidget {
  const SiteLatencyCategorySection({
    super.key,
    required this.category,
    required this.targets,
    required this.results,
    required this.probing,
    required this.onProbe,
    required this.lastRunAt,
  });

  final SiteCategory category;
  final List<SiteLatencyTarget> targets;
  final Map<String, PingSummary> results;
  final bool probing;
  final VoidCallback onProbe;
  final DateTime? lastRunAt;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final measured = [for (final target in targets) ?results[target.id]];
    final alive = measured.where((result) => result.success).length;
    final String verdict;
    if (probing) {
      verdict = context.l10n.siteLatencyTesting;
    } else if (measured.isEmpty) {
      verdict = context.l10n.siteLatencySitesCount(targets.length);
    } else {
      verdict = context.l10n.siteLatencyAliveRatio(alive, targets.length);
    }
    final Color verdictColor;
    if (measured.isEmpty) {
      verdictColor = colorScheme.onSurfaceVariant;
    } else if (alive == targets.length) {
      verdictColor = colorScheme.success;
    } else {
      verdictColor = colorScheme.warning;
    }
    return DashboardDetailCard(
      glyph: category.icon,
      title: category.label(context.l10n),
      trailing: [
        Text(verdict, style: DashboardText.label(context, color: verdictColor)),
        IconButton(
          tooltip: context.l10n.siteLatencyTestCategory(
            category.label(context.l10n),
          ),
          onPressed: probing ? null : onProbe,
          icon: const Icon(TablerIcons.target, size: 18),
          style: IconButton.styleFrom(
            padding: EdgeInsets.zero,
            minimumSize: const Size.square(32),
            fixedSize: const Size.square(32),
            tapTargetSize: MaterialTapTargetSize.shrinkWrap,
            foregroundColor: colorScheme.onSurfaceVariant,
          ),
        ),
      ],
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (final (index, target) in targets.indexed) ...[
            if (index > 0)
              Container(height: 1, color: CommonDivider.colorOf(context)),
            SiteLatencyRow(
              target: target,
              summary: results[target.id],
              probing: probing,
              onTap: () => showSheet<void>(
                context: context,
                builder: (_) => SiteLatencyTargetSheet(
                  target: target,
                  summary: results[target.id],
                  lastRunAt: lastRunAt,
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}

class SiteLatencyRow extends StatelessWidget {
  const SiteLatencyRow({
    super.key,
    required this.target,
    required this.summary,
    required this.probing,
    required this.onTap,
  });

  final SiteLatencyTarget target;
  final PingSummary? summary;
  final bool probing;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final summary = this.summary;
    final pending = probing || summary == null;
    final ok = summary?.success ?? false;
    final Color statusColor;
    if (pending) {
      statusColor = colorScheme.onSurfaceVariant;
    } else if (ok) {
      statusColor = colorScheme.success;
    } else {
      statusColor = colorScheme.error;
    }
    final String status;
    if (probing) {
      status = context.l10n.siteLatencyTesting;
    } else if (summary == null) {
      status = context.l10n.siteLatencyNotTested;
    } else if (summary.success) {
      status = _latency(summary, context.l10n);
    } else {
      status = context.l10n.commonFailed;
    }
    return Semantics(
      button: true,
      label: '${target.name} $status',
      child: InkWell(
        customBorder: AppShape.standard,
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 6),
          child: Row(
            spacing: 12,
            children: [
              Container(
                width: 30,
                height: 30,
                decoration: ShapeDecoration(
                  color: DashboardColors.of(context).tone,
                  shape: AppShape.standard,
                ),
                child: Center(
                  child: SiteIconView(
                    target.icon,
                    size: 17,
                    color: statusColor,
                  ),
                ),
              ),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  spacing: 1,
                  children: [
                    Text(
                      target.name,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: AppTextRole.bodyStrong.of(context),
                    ),
                    Text(
                      target.host,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: AppTextRole.micro
                          .of(context)
                          .copyWith(
                            color: colorScheme.onSurfaceVariant,
                            fontFeatures: appTabularFigures,
                          ),
                    ),
                  ],
                ),
              ),
              Text(
                status,
                style: AppTextRole.sectionLabel
                    .of(context)
                    .copyWith(color: statusColor),
              ),
              Icon(
                TablerIcons.chevron_right,
                size: 14,
                color: colorScheme.onSurfaceVariant,
              ),
            ],
          ),
        ),
      ),
    );
  }

  static String _latency(PingSummary summary, AppL10n l10n) {
    final avg = summary.avgMs;
    if (avg == null) return l10n.siteLatencyNoReply;
    return summary.measuredWithFallback
        ? '${avg.round()} ms*'
        : '${avg.round()} ms';
  }
}
