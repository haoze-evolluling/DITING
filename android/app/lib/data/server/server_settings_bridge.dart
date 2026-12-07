library;

import 'package:diting_android/app/l10n/l10n.dart';
import 'package:diting_android/data/cleanup/auto_cleanup_settings.dart';
import 'package:diting_android/data/prefs/legacy_settings.dart';
import 'package:diting_android/data/server/server_models.dart';
import 'package:diting_android/data/vpn/cache_presets.dart';
import 'package:diting_android/data/vpn/dns_config_builder.dart';
import 'package:diting_android/data/vpn/provider_store.dart';
import 'package:diting_android/data/vpn/rust_dns_config_core.dart';

const serverSettingsBridgedKey = 'server_settings_bridged';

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
      retentionDays: _dnsLogRetentionDays(settings),
    ),
  );
}

int _dnsLogRetentionDays(LegacySettings settings) {
  final decoded = AutoCleanupSettings.decode(settings.autoCleanupPoliciesRaw);
  if (decoded == null) return settings.dataset.logRetentionDays;
  final policy = decoded.policy(AutoCleanupCategory.dnsLogs);
  return policy.useDays ? policy.keepDays : settings.dataset.logRetentionDays;
}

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
