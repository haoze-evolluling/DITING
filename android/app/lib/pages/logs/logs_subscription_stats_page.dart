import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/error_presenter.dart';
import 'package:diting_android/pages/logs/logs_overview_card.dart';
import 'package:diting_android/pages/logs/logs_shared.dart';
import 'package:diting_android/state/log_dashboard_providers.dart';
import 'package:diting_android/state/log_providers.dart';
import 'package:diting_android/widgets/icon_badge.dart';
import 'package:diting_android/widgets/leading_slot.dart';
import 'package:diting_android/widgets/page_loading.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/section_slivers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

class LogsSubscriptionStatsPage extends ConsumerStatefulWidget {
  const LogsSubscriptionStatsPage({super.key});

  @override
  ConsumerState<LogsSubscriptionStatsPage> createState() =>
      _LogsSubscriptionStatsPageState();
}

class _LogsSubscriptionStatsPageState
    extends ConsumerState<LogsSubscriptionStatsPage>
    with
        PageVisibilityMixin<LogsSubscriptionStatsPage>,
        LogScopeVisibilityMixin<LogsSubscriptionStatsPage> {
  @override
  List<LogDataScope> get logScopes => const [LogDataScope.subscriptionStats];

  @override
  void onPageVisibilityChanged(bool visible) => syncLogScopes(visible);

  @override
  void dispose() {
    detachLogScopes();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final asyncStats = ref.watch(subscriptionInterceptionProvider);
    final range = ref.watch(subscriptionStatsRangeProvider);
    return CommonScaffold(
      title: context.l10n.logsSubStatsTitle,
      actions: const [LogRefreshButton()],
      body: SliverPageBody(
        slivers: [
          SliverToBoxAdapter(
            child: generateSection(
              title: context.l10n.logsTimeRange,
              items: [
                LogStatsRangeSelector<SubscriptionStatsRange>(
                  values: SubscriptionStatsRange.values,
                  labelOf: (option) => option.label(context.l10n),
                  value: range,
                  onChanged: (value) => ref
                      .read(subscriptionStatsRangeProvider.notifier)
                      .select(value),
                ),
              ],
            ),
          ),
          ..._statsSlivers(context, asyncStats),
        ],
      ),
    );
  }

  List<Widget> _statsSlivers(
    BuildContext context,
    AsyncValue<SubscriptionInterceptionSnapshot> asyncStats,
  ) {
    if (!asyncStats.hasValue) {
      if (asyncStats.hasError) {
        return lazySectionSlivers(
          title: context.l10n.logsOverview,
          itemCount: 1,
          itemBuilder: (context, _) => ListItem(
            leading: const Icon(TablerIcons.alert_circle),
            title: Text(context.l10n.logsSubStatsLoadFailed),
            subtitle: Text(
              presentAppError(
                asyncStats.error!,
                domain: 'DB',
                source: 'log_stats',
              ),
            ),
          ),
        );
      }
      return [
        SliverToBoxAdapter(
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: 32),
            child: PageLoading(label: context.l10n.logsLoadingStats),
          ),
        ),
      ];
    }
    final snapshot = asyncStats.requireValue;
    final l10n = context.l10n;
    final colorScheme = context.colorScheme;

    if (snapshot.missingColumn) {
      return lazySectionSlivers(
        title: l10n.logsBlockingSubs,
        itemCount: 1,
        itemBuilder: (context, _) => ListItem(
          leading: Icon(TablerIcons.alert_triangle, color: colorScheme.warning),
          title: Text(l10n.logsMissingSubColumn),
        ),
      );
    }

    final blocked = snapshot.items.fold(0, (sum, item) => sum + item.hits);
    final hasData = snapshot.totalRequests > 0;
    final passed = snapshot.totalRequests - blocked;

    return [
      SliverToBoxAdapter(
        child: generateSection(
          title: l10n.logsOverview,
          items: [
            LogsOverviewCard(
              tiles: [
                LogsOverviewTile(
                  label: l10n.logsAllRecordedRequests,
                  value: countOf(snapshot.totalRequests),
                  glyph: TablerIcons.clock,
                  color: colorScheme.primary,
                ),
                LogsOverviewTile(
                  label: l10n.logsBlockedRequests,
                  value: countOf(blocked),
                  glyph: TablerIcons.ban,
                  color: hasData && blocked > 0
                      ? colorScheme.error
                      : colorScheme.onSurfaceVariant,
                ),
              ],
              ratio: hasData
                  ? LogsRatioBar(
                      label: l10n.trafficStructureBlockRate,
                      value: percentOf(blocked / snapshot.totalRequests),
                      segments: [
                        (value: blocked, color: colorScheme.error),
                        (
                          value: passed < 0 ? 0 : passed,
                          color: colorScheme.onSurfaceVariant.withValues(
                            alpha: 0.35,
                          ),
                        ),
                      ],
                    )
                  : null,
            ),
          ],
        ),
      ),
      if (snapshot.items.isEmpty)
        SliverToBoxAdapter(
          child: generateSection(
            title: l10n.logsBlockingSubs,
            items: [
              LogsSectionEmpty(
                glyph: TablerIcons.list_details,
                title: l10n.logsNoBlockingSubs,
                description: l10n.logsNoBlockingSubsBody,
              ),
            ],
          ),
        )
      else
        ...lazySectionSlivers(
          title: l10n.logsBlockingSubs,
          itemCount: snapshot.items.length,
          itemBuilder: (context, index) {
            final item = snapshot.items[index];
            final dimmed = item.deleted || !item.enabled;
            return ListItem(
              leading: LeadingSlot(
                child: IconBadge(
                  glyph: item.deleted
                      ? TablerIcons.alert_triangle
                      : TablerIcons.list_details,
                  color: SurfaceLevel.block.colorOf(colorScheme),
                  foregroundColor: item.deleted
                      ? colorScheme.onSurfaceVariant
                      : (item.enabled ? colorScheme.primary : null),
                  shape: AppShape.standard,
                  size: 34,
                  glyphSize: 17,
                ),
              ),
              title: Text(item.name),
              subtitle: Text(
                l10n.logsSubStatsRow(item.statusLabel, countOf(item.hits)),
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
              trailing: Text(
                percentOf(item.rate),
                style: AppTextRole.bodyStrong
                    .of(context)
                    .toTabular
                    .copyWith(
                      color: dimmed
                          ? colorScheme.onSurfaceVariant
                          : colorScheme.primary,
                    ),
              ),
            );
          },
        ),
    ];
  }
}
