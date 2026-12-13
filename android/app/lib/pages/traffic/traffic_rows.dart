part of 'traffic_page.dart';

List<AppTrafficDaily> _ranked(
  List<AppTrafficDaily> rows,
  TrafficSort sort,
  String search, {
  bool hideSystemApps = false,
}) {
  final query = search.toLowerCase();
  final filtered = <AppTrafficDaily>[
    for (final row in rows)
      if (!(hideSystemApps && isKnownSystemPackagePrefix(row.packageName)) &&
          (query.isEmpty ||
              row.appName.toLowerCase().contains(query) ||
              row.packageName.toLowerCase().contains(query)))
        row,
  ];
  filtered.sort((a, b) {
    final result = switch (sort) {
      TrafficSort.total => a.totalBytes.compareTo(b.totalBytes),
      TrafficSort.download => a.rxBytes.compareTo(b.rxBytes),
      TrafficSort.upload => a.txBytes.compareTo(b.txBytes),
    };
    return -result;
  });
  return filtered;
}

class _AppTrafficRow extends StatelessWidget {
  const _AppTrafficRow({
    required this.row,
    required this.total,
    required this.onTap,
  });

  final AppTrafficDaily row;
  final int total;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return ListItem(
      leading: AppIconAvatar(packageName: row.packageName),
      title: Row(
        spacing: 12,
        children: [
          Expanded(
            child: Text(
              row.appName.isEmpty ? row.packageName : row.appName,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
            ),
          ),
          Text(
            obsFormatBytes(row.totalBytes),
            maxLines: 1,
            style: AppTextRole.rowTitle.of(context).toTabular,
          ),
        ],
      ),
      subtitle: Padding(
        padding: const EdgeInsets.only(top: 7),
        child: _ShareBar(share: total <= 0 ? 0 : row.totalBytes / total),
      ),
      onTap: onTap,
    );
  }
}

class _AllAppsRow extends StatelessWidget {
  const _AllAppsRow({required this.count, required this.onTap});

  final int count;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return ListItem(
      title: Text(context.l10n.trafficAllApps),
      trailing: Row(
        mainAxisSize: MainAxisSize.min,
        spacing: 8,
        children: [
          Text('$count', style: AppTextRole.numeric.of(context)),
          Icon(
            TablerIcons.chevron_right,
            size: 18,
            color: context.colorScheme.onSurfaceVariant,
          ),
        ],
      ),
      onTap: onTap,
    );
  }
}

class _ShareBar extends StatelessWidget {
  const _ShareBar({required this.share});

  final double share;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    return ClipRSuperellipse(
      borderRadius: AppRadius.full,
      child: SizedBox(
        height: 4,
        child: Stack(
          children: [
            Positioned.fill(
              child: ColoredBox(
                color: colorScheme.onSurface.withValues(alpha: 0.08),
              ),
            ),
            Positioned.fill(
              child: FractionallySizedBox(
                alignment: AlignmentDirectional.centerStart,
                widthFactor: share.clamp(0.0, 1.0),
                child: ColoredBox(color: colorScheme.primary),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _AppTrafficDetailSheet extends StatelessWidget {
  const _AppTrafficDetailSheet({required this.row, required this.total});

  final AppTrafficDaily row;
  final int total;

  @override
  Widget build(BuildContext context) {
    final colorScheme = context.colorScheme;
    final share = row.shareOf(total);

    return CommonScaffold(
      title: row.appName.isEmpty ? row.packageName : row.appName,
      body: ListView(
        padding: EdgeInsets.only(top: context.contentTopPadding, bottom: 24),
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
            child: CommonCard(
              padding: const EdgeInsets.symmetric(vertical: 6),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  KeyValueRow(
                    label: context.l10n.trafficPackageName,
                    value: row.packageName,
                    tabular: true,
                  ),
                  if (row.appName.isNotEmpty)
                    KeyValueRow(
                      label: context.l10n.trafficAppName,
                      value: row.appName,
                    ),
                  KeyValueRow(
                    label: context.l10n.trafficDown,
                    value: obsFormatBytes(row.rxBytes),
                    tabular: true,
                  ),
                  KeyValueRow(
                    label: context.l10n.trafficUp,
                    value: obsFormatBytes(row.txBytes),
                    tabular: true,
                  ),
                  KeyValueRow(
                    label: context.l10n.trafficTotal,
                    value: obsFormatBytes(row.totalBytes),
                    tabular: true,
                  ),
                  KeyValueRow(
                    label: context.l10n.trafficShare,
                    value: '${(share * 100).toStringAsFixed(1)} %',
                    tabular: true,
                  ),
                  KeyValueRow(
                    label: context.l10n.trafficStartDate,
                    value: row.date.isEmpty ? '—' : row.date,
                    tabular: true,
                  ),
                  if (row.updatedAt > 0)
                    KeyValueRow(
                      label: context.l10n.trafficLastUpdate,
                      value: _updatedAtLabel(row.updatedAt),
                      tabular: true,
                    ),
                ],
              ),
            ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 0),
            child: _ShareBar(share: share),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
            child: Text(
              context.l10n.trafficShareOfRange(
                '${(share * 100).toStringAsFixed(1)} %',
              ),
              style: AppTextRole.supportingText
                  .of(context)
                  .copyWith(color: colorScheme.onSurfaceVariant),
            ),
          ),
        ],
      ),
    );
  }

  static String _updatedAtLabel(int millis) {
    final time = DateTime.fromMillisecondsSinceEpoch(millis);
    String two(int value) => value.toString().padLeft(2, '0');
    return '${time.year}-${two(time.month)}-${two(time.day)} '
        '${two(time.hour)}:${two(time.minute)}';
  }
}
