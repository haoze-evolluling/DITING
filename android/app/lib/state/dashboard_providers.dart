library;

import 'package:diting_android/data/dashboard/dashboard_models.dart';
import 'package:diting_android/data/vpn/vpn_bridge.dart';
import 'package:diting_android/state/dashboard_layout_providers.dart';
import 'package:diting_android/state/polling_notifier.dart';
import 'package:diting_android/state/traffic_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

export 'package:diting_android/state/dashboard_layout_providers.dart';
export 'package:diting_android/state/polling_notifier.dart'
    show debugDisableDashboardLiveUpdates;

final visibleDashboardWidgetsProvider = Provider<List<DashboardWidget>>((ref) {
  final widgets = ref.watch(dashboardWidgetsProvider);
  // 网速卡片依赖全隧道流量统计；简洁模式只接管 DNS，不显示它。
  if (ref.watch(workModeProvider).hasTunnelFeatures) return widgets;
  return [
    for (final widget in widgets)
      if (widget != DashboardWidget.networkSpeed) widget,
  ];
});

enum SpeedSource { available, noNativeChannel }

class SpeedSeries {
  const SpeedSeries({
    required this.samples,
    required this.revision,
    this.source = SpeedSource.available,
  });

  final List<SpeedSample> samples;
  final int revision;

  final SpeedSource source;

  bool get unsupported => source != SpeedSource.available;

  SpeedSample get last =>
      samples.isEmpty ? const SpeedSample.zero() : samples.last;

  bool get hasTraffic => samples.any((sample) => !sample.isZero);

  List<double> upValues() => [for (final s in samples) s.up];

  List<double> downValues() => [for (final s in samples) s.down];
}

final speedSeriesProvider = NotifierProvider<SpeedSeriesNotifier, SpeedSeries>(
  SpeedSeriesNotifier.new,
);

class SpeedSeriesNotifier extends PollingNotifier<SpeedSeries> {
  SpeedSeriesNotifier()
    : super(pollInterval: const Duration(seconds: 1), pollOnAttach: true);

  @override
  SpeedSeries initialValue() => const SpeedSeries(samples: [], revision: 0);

  @override
  Future<void> poll() async {
    VpnTrafficRates rates;
    try {
      rates = await _controller().trafficRates();
    } catch (_) {
      rates = const VpnTrafficRates.idle();
    }
    if (!ref.mounted) return;
    final next = SpeedSample(up: rates.txBps, down: rates.rxBps);
    final source = _speedSourceOf(rates);
    if (source == state.source &&
        state.samples.isNotEmpty &&
        state.samples.last == next) {
      return;
    }
    state = SpeedSeries(
      samples: [...state.samples, next].take(speedSampleCapacity).toList(),
      revision: state.revision + 1,
      source: source,
    );
  }

  void clear() {
    state = const SpeedSeries(samples: [], revision: 0);
  }

  VpnController _controller() {
    final mode = ref.read(workModeProvider);
    if (mode == AppWorkMode.express) {
      return ref.read(expressVpnControllerProvider);
    }
    return ref.read(vpnControllerProvider);
  }

  SpeedSource _speedSourceOf(VpnTrafficRates rates) {
    if (!rates.unsupported) return SpeedSource.available;
    return SpeedSource.noNativeChannel;
  }
}

final trafficTotalsProvider = FutureProvider<TrafficTotals?>((ref) async {
  final snapshot = await ref.watch(trafficSnapshotProvider.future);
  return TrafficTotals(
    up: snapshot.txBytes.toDouble(),
    down: snapshot.rxBytes.toDouble(),
  );
});

final coreStateProvider = Provider<CoreState>((ref) {
  return switch (ref.watch(powerProvider)) {
    PowerState.running => CoreState.running,
    PowerState.starting || PowerState.stopping => CoreState.starting,
    PowerState.error => CoreState.failed,
    PowerState.stopped => CoreState.stopped,
  };
});
