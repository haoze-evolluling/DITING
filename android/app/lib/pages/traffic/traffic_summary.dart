part of 'traffic_page.dart';

class _TrafficSummaryCard extends StatelessWidget {
  const _TrafficSummaryCard({
    required this.data,
    required this.onOlder,
    required this.onNewer,
    required this.onSelect,
  });

  final TrafficViewData data;
  final VoidCallback onOlder;
  final VoidCallback? onNewer;
  final ValueChanged<int?> onSelect;

  @override
  Widget build(BuildContext context) {
    final point = data.shown;
    return CommonCard(
      inert: true,
      padding: const EdgeInsets.fromLTRB(20, 18, 20, 16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 14,
        children: [
          _SummaryHeader(data: data, onOlder: onOlder, onNewer: onNewer),
          _SummaryFigures(point: point),
          _TrafficChart(
            range: data.range,
            points: data.points,
            selected: data.selected,
            onSelect: onSelect,
            hourlyMissing: data.hourlyMissing,
          ),
          _SummarySplit(point: point),
        ],
      ),
    );
  }
}

class _SummaryHeader extends StatelessWidget {
  const _SummaryHeader({
    required this.data,
    required this.onOlder,
    required this.onNewer,
  });

  final TrafficViewData data;
  final VoidCallback onOlder;
  final VoidCallback? onNewer;

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final selected = data.selected;
    final title = selected == null
        ? _rangeTitle(context, data.range)
        : _barTitle(context, data.range, selected);
    final subtitle = selected == null
        ? _rangeSubtitle(context, data.range)
        : _rangeTitle(context, data.range);
    return Row(
      spacing: 8,
      children: [
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                title,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: AppTextRole.cardTitle.of(context),
              ),
              Text(
                subtitle,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: AppTextRole.caption.of(context),
              ),
            ],
          ),
        ),
        TonalButtonGroup(
          size: TonalButtonSize.section,
          children: [
            AppBarActionButton(
              data: IconButtonData(
                glyph: TablerIcons.chevron_left,
                tooltip: l10n.trafficPreviousPeriod,
                onPressed: onOlder,
              ),
            ),
            AppBarActionButton(
              data: IconButtonData(
                glyph: TablerIcons.chevron_right,
                tooltip: l10n.trafficNextPeriod,
                onPressed: onNewer,
              ),
            ),
          ],
        ),
      ],
    );
  }
}

class _SummaryFigures extends StatelessWidget {
  const _SummaryFigures({required this.point});

  final TrafficPoint point;

  @override
  Widget build(BuildContext context) {
    final (value, unit) = _splitTraffic(obsFormatBytes(point.total));
    final secondary = context.colorScheme.onSurfaceVariant;
    return Row(
      spacing: 16,
      children: [
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            spacing: 2,
            children: [
              Text.rich(
                TextSpan(
                  text: value,
                  style: DashboardText.figure(context, AppTextRole.metricLarge),
                  children: [
                    if (unit.isNotEmpty)
                      TextSpan(
                        text: ' $unit',
                        style: AppTextRole.metricUnit.of(context),
                      ),
                  ],
                ),
                maxLines: 1,
              ),
              Wrap(
                spacing: 12,
                children: [
                  for (final (glyph, label, bytes) in [
                    (
                      TablerIcons.arrow_down,
                      context.l10n.speedDownload,
                      point.down,
                    ),
                    (TablerIcons.arrow_up, context.l10n.speedUpload, point.up),
                  ])
                    Semantics(
                      label: label,
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        spacing: 3,
                        children: [
                          Icon(glyph, size: 14, color: secondary),
                          Text(
                            obsFormatBytes(bytes),
                            style: AppTextRole.numeric.of(context),
                          ),
                        ],
                      ),
                    ),
                ],
              ),
            ],
          ),
        ),
        _TrafficRing(percent: point.downPercent),
      ],
    );
  }
}

class _SummarySplit extends StatelessWidget {
  const _SummarySplit({required this.point});

  final TrafficPoint point;

  @override
  Widget build(BuildContext context) {
    final colors = DashboardColors.of(context);
    return Row(
      spacing: 10,
      children: [
        for (final (label, bytes, color) in [
          (context.l10n.speedDownload, point.down, context.colorScheme.primary),
          (context.l10n.speedUpload, point.up, colors.series2),
        ])
          Expanded(
            child: CommonCard(
              inert: true,
              padding: const EdgeInsets.fromLTRB(14, 12, 14, 14),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                spacing: 4,
                children: [
                  Row(
                    spacing: 6,
                    children: [
                      DecoratedBox(
                        decoration: ShapeDecoration(
                          color: color,
                          shape: const CircleBorder(),
                        ),
                        child: const SizedBox.square(dimension: 8),
                      ),
                      Flexible(
                        child: Text(
                          label,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: AppTextRole.caption.of(context),
                        ),
                      ),
                    ],
                  ),
                  Text(
                    obsFormatBytes(bytes),
                    maxLines: 1,
                    style: AppTextRole.metricSmall.of(context),
                  ),
                ],
              ),
            ),
          ),
      ],
    );
  }
}

(String, String) _splitTraffic(String text) {
  final at = text.lastIndexOf(' ');
  return at < 0 ? (text, '') : (text.substring(0, at), text.substring(at + 1));
}
