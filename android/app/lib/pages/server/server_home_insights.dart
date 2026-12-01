import 'package:diting_android/data/server/server_runtime_models.dart';
import 'package:diting_android/pages/server/server_common.dart';
import 'package:diting_android/pages/server/server_home_parts.dart';
import 'package:diting_android/widgets/note_card.dart';
import 'package:diting_android/widgets/status_pill.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:material_ui/material_ui.dart';

class ServerCacheOverview extends StatelessWidget {
  const ServerCacheOverview({super.key, required this.stats});

  final ServerStats stats;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    final l10n = context.l10n;
    return ServerSectionCard(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: 14,
        children: [
          ServerCardHeader(
            glyph: TablerIcons.database,
            title: l10n.serverCacheEfficiency,
            trailing: [
              StatusPill(
                label: serverPercent(stats.cacheHitRate),
                color: scheme.primary,
                alpha: 0.08,
                foregroundColor: scheme.primary,
                tabular: true,
              ),
            ],
          ),
          if (stats.queries == 0)
            ServerEmptyPanel(
              glyph: TablerIcons.database,
              title: l10n.serverNoStatistics,
              body: l10n.serverLogEmptyBody,
            )
          else ...[
            Row(
              crossAxisAlignment: CrossAxisAlignment.end,
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    spacing: 4,
                    children: [
                      Text(
                        serverPercent(stats.cacheHitRate),
                        style: AppTextRole.metricSmall
                            .of(context)
                            .toTabular
                            .copyWith(color: scheme.primary),
                      ),
                      Text(
                        l10n.serverCacheHit,
                        style: AppTextRole.caption
                            .of(context)
                            .copyWith(color: scheme.onSurfaceVariant),
                      ),
                    ],
                  ),
                ),
                Text(
                  '${serverCount(stats.cached)} / ${serverCount(stats.queries)}',
                  style: AppTextRole.badge
                      .of(context)
                      .toTabular
                      .copyWith(color: scheme.onSurfaceVariant),
                ),
              ],
            ),
            ProgressLine(
              value: stats.cacheHitRate,
              minHeight: 9,
              color: scheme.primary,
            ),
            Row(
              spacing: 14,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Expanded(
                  child: ServerMiniMetric(
                    label: l10n.serverLogCached,
                    value: serverCount(stats.cached),
                    color: scheme.primary,
                  ),
                ),
                Expanded(
                  child: ServerMiniMetric(
                    label: l10n.serverCacheForwarded,
                    value: serverCount(stats.forwarded),
                  ),
                ),
                Expanded(
                  child: ServerMiniMetric(
                    label: l10n.serverCacheErrors,
                    value: serverCount(stats.errors),
                    color: stats.errors > 0 ? scheme.error : null,
                  ),
                ),
              ],
            ),
          ],
        ],
      ),
    );
  }
}
