library;

import 'dart:async';

import 'package:diting_android/data/native/diagnostics_bridge.dart';
import 'package:diting_android/state/dashboard_providers.dart';
import 'package:diting_android/state/diagnostics_providers.dart';
import 'package:diting_android/state/memory_providers.dart';
import 'package:diting_android/state/site_latency_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

/// 首页「网络测速」卡片的探测结果。原实现保存在卡片 State 里，页面迁移到原生后
/// 改由 provider 持有，供原生侧快照读取并复用既有的探测通道。
class HomeSiteLatencyState {
  const HomeSiteLatencyState({
    this.results = const {},
    this.probing = false,
    this.lastRunAt,
  });

  final Map<String, PingSummary> results;

  final bool probing;

  final DateTime? lastRunAt;
}

final homeSiteLatencyProvider =
    NotifierProvider<HomeSiteLatencyNotifier, HomeSiteLatencyState>(
      HomeSiteLatencyNotifier.new,
    );

class HomeSiteLatencyNotifier extends Notifier<HomeSiteLatencyState> {
  bool _autoRan = false;

  @override
  HomeSiteLatencyState build() => const HomeSiteLatencyState();

  /// 页面首次呈现后自动探测一次（与迁移前的行为一致）。
  void autoProbe() {
    if (_autoRan) return;
    _autoRan = true;
    Future<void>.microtask(probe);
  }

  Future<void> probe() async {
    if (state.probing) return;
    final sites = ref.read(dashboardSitesProvider);
    state = const HomeSiteLatencyState(probing: true);
    final runner = ref.read(diagnosticsRunnerProvider);
    final summaries = await Future.wait([
      for (final target in sites)
        runner.ping(target.host, count: 3, timeoutSeconds: 2),
    ]);
    state = HomeSiteLatencyState(
      results: {
        for (var index = 0; index < sites.length; index++)
          sites[index].id: summaries[index],
      },
      probing: false,
      lastRunAt: DateTime.now(),
    );
  }
}

Timer? _homePollTimer;

/// 原生首页可见期间保持「网络测速」与「内存信息」轮询。
///
/// 原生 Activity 约每秒取一次快照，这里按快照请求续期；连续 4 秒没有请求
/// 就停止轮询，行为与迁移前 `HomePage` 的可见性轮询一致。
void keepHomeDashboardPolling(ProviderContainer container) {
  if (container.read(workModeProvider) == AppWorkMode.server) return;
  final speed = container.read(speedSeriesProvider.notifier);
  final memory = container.read(processMemoryProvider.notifier);
  if (_homePollTimer == null) {
    speed.attachPolling();
    memory.attachPolling();
  }
  _homePollTimer?.cancel();
  _homePollTimer = Timer(const Duration(seconds: 4), () {
    _homePollTimer = null;
    speed.detachPolling();
    memory.detachPolling();
  });
}
