import 'package:diting_android/data/cleanup/auto_cleanup_settings.dart';
import 'package:diting_android/data/native/auto_cleanup_bridge.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/auto_cleanup_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

class _FakeBridge extends AutoCleanupBridge {
  final List<String> synced = [];

  @override
  Future<void> sync(String policies) async {
    synced.add(policies);
  }
}

void main() {
  test('首次读取迁移历史保留天数，更新后写入并同步原生调度', () async {
    final store = MemoryLegacyPrefsStore({
      LegacySettings.uiContainer: {
        'log_retention_days': 14,
        'traffic_stats_retention_days': 60,
      },
    });
    final bridge = _FakeBridge();
    final container = ProviderContainer(
      overrides: [
        legacyPrefsStoreProvider.overrideWithValue(store),
        autoCleanupBridgeProvider.overrideWithValue(bridge),
      ],
    );
    addTearDown(container.dispose);

    final initial = container.read(autoCleanupSettingsProvider);
    expect(initial.policy(AutoCleanupCategory.dnsLogs).keepDays, 14);
    expect(initial.policy(AutoCleanupCategory.trafficStats).keepDays, 60);

    container
        .read(autoCleanupSettingsProvider.notifier)
        .update(
          AutoCleanupCategory.trafficStats,
          const AutoCleanupPolicy(
            keepDays: 30,
            useMaxRows: true,
            maxRows: 1000,
          ),
        );
    await Future<void>.delayed(Duration.zero);

    final raw = store.read(
      LegacySettings.uiContainer,
      AutoCleanupSettings.storageKey,
    );
    expect(raw, isA<String>());
    final saved = AutoCleanupSettings.decode(raw as String);
    expect(saved?.policy(AutoCleanupCategory.trafficStats).keepDays, 30);
    expect(saved?.policy(AutoCleanupCategory.trafficStats).maxRows, 1000);
    expect(bridge.synced, hasLength(1));
  });
}
