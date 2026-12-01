import 'package:diting_android/data/prefs/legacy_prefs_store.dart';
import 'package:diting_android/data/prefs/legacy_settings.dart';
import 'package:diting_android/data/server/server_models.dart';
import 'package:diting_android/data/server/server_settings_bridge.dart';
import 'package:diting_android/data/vpn/block_response_settings.dart';
import 'package:diting_android/data/vpn/cache_presets.dart';
import 'package:flutter_test/flutter_test.dart';

LegacySettings _settings([Map<String, Object?> seed = const {}]) {
  final store = MemoryLegacyPrefsStore({LegacySettings.serverContainer: seed});
  return LegacySettings(store, dnsContainer: LegacySettings.serverContainer);
}

void main() {
  test('服务器展示配置来自普通模式偏好', () {
    final settings = _settings({
      'dns_resolution_mode': 'single',
      'selected_provider_id': 'preset_cloudflare_dns',
      'dns_cache_enabled_v2': false,
      'block_response_mode': BlockResponseMode.refused.storageValue,
      'domain_rules_enabled': false,
      'dns_log_mode': 'off',
      'log_retention_days': 30,
    });

    final config = serverConfigFromSettings(
      settings: settings,
      stored: ServerConfig.defaults(),
    );

    expect(config.upstream.mode, 'single');
    expect(config.upstream.providers, hasLength(1));
    expect(config.upstream.providers.single.id, 'Cloudflare');
    expect(config.upstream.providers.single.protocol, 'PLAIN');
    expect(config.cache.enabled, isFalse);
    expect(config.filter.enabled, isFalse);
    expect(config.filter.blockMode, 'refused');
    expect(config.queryLog.enabled, isFalse);
    expect(config.queryLog.retentionDays, 30);
  });

  test('旧服务器配置一次性搬进普通模式偏好', () {
    final settings = _settings();
    final stored = ServerConfig.defaults().copyWith(
      upstream: const ServerUpstreamConfig(
        mode: 'primary_backup',
        providers: [
          ServerProviderConfig(
            id: '阿里云 (DNS)',
            protocol: 'PLAIN',
            server: '223.5.5.5:53',
          ),
          ServerProviderConfig(
            id: 'Cloudflare (DoH)',
            protocol: 'DOH',
            url: 'https://cloudflare-dns.com/dns-query',
          ),
        ],
        bootstrap: [
          ServerBootstrapConfig(
            id: 'preset_alidns',
            name: '阿里云',
            address: '223.5.5.5',
          ),
        ],
      ),
      filter: const ServerFilterConfig(enabled: false, blockMode: 'nxdomain'),
      cache: const ServerCacheConfig(enabled: false),
      queryLog: const ServerQueryLogConfig(enabled: false, retentionDays: 30),
    );

    seedServerSettingsFromConfig(settings, stored);

    expect(settings.dataset.resolutionModeRaw, 'primary_backup');
    expect(settings.dataset.primaryBackupProviderIds, [
      '阿里云 (DNS)',
      'Cloudflare (DoH)',
    ]);
    expect(settings.dataset.domainRulesEnabled, isFalse);
    expect(
      settings.dataset.blockResponseModeRaw,
      BlockResponseMode.nxdomain.storageValue,
    );
    expect(settings.dataset.cacheEnabled, isFalse);
    expect(settings.dataset.dnsLogModeRaw, 'off');
    expect(settings.dataset.logRetentionDays, 30);
    expect(settings.dataset.bootstrapPresetIds, ['preset_alidns']);

    final config = serverConfigFromSettings(settings: settings, stored: stored);
    expect(config.upstream.mode, 'primary_backup');
    expect(config.upstream.providers, hasLength(2));
    expect(config.filter.enabled, isFalse);
    expect(config.queryLog.retentionDays, 30);
  });

  test('迁移只补写缺失项，不覆盖普通模式已修改的值', () {
    final settings = _settings({
      'block_response_mode': BlockResponseMode.refused.storageValue,
    });

    seedServerSettingsFromConfig(
      settings,
      ServerConfig.defaults().copyWith(
        filter: const ServerFilterConfig(blockMode: 'nxdomain'),
      ),
    );

    expect(
      settings.dataset.blockResponseModeRaw,
      BlockResponseMode.refused.storageValue,
    );
  });

  test('缓存层级写入后服务器缓存开关保持同步', () {
    final settings = _settings();
    const DnsCachePolicy(
      tier: DnsCacheTier.aggressive,
      scalePercent: 200,
    ).write(settings.dataset, enabled: false);

    final config = serverConfigFromSettings(
      settings: settings,
      stored: ServerConfig.defaults(),
    );

    expect(config.cache.enabled, isFalse);
  });
}
