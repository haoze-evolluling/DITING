part of 'traffic_page.dart';

class _TrafficAllPage extends ConsumerStatefulWidget {
  const _TrafficAllPage();

  @override
  ConsumerState<_TrafficAllPage> createState() => _TrafficAllPageState();
}

class _TrafficAllPageState extends ConsumerState<_TrafficAllPage>
    with
        PageVisibilityMixin<_TrafficAllPage>,
        LogScopeVisibilityMixin<_TrafficAllPage> {
  @override
  List<LogDataScope> get logScopes => const [LogDataScope.trafficView];

  @override
  void onPageVisibilityChanged(bool visible) => syncLogScopes(visible);

  @override
  void dispose() {
    detachLogScopes();
    super.dispose();
  }

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) ref.read(trafficSearchProvider.notifier).setQuery('');
    });
  }

  @override
  Widget build(BuildContext context) {
    final async = ref.watch(trafficViewDataProvider);
    final data = async.value;
    final l10n = context.l10n;
    final search = ref.watch(trafficSearchProvider);
    final sort = ref.watch(trafficSortProvider);
    final hideSystemApps = ref.watch(trafficHideSystemAppsProvider);
    final rows = data == null
        ? const <AppTrafficDaily>[]
        : _ranked(
            data.ranking.rows,
            sort,
            search,
            hideSystemApps: hideSystemApps,
          );
    final total = data?.ranking.totalBytes ?? 0;
    final hiddenCount = data == null || !hideSystemApps
        ? 0
        : data.ranking.rows
              .where((row) => isKnownSystemPackagePrefix(row.packageName))
              .length;
    return CommonScaffold(
      title: l10n.trafficAllApps,
      searchState: AppBarSearchState(
        onSearch: (query) =>
            ref.read(trafficSearchProvider.notifier).setQuery(query.trim()),
      ),
      menuItems: [
        CommonPopupMenuItem(
          label: l10n.trafficHideSystemApps,
          checked: hideSystemApps,
          onPressed: () => ref
              .read(trafficHideSystemAppsProvider.notifier)
              .setValue(!hideSystemApps),
        ),
      ],
      body: data == null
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
                    padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
                    child: ChipRow(
                      children: [
                        for (final option in _sortOptions(l10n))
                          FilterPill(
                            label: option.label,
                            selected: option.sort == sort,
                            onPressed: () => ref
                                .read(trafficSortProvider.notifier)
                                .select(option.sort),
                          ),
                      ],
                    ),
                  ),
                ),
                if (rows.isEmpty)
                  SliverToBoxAdapter(
                    child: Padding(
                      padding: const EdgeInsets.fromLTRB(16, 24, 16, 0),
                      child: NullStatus(
                        label: search.isEmpty && hiddenCount == 0
                            ? l10n.trafficNoData
                            : l10n.trafficNoMatchingApps,
                        description: search.isNotEmpty
                            ? l10n.trafficSearchEmpty(search)
                            : hiddenCount > 0
                            ? l10n.trafficHiddenCount(hiddenCount)
                            : l10n.trafficNoRecordsPeriod(
                                _rangeTitle(context, data.range),
                              ),
                        illustration: NullStatusIllustration.data,
                      ),
                    ),
                  )
                else
                  ...appListSlivers(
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
