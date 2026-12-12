import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/data/native/diagnostics_bridge.dart';
import 'package:diting_android/data/native/dns_latency_bridge.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:diting_android/state/diagnostics_providers.dart';
import 'package:diting_android/state/network_tools_providers.dart';
import 'package:diting_android/state/provider_catalog_providers.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('网络工具面板', _diagnostics);
}

void _diagnostics() {
  group('host 清洗', () {
    test('去 scheme / 路径 / userinfo / 端口', () {
      expect(
        sanitizeProbeHost('https://user:pass@example.com:8443/path?q=1'),
        'example.com',
      );
      expect(sanitizeProbeHost('http://example.com'), 'example.com');
      expect(sanitizeProbeHost('example.com/path'), 'example.com');
      expect(sanitizeProbeHost('example.com?q=1'), 'example.com');
      expect(sanitizeProbeHost('example.com#frag'), 'example.com');
      expect(sanitizeProbeHost('  example.com  '), 'example.com');
    });

    test('方括号 IPv6 取括注内容', () {
      expect(sanitizeProbeHost('[::1]:53'), '::1');
      expect(sanitizeProbeHost('[2001:db8::1]'), '2001:db8::1');
      expect(sanitizeProbeHost('https://[::1]:8080/x'), '::1');
      expect(sanitizeProbeHost('[::1'), '[::1');
    });

    test('裸 IPv6 不被端口规则误伤', () {
      expect(sanitizeProbeHost('2001:db8::1'), '2001:db8::1');
      expect(sanitizeProbeHost('::1'), '::1');
      expect(sanitizeProbeHost('fe80::1'), 'fe80::1');
    });
  });

  group('fromMap 缺字段容错', () {
    test('PingSummary / TraceResult / DnsLookupResult 空 map 安全回落', () {
      final summary = PingSummary.fromMap(const {});
      expect(summary.target, '');
      expect(summary.transmitted, 0);
      expect(summary.received, 0);
      expect(summary.lossPercent, 100);
      expect(summary.success, isFalse);
      expect(summary.replies, isEmpty);
      expect(summary.measuredWithFallback, isFalse);
      expect(summary.minMs, isNull);

      final trace = TraceResult.fromMap(const {});
      expect(trace.hops, isEmpty);
      expect(trace.success, isFalse);
      expect(trace.cancelled, isFalse);

      final lookup = DnsLookupResult.fromMap(const {});
      expect(lookup.answers, isEmpty);
      expect(lookup.source, 'error');
      expect(lookup.success, isFalse);
      expect(lookup.elapsedMs, 0);
    });
  });

  group('runner 守卫', () {
    test('平台异常转成可读失败结果，不冒到调用方', () async {
      const runner = UnavailableDiagnosticsRunner();

      expect((await runner.ping('example.com')).success, isFalse);
      expect((await runner.traceRoute('example.com')).success, isFalse);
      expect((await runner.lookupDns('example.com')).error, isNotNull);
      expect((await runner.networkInfo()).interfaceName, '');
    });
  });

  group('测速服务商目录', () {
    test('新增自定义服务商后无需重启即可参与测速', () {
      final store = MemoryLegacyPrefsStore();
      final container = ProviderContainer(
        overrides: [legacyPrefsStoreProvider.overrideWithValue(store)],
      );
      addTearDown(container.dispose);
      final before = container.read(latencyTestCatalogProvider);

      container
          .read(dnsProviderCatalogProvider.notifier)
          .addCustom(
            name: '我的 DNS',
            protocol: ProviderProtocol.dns,
            address: '9.9.9.9:53',
          );

      final added = container
          .read(latencyTestCatalogProvider)
          .where((spec) => spec.name == '我的 DNS')
          .toList();
      expect(added, hasLength(1));
      expect(added.single.protocol, DnsLatencyProtocol.dns);
      expect(added.single.host, '9.9.9.9');
      expect(added.single.port, 53);
      expect(
        container.read(latencyTestCatalogProvider).length,
        before.length + 1,
      );
    });
  });
}
