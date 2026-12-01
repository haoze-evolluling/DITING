library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/prefs/legacy_settings.dart';
import 'package:diting_android/data/server/server_models.dart';
import 'package:diting_android/data/vpn/cache_presets.dart';
import 'package:diting_android/data/vpn/dns_config_builder.dart';
import 'package:diting_android/data/vpn/provider_store.dart';
import 'package:diting_android/data/vpn/rust_dns_config_core.dart';

/// 旧版服务器配置一次性补写进服务器数据集容器的写入标记。
///
/// 迁移后复用普通模式的配置页，但在服务器模式下这些页面写入的是服务器
/// 数据集容器 `diting_server_prefs`，与服务器首页读取的是同一份设置。
const serverSettingsBridgedKey = 'server_settings_bridged';

/// 用当前数据集的配置派生服务器展示用的 [ServerConfig]。
///
/// 上游、缓存、Bootstrap、阻断响应、过滤开关、日志保留都来自配置页写入
/// 当前数据集容器的同一份偏好（服务器模式下即 `diting_server_prefs`）；
/// 监听端口、启动项、订阅列表等服务器专属字段仍沿用 [stored]。
ServerConfig serverConfigFromSettings({
  required LegacySettings settings,
  required ServerConfig stored,
}) {
  final document = tunnelDocument(settings);
  return stored.copyWith(
    upstream: stored.upstream.copyWith(
      mode: document.mode,
      providers: [
        for (final row in document.providers)
          ServerProviderConfig(
            id: row.name.isEmpty ? row.id : row.name,
            protocol: _serverProtocol(row.protocolStorage),
            server: _serverAddressOf(row.protocolStorage, row.host, row.port),
            url: row.protocolStorage == DnsProtocol.doh.storageValue
                ? row.url
                : '',
          ),
      ],
      bootstrap: [
        for (final row in document.bootstrap)
          ServerBootstrapConfig(id: row.id, name: row.name, address: row.ip),
      ],
      bootstrapEnabled: settings.dataset.bootstrapEnabled,
    ),
    filter: stored.filter.copyWith(
      enabled: settings.dataset.domainRulesEnabled,
      blockMode: _serverBlockMode(settings.dataset.blockResponseModeRaw),
    ),
    cache: stored.cache.copyWith(enabled: settings.dataset.cacheEnabled),
    queryLog: stored.queryLog.copyWith(
      enabled: settings.dataset.dnsLogModeRaw != 'off',
      retentionDays: settings.dataset.logRetentionDays,
    ),
  );
}

/// 把旧版 `server_config_json` 一次性搬进普通模式偏好。
///
/// 只补写缺失的键：用户已经在普通模式里改过的项保持原值。
void seedServerSettingsFromConfig(
  LegacySettings settings,
  ServerConfig config,
) {
  _seedProviders(settings, config.upstream);
  _seedBootstrap(settings, config.upstream);
  if (settings.dataset.rawValue('dns_cache_preset_v4') == null) {
    settings.dataset.writeCachePolicy(
      enabled: config.cache.enabled,
      preset: DnsCacheTier.standard.storageValue,
      scalePercent: DnsCacheTier.standard.defaultScalePercent,
    );
  }
  if (settings.dataset.rawValue('block_response_mode') == null) {
    settings.dataset.setBlockResponseModeRaw(
      _legacyBlockMode(config.filter.blockMode),
    );
  }
  if (settings.dataset.rawValue('domain_rules_enabled') == null) {
    settings.dataset.setDomainRulesEnabled(config.filter.enabled);
  }
  if (settings.dataset.rawValue('log_retention_days') == null) {
    settings.dataset.setLogRetentionDays(config.queryLog.retentionDays);
  }
  if (settings.dataset.rawValue('dns_log_mode') == null) {
    settings.dataset.setDnsLogModeRaw(config.queryLog.enabled ? 'all' : 'off');
  }
}

void _seedProviders(LegacySettings settings, ServerUpstreamConfig upstream) {
  final untouched =
      settings.dataset.rawValue('user_providers_json') == null &&
      settings.dataset.rawValue('selected_provider_id') == null &&
      settings.dataset.rawValue('dns_resolution_mode') == null;
  if (!untouched || upstream.providers.isEmpty) return;
  final entries = [
    for (final provider in upstream.providers) _providerEntryOf(provider),
  ];
  writeUserProviders(settings.dataset, entries);
  final ids = [for (final entry in entries) entry.id];
  settings.dataset.setResolutionModeRaw(upstream.mode);
  if (upstream.mode == 'single') {
    settings.dataset.setSelectedProviderId(ids.first);
  } else {
    settings.dataset.setProviderIdsOf(upstream.mode, ids);
  }
}

void _seedBootstrap(LegacySettings settings, ServerUpstreamConfig upstream) {
  if (settings.dataset.rawValue('bootstrap_preset_ids') != null) return;
  if (settings.dataset.rawValue('bootstrap_enabled') == null) {
    settings.dataset.setBootstrapEnabled(upstream.bootstrapEnabled);
  }
  final presetIds = {
    for (final entry in defaultBootstrapEntries(currentL10n)) entry.id,
  };
  settings.dataset.setBootstrapPresetIds({
    for (final entry in upstream.bootstrap)
      if (presetIds.contains(entry.id)) entry.id,
  });
  settings.dataset.setBootstrapCustomJson(
    encodeCustomBootstrapEntries([
      for (final entry in upstream.bootstrap)
        if (!presetIds.contains(entry.id))
          BootstrapEntry(entry.id, entry.name, entry.address),
    ]),
  );
}

DnsProviderEntry _providerEntryOf(ServerProviderConfig provider) {
  final protocol = _dnsProtocol(provider.protocol);
  final split = RustDnsConfigCore.instance.splitProviderAddress(
    protocol.storageValue,
    provider.address,
  );
  return DnsProviderEntry(
    id: provider.id,
    name: provider.id,
    protocol: protocol,
    url: split.url,
    host: split.host,
    port: split.port,
  );
}

DnsProtocol _dnsProtocol(String protocol) => switch (protocol.toUpperCase()) {
  'DOH' => DnsProtocol.doh,
  'DOT' => DnsProtocol.dot,
  _ => DnsProtocol.dns,
};

String _serverProtocol(String storage) => switch (storage.toUpperCase()) {
  'DOH' => 'DOH',
  'DOT' => 'DOT',
  _ => 'PLAIN',
};

String _serverAddressOf(String protocol, String host, int port) =>
    protocol == DnsProtocol.doh.storageValue ? '' : joinHostPort(host, port);

String _serverBlockMode(String legacy) => switch (legacy) {
  'nxdomain' => 'nxdomain',
  'refused' => 'refused',
  _ => 'null_ip',
};

String _legacyBlockMode(String server) => switch (server) {
  'nxdomain' => 'nxdomain',
  'refused' => 'refused',
  _ => 'zero_address',
};
