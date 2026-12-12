import 'dart:convert';

import 'package:diting_android/data/mock/mock_data.dart';
import 'package:diting_android/state/provider_catalog_providers.dart';
import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings_provider.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('显示顺序计算', _order);
}

void _order() {
  MemoryLegacyPrefsStore store({List<String> order = const []}) =>
      MemoryLegacyPrefsStore({
        'dns_vpn_prefs': {
          'dns_resolution_mode': 'parallel_race',
          'parallel_race_provider_ids':
              '["preset_alidns_doh","preset_dnspod_doh"]',
          if (order.isNotEmpty) 'provider_display_order_ids': jsonEncode(order),
        },
        'diting_express_prefs': const {},
        'diting_settings': const {'app_work_mode': 'normal'},
      });

  test('同组换位只动本组的槽位', () {
    final next = reorderProviderIds(
      order: const [
        'preset_alidns_dns',
        'preset_dnspod_doh',
        'preset_dnspod_dns',
        'preset_alidns_doh',
      ],
      groupIds: const ['preset_dnspod_doh', 'preset_alidns_doh'],
      oldIndex: 1,
      newIndex: 0,
    );

    expect(next, const [
      'preset_alidns_dns',
      'preset_alidns_doh',
      'preset_dnspod_dns',
      'preset_dnspod_doh',
    ]);
  });

  test('未排序的服务商排在已排序的后面，并保持目录顺序', () {
    final catalog = [
      for (final id in const ['a', 'b', 'c']) _providerOf(id),
    ];
    final ordered = orderedProviders(catalog, const ['c']);

    expect(
      [for (final provider in ordered) provider.id],
      const ['c', 'a', 'b'],
    );
  });

  test('首页服务列表按保存的顺序排列', () {
    final container = ProviderContainer(
      overrides: [
        legacyPrefsStoreProvider.overrideWithValue(
          store(
            order: const [
              'preset_google_doh',
              'preset_alidns_doh',
              'preset_dnspod_doh',
            ],
          ),
        ),
      ],
    );
    addTearDown(container.dispose);

    expect(
      container.read(visibleProvidersProvider).first.id,
      'preset_google_doh',
    );
  });
}

MockProvider _providerOf(String id) => MockProvider(
  id: id,
  name: id,
  protocol: ProviderProtocol.dns,
  address: '1.1.1.1:53',
  latencyMs: -1,
);
