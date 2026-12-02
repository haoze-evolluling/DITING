library;

import 'dart:async';

import 'package:diting_android/pages/network/app_insights_view.dart';
import 'package:diting_android/pages/network/flow_connections_view.dart';
import 'package:diting_android/state/app_insights_providers.dart';
import 'package:diting_android/state/flow_providers.dart';
import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/ui/ui.dart';
import 'package:diting_android/widgets/stat_strip.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

enum ConnectionMonitorTab { live, insights }

class ConnectionMonitorPage extends ConsumerStatefulWidget {
  const ConnectionMonitorPage({super.key});

  @override
  ConsumerState<ConnectionMonitorPage> createState() =>
      _ConnectionMonitorPageState();
}

class _ConnectionMonitorPageState extends ConsumerState<ConnectionMonitorPage>
    with SingleTickerProviderStateMixin {
  Timer? _timer;
  late final _tabs = CommonTabController(length: 2, vsync: this);

  ConnectionMonitorTab get _tab => ConnectionMonitorTab.values[_tabs.index];

  @override
  void initState() {
    super.initState();
    _tabs.addListener(_syncTab);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      _refresh(full: true);
      _timer = Timer.periodic(const Duration(seconds: 2), (_) => _refresh());
    });
  }

  @override
  void dispose() {
    _timer?.cancel();
    _tabs
      ..removeListener(_syncTab)
      ..dispose();
    super.dispose();
  }

  void _syncTab() {
    if (mounted) {
      setState(() {});
    }
  }

  void _refresh({bool full = false}) {
    if (!mounted) return;
    ref.read(flowViewProvider.notifier).refresh(full: full);
  }

  @override
  Widget build(BuildContext context) {
    final l10n = context.l10n;
    final rows = ref.watch(flowViewProvider).rows;
    final actions = [
      IconButton(
        tooltip: l10n.flowRefresh,
        onPressed: () => _refresh(full: true),
        icon: const Icon(TablerIcons.refresh),
      ),
    ];
    return CommonScaffold(
      title: l10n.flowTitle,
      actions: actions,
      body: Column(
        children: [
          Padding(
            padding: EdgeInsets.fromLTRB(16, context.appBarInset + 14, 16, 4),
            child: SegmentedControl<ConnectionMonitorTab>(
              segments: [
                (ConnectionMonitorTab.live, l10n.flowLiveTab),
                (ConnectionMonitorTab.insights, l10n.appInsightsTitle),
              ],
              value: _tab,
              onChanged: (value) => _tabs.index = value.index,
            ),
          ),
          Expanded(
            child: CommonTabBarView(
              controller: _tabs,
              children: [
                _TabBody(
                  children: [FlowConnectionsView(rows: rows)],
                ),
                _TabBody(
                  children: [
                    AppInsightsView(
                      reports: ref.watch(appReportsProvider),
                      map: ref.watch(connectionMapProvider),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _TabBody extends StatelessWidget {
  const _TabBody({required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    return MediaQuery.removePadding(
      context: context,
      removeTop: true,
      child: FloatingBarScope(
        inset: 0,
        child: RouteArrivalScope(
          builder: (_, cacheExtent) => ListView(
            scrollCacheExtent: cacheExtent,
            padding: const EdgeInsets.only(top: 8),
            children: [...children, const DockSpacer()],
          ),
        ),
      ),
    );
  }
}
