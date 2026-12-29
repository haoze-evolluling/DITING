import 'package:diting_android/data/dashboard/dashboard_models.dart';
import 'package:diting_android/data/native/permissions_bridge.dart';
import 'package:diting_android/state/dashboard_providers.dart';
import 'package:diting_android/state/health_providers.dart';
import 'package:diting_android/state/permission_providers.dart';
import 'package:diting_android/state/primary_provider_providers.dart';
import 'package:diting_android/state/subscription_providers.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

class _FakePermissionsBridge extends PermissionsBridge {
  @override
  Future<PermissionSnapshot> states() async => const PermissionSnapshot({
    AppPermission.vpn: true,
    AppPermission.notification: true,
  });
}

void main() {
  test('仅 uptime 变化不会触发健康报告重算，查询计数变化才重算', () async {
    final container = ProviderContainer(
      overrides: [
        coreStateProvider.overrideWithValue(CoreState.running),
        primaryProviderProvider.overrideWithValue(null),
        subscriptionEntriesProvider.overrideWith(
          (ref) async => const <SubscriptionEntry>[],
        ),
        permissionsBridgeProvider.overrideWithValue(_FakePermissionsBridge()),
      ],
    );
    addTearDown(container.dispose);

    var reloads = 0;
    container.listen(healthReportProvider, (previous, next) {
      if (next.isLoading) reloads++;
    });
    await container.read(healthReportProvider.future);
    expect(reloads, 0);

    final stats = container.read(serviceStatsProvider.notifier);
    final startedAt = DateTime.now().subtract(const Duration(seconds: 10));
    stats.applyNative(
      const {'queries': 0, 'cacheHits': 0, 'blocked': 0},
      running: true,
      startedAt: startedAt,
    );
    await Future<void>.delayed(const Duration(milliseconds: 20));
    expect(reloads, 0, reason: 'uptime 变化不应触发健康报告重算');

    stats.applyNative(
      const {'queries': 5, 'cacheHits': 1, 'blocked': 0},
      running: true,
      startedAt: startedAt,
    );
    await Future<void>.delayed(const Duration(milliseconds: 20));
    expect(reloads, greaterThan(0));
  });
}
