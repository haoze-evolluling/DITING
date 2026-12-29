library;

import 'dart:async';

import 'package:diting_android/data/db/dns_query_repository.dart';
import 'package:diting_android/data/db/http_request_repository.dart';
import 'package:diting_android/pages/observability/domain_detail_parts.dart';
import 'package:diting_android/pages/observability/observability_common.dart';
import 'package:diting_android/routes/observability_routes.dart';
import 'package:diting_android/state/installed_apps_providers.dart';
import 'package:diting_android/state/log_providers.dart';
import 'package:diting_android/state/observability_providers.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/app_error.dart';
import 'package:diting_android/widgets/app_icon_avatar.dart';
import 'package:diting_android/widgets/page_loading.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

part 'requests_apps.dart';
part 'requests_detail.dart';
part 'requests_rows.dart';

class RequestsPage extends ConsumerWidget {
  const RequestsPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return RequestFeedView(
      title: context.l10n.obsRequestsTitle,
      queryProvider: requestFeedQueryProvider,
      watchFeed: (ref) => ref.watch(requestFeedProvider),
      loadMore: (ref) => ref.read(requestFeedProvider.notifier).loadMore(),
      leadingMenuItems: [
        CommonPopupMenuItem(
          label: context.l10n.obsByApp,
          glyph: TablerIcons.list,
          onPressed: () => context.push(ObservabilityPaths.requestApps),
        ),
        CommonPopupMenuItem(
          label: context.l10n.obsExportLogs,
          glyph: TablerIcons.file_export,
          onPressed: () => context.push(ObservabilityPaths.requestExport),
        ),
      ],
    );
  }
}

class RequestFeedView extends ConsumerStatefulWidget {
  const RequestFeedView({
    super.key,
    required this.title,
    required this.queryProvider,
    required this.watchFeed,
    required this.loadMore,
    this.packageName,
    this.leadingMenuItems = const [],
  });

  final String title;
  final NotifierProvider<RequestFeedNotifier, RequestFeedQuery> queryProvider;

  final AsyncValue<RequestFeed> Function(WidgetRef ref) watchFeed;
  final void Function(WidgetRef ref) loadMore;

  final String? packageName;
  final List<CommonPopupMenuItem> leadingMenuItems;

  @override
  ConsumerState<RequestFeedView> createState() => _RequestFeedViewState();
}

