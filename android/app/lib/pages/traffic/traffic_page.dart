library;

import 'dart:async';
import 'dart:math' as math;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/db/app_traffic_repository.dart';
import 'package:diting_android/data/errors/error_presenter.dart';
import 'package:diting_android/pages/observability/observability_common.dart';
import 'package:diting_android/state/log_providers.dart';
import 'package:diting_android/state/traffic_providers.dart';
import 'package:diting_android/state/traffic_view_providers.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_icon_avatar.dart';
import 'package:diting_android/widgets/app_list_view.dart';
import 'package:diting_android/widgets/chip_row.dart';
import 'package:diting_android/widgets/dashboard/dashboard_format.dart';
import 'package:diting_android/widgets/dashboard/dashboard_style.dart';
import 'package:diting_android/widgets/page_loading.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:intl/intl.dart' show DateFormat;
import 'package:material_ui/material_ui.dart';

part 'traffic_all_page.dart';
part 'traffic_bars.dart';
part 'traffic_filters.dart';
part 'traffic_rows.dart';
part 'traffic_summary.dart';
part 'traffic_total_page.dart';

class TrafficPage extends ConsumerStatefulWidget {
  const TrafficPage({super.key});

  @override
  ConsumerState<TrafficPage> createState() => _TrafficPageState();
}

class _TrafficPageState extends ConsumerState<TrafficPage>
    with
        PageVisibilityMixin<TrafficPage>,
        LogScopeVisibilityMixin<TrafficPage> {
  static const _refreshInterval = Duration(seconds: 30);

  Timer? _refresh;
  Timer? _dayWatch;
  String _dayKey = AppTrafficRepository.todayKey();

  @override
  void initState() {
    super.initState();
    unawaited(initializeDateFormatting());
  }

  @override
  List<LogDataScope> get logScopes => const [
    LogDataScope.trafficView,
    LogDataScope.trafficSnapshot,
  ];

  @override
  void onPageVisibilityChanged(bool visible) {
    syncLogScopes(visible);
    _refresh?.cancel();
    _dayWatch?.cancel();
    _refresh = null;
    _dayWatch = null;
    if (!visible) return;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _bump();
    });
    _refresh = Timer.periodic(_refreshInterval, (_) => _bump());
    _dayWatch = Timer.periodic(const Duration(minutes: 1), (_) => _checkDay());
  }

  void _bump() => ref.read(dnsLogRevisionProvider.notifier).bump();

  void _checkDay() {
    final key = AppTrafficRepository.todayKey();
    if (key == _dayKey) return;
    _dayKey = key;
    ref.invalidate(trafficRangeProvider);
    _bump();
  }

  @override
  void dispose() {
    detachLogScopes();
    _refresh?.cancel();
    _dayWatch?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final async = ref.watch(trafficViewDataProvider);
    final data = async.value;
    return CommonScaffold(
      titleWidget: PressRegion(
        onTap: () => BaseNavigator.push(context, const _TrafficTotalPage()),
        shape: AppShape.all(8),
        overlay: PressRegion.focusOverlay,
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 8),
          child: Text(
            context.l10n.trafficTitle,
            style: AppTextRole.cardTitle.of(context),
          ),
        ),
      ),
      body: data == null
          ? async.hasError
                ? ObsFailure(
                    label: context.l10n.trafficLoadFailed,
                    description: presentAppError(
                      async.error!,
                      domain: 'DB',
                      source: 'traffic',
                    ),
                    onRetry: _bump,
                  )
                : PageLoading(label: context.l10n.trafficLoading)
          : _body(context, data),
    );
  }

  Widget _body(BuildContext context, TrafficViewData data) {
    final l10n = context.l10n;
    final state = ref.watch(trafficViewProvider);
    final hideSystemApps = ref.watch(trafficHideSystemAppsProvider);
    final ranked = _ranked(
      data.ranking.rows,
      TrafficSort.total,
      '',
      hideSystemApps: hideSystemApps,
    );
    final top = ranked.take(5).toList();
    final total = data.ranking.totalBytes;
    final allCount = data.ranking.rows.length;
    final hiddenCount = hideSystemApps
        ? data.ranking.rows
              .where((row) => isKnownSystemPackagePrefix(row.packageName))
              .length
        : 0;

    return AppListScrollView(
      slivers: [
        SliverToBoxAdapter(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
            child: SegmentedControl<TrafficPeriod>(
              segments: [
                for (final period in TrafficPeriod.values)
                  (period, period.label(l10n)),
              ],
              value: state.period,
              onChanged: ref.read(trafficViewProvider.notifier).selectPeriod,
            ),
          ),
        ),
        SliverToBoxAdapter(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
            child: RepaintBoundary(
              child: _TrafficSummaryCard(
                data: data,
                onOlder: ref.read(trafficViewProvider.notifier).showOlder,
                onNewer: state.offset == 0
                    ? null
                    : ref.read(trafficViewProvider.notifier).showNewer,
                onSelect: ref.read(trafficViewProvider.notifier).selectBar,
              ),
            ),
          ),
        ),
        if (top.isEmpty)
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
                        _rangeTitle(context, data.range),
                      ),
                illustration: NullStatusIllustration.data,
              ),
            ),
          )
        else
          ...appListSlivers(
            title: l10n.trafficAppsSection,
            itemCount: top.length + 1,
            itemBuilder: (context, index) => index == top.length
                ? _AllAppsRow(
                    count: allCount,
                    onTap: () =>
                        BaseNavigator.push(context, const _TrafficAllPage()),
                  )
                : _AppTrafficRow(
                    row: top[index],
                    total: total,
                    onTap: () => showSheet<void>(
                      context: context,
                      builder: (_) =>
                          _AppTrafficDetailSheet(row: top[index], total: total),
                    ),
                  ),
          ),
        const SliverToBoxAdapter(child: SizedBox(height: 24)),
      ],
    );
  }
}
