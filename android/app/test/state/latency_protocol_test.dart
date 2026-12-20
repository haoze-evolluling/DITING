import 'package:diting_android/data/native/dns_latency_bridge.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/network_tools_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('测速协议选择', _protocolSelection);
}

void _protocolSelection() {
  ProviderContainer container([Map<String, Object?>? dns]) {
    final store = MemoryLegacyPrefsStore({
      'dns_vpn_prefs': dns ?? <String, Object?>{},
      'diting_settings': <String, Object?>{'app_work_mode': 'normal'},
    });
    final c = ProviderContainer(
      overrides: [legacyPrefsStoreProvider.overrideWithValue(store)],
    );
    addTearDown(c.dispose);
    return c;
  }

  DnsLatencyProviderSpec firstOf(
    ProviderContainer c,
    DnsLatencyProtocol protocol,
  ) => c
      .read(latencyTestCatalogProvider)
      .firstWhere((spec) => spec.protocol == protocol);

  for (final protocol in [DnsLatencyProtocol.dot, DnsLatencyProtocol.doh]) {
    test('切到 ${protocol.label} 后勾选服务商不会跳回 DNS', () {
      final c = container();
      c.read(latencyProtocolProvider.notifier).select(protocol);
      expect(c.read(latencyProtocolProvider), protocol);

      final spec = firstOf(c, protocol);
      c.read(latencySelectionProvider.notifier).toggle(spec.id);

      expect(c.read(latencySelectionProvider).contains(spec.id), isTrue);
      expect(c.read(latencyProtocolProvider), protocol);
    });
  }

  test('协议选择持久化，重建容器后恢复', () {
    final c = container();
    c.read(latencyProtocolProvider.notifier).select(DnsLatencyProtocol.dot);
    final saved = c.read(legacySettingsProvider).dataset.latencyTestProtocolRaw;
    c.dispose();

    final restored = container({'latency_test_protocol': saved});
    expect(restored.read(latencyProtocolProvider), DnsLatencyProtocol.dot);
  });

  test('存储值非法时回落到第一个可用协议', () {
    final c = container({'latency_test_protocol': 'bogus'});
    expect(
      c.read(latencyProtocolProvider),
      c.read(latencyTestProtocolsProvider).first,
    );
  });
}
