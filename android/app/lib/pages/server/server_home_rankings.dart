import 'dart:math' as math;

import 'package:diting_android/data/server/server_runtime_models.dart';
import 'package:diting_android/pages/server/server_common.dart';
import 'package:diting_android/pages/server/server_home_parts.dart';
import 'package:diting_android/pages/server/server_home_style.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:material_ui/material_ui.dart';

class ServerTopDomainsOverview extends StatelessWidget {
  const ServerTopDomainsOverview({super.key, required this.stats});

  final ServerStats stats;

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    return _RankingCard(
      glyph: TablerIcons.target,
      title: l10n.serverTopDomainsTitle,
      items: stats.topDomains.take(5).toList(),
      emptyText: l10n.serverNoRanking,
    );
  }
}

class ServerTopClientsOverview extends StatelessWidget {
  const ServerTopClientsOverview({super.key, required this.stats});

  final ServerStats stats;

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    return _RankingCard(
      glyph: TablerIcons.devices,
      title: l10n.serverTopClientsTitle,
      items: stats.topClients.take(5).toList(),
      emptyText: l10n.serverNoRanking,
    );
  }
}

class _RankingCard extends StatelessWidget {
  const _RankingCard({
    required this.glyph,
    required this.title,
    required this.items,
    required this.emptyText,
  });

  final IconData glyph;
  final String title;
  final List<ServerNameCount> items;
  final String emptyText;

  @override
  Widget build(BuildContext context) {
    final maxCount = items.isEmpty
        ? 1
        : items.map((item) => item.count).reduce(math.max);
    return ServerSectionCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 14,
        children: [
          ServerCardHeader(glyph: glyph, title: title),
          if (items.isEmpty)
            ServerEmptyPanel(
              glyph: glyph,
              title: emptyText,
              body: context.l10n.serverLast24Hours,
            )
          else
            for (final (index, item) in items.indexed)
              _RankingRow(rank: index + 1, item: item, maxCount: maxCount),
        ],
      ),
    );
  }
}

class _RankingRow extends StatelessWidget {
  const _RankingRow({
    required this.rank,
    required this.item,
    required this.maxCount,
  });

  final int rank;
  final ServerNameCount item;
  final int maxCount;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    final progress = maxCount == 0
        ? 0.0
        : (item.count / maxCount).clamp(0.0, 1.0);
    final accent = ServerHomeColors.accent(context);
    final highlighted = rank == 1;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      spacing: 12,
      children: [
        Container(
          width: 22,
          height: 22,
          alignment: Alignment.center,
          decoration: ShapeDecoration(
            color: highlighted
                ? ServerHomeColors.accentWash(context)
                : ServerHomeColors.track(context),
            shape: AppShape.standard,
          ),
          child: Text(
            '$rank',
            style: AppTextRole.badge
                .of(context)
                .toTabular
                .copyWith(
                  color: highlighted ? accent : scheme.onSurfaceVariant,
                ),
          ),
        ),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            spacing: 7,
            children: [
              Row(
                spacing: 10,
                children: [
                  Expanded(
                    child: Text(
                      item.name,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style:
                          (rank == 1
                                  ? AppTextRole.bodyStrong
                                  : AppTextRole.supportingText)
                              .of(context),
                    ),
                  ),
                  Text(
                    serverCount(item.count),
                    style: AppTextRole.badge
                        .of(context)
                        .toTabular
                        .copyWith(color: scheme.onSurfaceVariant),
                  ),
                ],
              ),
              ClipRRect(
                borderRadius: AppRadius.standard,
                child: Container(
                  height: 4,
                  color: ServerHomeColors.track(context),
                  alignment: AlignmentDirectional.centerStart,
                  child: FractionallySizedBox(
                    widthFactor: progress,
                    heightFactor: 1,
                    child: ColoredBox(
                      color: highlighted
                          ? ServerHomeColors.accentStrong(context)
                          : ServerHomeColors.accentMuted(context),
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
