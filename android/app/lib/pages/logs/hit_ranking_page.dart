library;

import 'package:diting_android/pages/logs/logs_overview_card.dart';
import 'package:diting_android/pages/logs/logs_shared.dart';
import 'package:diting_android/state/hit_ranking_providers.dart';
import 'package:diting_android/state/log_dashboard_providers.dart';
import 'package:diting_android/state/log_providers.dart';
import 'package:diting_android/widgets/section_slivers.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/errors/error_presenter.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

class HitRankingPage extends ConsumerStatefulWidget {
  const HitRankingPage({super.key});

  @override
  ConsumerState<HitRankingPage> createState() => _HitRankingPageState();
}

class _HitRankingPageState extends ConsumerState<HitRankingPage>
    with
        PageVisibilityMixin<HitRankingPage>,
        LogScopeVisibilityMixin<HitRankingPage> {
  @override
  List<LogDataScope> get logScopes => const [LogDataScope.hitRanking];

  @override
  void onPageVisibilityChanged(bool visible) => syncLogScopes(visible);

  @override
  void dispose() {
    detachLogScopes();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final asyncSnapshot = ref.watch(hitRankingProvider);
    final range = ref.watch(hitRankingRangeProvider);
    return CommonScaffold(
      title: context.l10n.hitRankingTitle,
      actions: const [LogRefreshButton()],
      body: SliverPageBody(
        slivers: [
          SliverToBoxAdapter(
            child: generateSection(
              title: context.l10n.logsTimeRange,
              items: [
                LogStatsRangeSelector<LogStatsRange>(
                  values: LogStatsRange.values,
                  labelOf: (option) => option.label(context.l10n),
                  value: range,
                  onChanged: (value) =>
                      ref.read(hitRankingRangeProvider.notifier).select(value),
                ),
              ],
            ),
          ),
          ..._sections(context, asyncSnapshot),
        ],
      ),
    );
  }

  List<Widget> _sections(
    BuildContext context,
    AsyncValue<HitRankingSnapshot> asyncSnapshot,
  ) {
    if (!asyncSnapshot.hasValue) {
      if (asyncSnapshot.hasError) {
        return [
          SliverToBoxAdapter(
            child: generateSection(
              title: context.l10n.hitRankingTitle,
              items: [
                ListItem(
                  leading: const Icon(TablerIcons.alert_circle),
                  title: Text(context.l10n.hitRankingLoadFailed),
                  subtitle: Text(
                    presentAppError(
                      asyncSnapshot.error!,
                      domain: 'DB',
                      source: 'log_stats',
                    ),
                  ),
                ),
              ],
            ),
          ),
        ];
      }
      return [
        SliverToBoxAdapter(
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: 32),
            child: Center(child: Text(context.l10n.logsLoadingStats)),
          ),
        ),
      ];
    }

    final snapshot = asyncSnapshot.requireValue;
    final l10n = context.l10n;
    if (snapshot.isEmpty) {
      return [
        SliverToBoxAdapter(
          child: generateSection(
            title: l10n.hitRankingTitle,
            items: [
              LogsSectionEmpty(
                glyph: TablerIcons.ban,
                title: l10n.hitRankingEmpty,
                description: l10n.hitRankingEmptyBody,
              ),
            ],
          ),
        ),
      ];
    }

    return [
      SliverToBoxAdapter(
        child: generateSection(
          title: l10n.hitRankingDomains,
          items: [
            for (final row in snapshot.domains)
              ListItem(
                leading: const Icon(TablerIcons.ban),
                title: Text(
                  row.label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                ),
                trailing: Text(
                  countOf(row.count),
                  style: AppTextRole.bodyStrong.of(context).toTabular,
                ),
                onTap: () => context.push(
                  '/hub/rules/test?domain=${Uri.encodeComponent(row.label)}',
                ),
              ),
          ],
        ),
      ),
      SliverToBoxAdapter(
        child: generateSection(
          title: l10n.hitRankingReasons,
          items: [
            for (final row in snapshot.reasons)
              ListItem(
                leading: const Icon(TablerIcons.list_details),
                title: Text(
                  row.label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                ),
                trailing: Text(
                  countOf(row.count),
                  style: AppTextRole.bodyStrong.of(context).toTabular,
                ),
              ),
          ],
        ),
      ),
    ];
  }
}