class _RequestFeedViewState extends ConsumerState<RequestFeedView>
    with
        PageVisibilityMixin<RequestFeedView>,
        LogScopeVisibilityMixin<RequestFeedView> {
  static const _searchDebounce = Duration(milliseconds: 250);

  Timer? _searchTimer;

  static const double _loadMoreThreshold = 240;

  @override
  List<LogDataScope> get logScopes => const [LogDataScope.observability];

  @override
  void onPageVisibilityChanged(bool visible) => syncLogScopes(visible);

  @override
  void dispose() {
    detachLogScopes();
    _searchTimer?.cancel();
    super.dispose();
  }

  void _onSearch(String value) {
    _searchTimer?.cancel();
    _searchTimer = Timer(_searchDebounce, () {
      if (!mounted) return;
      ref.read(widget.queryProvider.notifier).setQuery(value.trim());
    });
  }

  void _refresh() => ref.read(dnsLogRevisionProvider.notifier).bump();

  void _resetFilters() {
    ref.read(widget.queryProvider.notifier).reset();
    _searchTimer?.cancel();
  }

  void _openDetail(ObservedRequest request) {
    showSheet<void>(
      context: context,
      builder: (_) => RequestDetailSheet(
        request: request,
        showAppLink: widget.packageName == null,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final asyncFeed = widget.watchFeed(ref);
    final query = ref.watch(widget.queryProvider);
    final filterLabel = [
      if (query.source != RequestSource.all) query.source.label(context.l10n),
      if (query.status != RequestStatus.all) query.status.label(context.l10n),
    ].join(' · ');

    return CommonScaffold(
      title: widget.title,
      searchState: AppBarSearchState(onSearch: _onSearch),
      menuItems: [
        ...widget.leadingMenuItems,
        CommonPopupMenuItem(
          label: context.l10n.obsSource,
          glyph: TablerIcons.filter,
          subItems: [
            for (final source in RequestSource.values)
              CommonPopupMenuItem(
                label: source.label(context.l10n),
                checked: source == query.source,
                onPressed: () =>
                    ref.read(widget.queryProvider.notifier).setSource(source),
              ),
          ],
        ),
        CommonPopupMenuItem(
          label: context.l10n.obsStatus,
          glyph: TablerIcons.activity,
          subItems: [
            for (final status in RequestStatus.values)
              CommonPopupMenuItem(
                label: status.label(context.l10n),
                checked: status == query.status,
                onPressed: () =>
                    ref.read(widget.queryProvider.notifier).setStatus(status),
              ),
          ],
        ),
        CommonPopupMenuItem(
          label: context.l10n.obsRefresh,
          glyph: TablerIcons.refresh,
          onPressed: _refresh,
        ),
        if (query.source != RequestSource.all ||
            query.status != RequestStatus.all)
          CommonPopupMenuItem(
            label: context.l10n.obsClearFilter,
            glyph: TablerIcons.restore,
            onPressed: _resetFilters,
          ),
      ],
      body: _buildBody(asyncFeed, filterLabel),
    );
  }

  Widget _buildBody(AsyncValue<RequestFeed> asyncFeed, String filterLabel) {
    if (asyncFeed.hasValue) return _body(asyncFeed.requireValue, filterLabel);
    if (asyncFeed.hasError) {
      return ObsFailure(
        label: context.l10n.obsLoadFailed,
        description: presentAppError(
          asyncFeed.error!,
          domain: 'DB',
          source: 'request_feed',
        ),
        onRetry: _refresh,
      );
    }
    return PageLoading(label: context.l10n.obsLoading);
  }

  Widget _body(RequestFeed feed, String filterLabel) {
    final items = feed.items;
    final entries = _requestEntries(items);
    final failed = items
        .where((request) => request.status == RequestStatus.error)
        .length;

    return NullStatusSwitcher(
      isEmpty: items.isEmpty,
      isSearching: ref.read(widget.queryProvider).query.isNotEmpty,
      nullStatus: NullStatus(
        label: filterLabel.isEmpty
            ? context.l10n.obsNoRecords
            : context.l10n.obsNoMatchingRequests,
        description: filterLabel.isEmpty
            ? context.l10n.obsNoRecordsBody
            : context.l10n.obsCurrentFilter(filterLabel),
        illustration: NullStatusIllustration.requests,
        action: TonalButton(
          label: context.l10n.obsResetFilter,
          onPressed: _resetFilters,
        ),
      ),
      child: NotificationListener<ScrollNotification>(
        onNotification: (notification) {
          if (notification.metrics.extentAfter < _loadMoreThreshold) {
            _loadMore(feed);
          }
          return false;
        },
        child: PrismListView(
          padding: EdgeInsets.only(top: context.contentTopPadding, bottom: 16),
          itemCount: entries.length + 2,
          estimatedItemExtent: 92,
          itemBuilder: (context, index) {
            if (index == 0) {
              return ListHeader(title: context.l10n.obsRecordsHeader);
            }
            if (index == entries.length + 1) {
              return _FeedFooter(
                label: context.l10n.obsFooterCount(
                  items.length,
                  failed,
                  filterLabel.isEmpty
                      ? ''
                      : context.l10n.obsFooterFilter(filterLabel),
                  feed.hasMore
                      ? context.l10n.obsFooterMore
                      : context.l10n.obsFooterAll,
                ),
                loading: feed.loadingMore,
              );
            }
            final entry = entries[index - 1];
            return switch (entry) {
              _MinuteEntry() => _MinuteHeader(
                minute: entry.minute,
                total: entry.total,
                failed: entry.failed,
              ),
              _RequestEntry() => Padding(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: ItemPositionProvider(
                  position: entry.position,
                  child: MemoBuilder(
                    key: ObjectKey(entry.request),
                    inputs: [entry.request],
                    builder: (_) => RequestRow(
                      request: entry.request,
                      onTap: () => _openDetail(entry.request),
                    ),
                  ),
                ),
              ),
            };
          },
        ),
      ),
    );
  }

  void _loadMore(RequestFeed feed) {
    if (!feed.hasMore || feed.loadingMore) return;
    widget.loadMore(ref);
  }
}

class _FeedFooter extends StatelessWidget {
  const _FeedFooter({required this.label, required this.loading});

  final String label;
  final bool loading;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(left: 16, right: 16, top: 8),
      child: Row(
        spacing: 8,
        children: [
          if (loading) const CommonCircleLoading(size: 14),
          Expanded(
            child: Text(label, style: AppTextRole.supportingText.of(context)),
          ),
        ],
      ),
    );
  }
}
