import 'package:diting_android/data/vpn/dns_config_builder.dart';
import 'package:diting_android/state/work_mode_providers.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../support/fake_vpn_controller.dart';

void main() {
  group('连接限速文档', () {
    test('参数写入隧道文档，普通与简洁模式都生效', () {
      final store = MemoryLegacyPrefsStore({
        'diting_settings': {'app_work_mode': 'normal'},
      });
      final settings = LegacySettings(store);
      settings.setConnectionRateLimitEnabled(true);
      settings.setConnectionRateLimitRate(80);
      settings.setConnectionRateLimitBurst(160);

      final normal = buildDnsConfig(settings).toJson(settings);
      expect(normal['connectionRateLimit'], {
        'enabled': true,
        'rate': 80,
        'burst': 160,
      });
      expect(normal.containsKey('rateLimit'), isFalse);

      store.putString('diting_settings', 'app_work_mode', 'express');
      final express = buildDnsConfig(settings).toJson(settings);
      expect(express['connectionRateLimit'], {
        'enabled': true,
        'rate': 80,
        'burst': 160,
      });
    });

    test('运行中的普通隧道热应用共享参数', () async {
      final store = MemoryLegacyPrefsStore({
        'diting_settings': {'app_work_mode': 'normal'},
      });
      final fake = FakeVpnController();
      final container = ProviderContainer(
        overrides: [
          legacyPrefsStoreProvider.overrideWithValue(store),
          vpnControllerProvider.overrideWithValue(fake),
        ],
      );
      addTearDown(container.dispose);

      await container.read(powerProvider.notifier).toggle();
      final settings = container.read(legacySettingsProvider);
      settings.setConnectionRateLimitEnabled(true);
      settings.setConnectionRateLimitRate(80);
      settings.setConnectionRateLimitBurst(160);

      expect(
        await container.read(powerProvider.notifier).applyDnsConfigIfRunning(),
        isNull,
      );
      expect(fake.applyDnsConfigCalls, 1);
      expect(
        fake.lastAppliedDnsConfig,
        contains(
          '"connectionRateLimit":{"enabled":true,"rate":80,"burst":160}',
        ),
      );
      await Future<void>.delayed(const Duration(milliseconds: 800));
    });
  });
}
