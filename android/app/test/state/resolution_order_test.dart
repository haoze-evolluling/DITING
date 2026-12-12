import 'package:diting_android/state/provider_catalog_providers.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('主用服务商与摘要顺序', _displayOrder);
}

void _displayOrder() {
  ProviderContainer container() {
    final dns = {
      'dns_resolution_mode': 'primary_backup',
      'preset_dns_service': 'DOH',
      'primary_backup_provider_ids':
          '["preset_dnspod_doh","preset_alidns_doh"]',
    };
    final store = MemoryLegacyPrefsStore({
      'dns_vpn_prefs': dns,
      'diting_express_prefs': const {},
      'diting_settings': {'app_work_mode': 'normal'},
    });
    final c = ProviderContainer(
      overrides: [legacyPrefsStoreProvider.overrideWithValue(store)],
    );
    addTearDown(c.dispose);
    return c;
  }

  test('竞速摘要按尝试顺序拼名字', () {
    final c = container();
    final summary = summaryOfProviders({
      'preset_dnspod_doh',
      'preset_alidns_doh',
    }, c.read(dnsProviderCatalogProvider));

    expect(summary.indexOf('腾讯云 DNSPod'), lessThan(summary.indexOf('阿里云')));
  });
}
