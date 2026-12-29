part of 'traffic_page.dart';

class _TrafficTotalPage extends ConsumerStatefulWidget {
  const _TrafficTotalPage();

  @override
  ConsumerState<_TrafficTotalPage> createState() => _TrafficTotalPageState();
}

class _TrafficTotalPageState extends ConsumerState<_TrafficTotalPage>
    with
        PageVisibilityMixin<_TrafficTotalPage>,
        LogScopeVisibilityMixin<_TrafficTotalPage> {
  @override
  List<LogDataScope> get logScopes => const [LogDataScope.trafficSnapshot];

  @override
  void onPageVisibilityChanged(bool visible) => syncLogScopes(visible);

  @override
  void dispose() {
    detachLogScopes();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final async = ref.watch(trafficSnapshotOfProvider(TrafficWindow.all));
    final snapshot = async.value;
    final l10n = context.l10n;
    final hideSystemApps = ref.watch(trafficHideSystemAppsProvider);
    final rows = snapshot == null
        ? const <AppTrafficDaily>[]
        : _ranked(
            snapshot.rows,
            TrafficSort.total,
            '',
            hideSystemApps: hideSystemApps,
          );
    final total = snapshot?.totalBytes ?? 0;
    final hiddenCount = snapshot == null || !hideSystemApps
        ? 0
        : snapshot.rows
              .where((row) => isKnownSystemPackagePrefix(row.packageName))
              .length;

    return CommonScaffold(
      title: l10n.trafficTotalStatisticsTitle,
      menuItems: [
        CommonPopupMenuItem(
          label: l10n.trafficHideSystemApps,
          checked: hideSystemApps,
          onPressed: () => ref
              .read(trafficHideSystemAppsProvider.notifier)
              .setValue(!hideSystemApps),
        ),
      ],
      body: snapshot == null
          ? async.hasError
                ? ObsFailure(
                    label: l10n.trafficLoadFailed,
                    description: presentAppError(
                      async.error!,
                      domain: 'DB',
                      source: 'traffic',
                    ),
                    onRetry: () =>
                        ref.read(dnsLogRevisionProvider.notifier).bump(),
                  )
                : PageLoading(label: l10n.trafficLoading)
          : AppListScrollView(
              slivers: [
                SliverToBoxAdapter(
                  child: Padding(
                    padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
                    child: CommonCard(
                      inert: true,
                      padding: const EdgeInsets.fromLTRB(20, 18, 20, 16),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        spacing: 14,
                        children: [
                          Row(
                            children: [
                              Expanded(
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(
                                      l10n.trafficAllHistory,
                                      style: AppTextRole.cardTitle.of(context),
                                    ),
                                    Text(
                                      l10n.trafficRangeAllHistory,
                                      style: AppTextRole.caption.of(context),
                                    ),
                                  ],
                                ),
                              ),
                              Text(
                                l10n.trafficAppCountValue(snapshot.rows.length),
                                style: AppTextRole.caption.of(context),
                              ),
                            ],
                          ),
                          _SummaryFigures(
                            point: TrafficPoint(
                              date: '',
                              up: snapshot.txBytes,
                              down: snapshot.rxBytes,
                            ),
                          ),
                          _SummarySplit(
                            point: TrafficPoint(
                              date: '',
                              up: snapshot.txBytes,
                              down: snapshot.rxBytes,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
                if (rows.isEmpty)
                  SliverToBoxAdapter(
                    child: Padding(
                      padding: const EdgeInsets.fromLTRB(16, 24, 16, 0),
                      child: NullStatus(
                        label: hiddenCount > 0
                            ? l10n.trafficNoMatchingApps
                            : l10n.trafficNoData,
                        description: hiddenCount > 0
                            ? l10n.trafficHiddenCount(hiddenCount)
                            : l10n.trafficNoRecordsPeriod(
                                l10n.trafficAllHistory,
                              ),
                        illustration: NullStatusIllustration.data,
                      ),
                    ),
                  )
                else
                  ...appListSlivers(
                    title: l10n.trafficAppsSection,
                    itemCount: rows.length,
                    itemBuilder: (context, index) => _AppTrafficRow(
                      row: rows[index],
                      total: total,
                      onTap: () => showSheet<void>(
                        context: context,
                        builder: (_) => _AppTrafficDetailSheet(
                          row: rows[index],
                          total: total,
                        ),
                      ),
                    ),
                    footer: SectionNote(
                      text: l10n.trafficTotalApps(
                        rows.length,
                        obsFormatBytes(total),
                      ),
                      tone: SectionNoteTone.neutral,
                      glyph: TablerIcons.info_circle,
                    ),
                  ),
                const SliverToBoxAdapter(child: SizedBox(height: 24)),
              ],
            ),
    );
  }
}
