part of 'legacy_settings.dart';

class DatasetSettings extends _SettingsAccess {
  DatasetSettings(super.store, this.container);

  @override
  final String container;

  bool get defaultWhitelistInitialized =>
      _bool(container, 'default_whitelist_initialized', false);

  int get defaultWhitelistSeededVersion =>
      _int(container, 'default_whitelist_seeded_version', 0);

  void markDefaultWhitelistSeeded(int versionCode) {
    _store.putBool(container, 'default_whitelist_initialized', true);
    _store.putLong(
      container,
      'default_whitelist_seeded_version',
      versionCode * 1000 + 2,
    );
  }

  String get resolutionModeRaw =>
      _string(container, 'dns_resolution_mode') ?? 'single';

  void setResolutionModeRaw(String storageValue) =>
      _store.putString(container, 'dns_resolution_mode', storageValue);

  Object? rawValue(String key) => _store.read(container, key);

  Ipv6Mode get ipv6Mode =>
      Ipv6Mode.fromStorage(_string(container, LegacySettings.ipv6ModeKey)) ??
      Ipv6Mode.ipv4;
}

extension LegacyDatasetDns on DatasetSettings {
  String get selectedProviderId =>
      _string(container, 'selected_provider_id') ?? 'preset_alidns_dns';

  void setSelectedProviderId(String id) =>
      _store.putString(container, 'selected_provider_id', id);

  String? get userProvidersJson => _string(container, 'user_providers_json');

  Map<String, int> get providerLatenciesMs {
    final raw = _string(container, 'provider_health_json');
    if (raw == null || raw.isEmpty) return const {};
    final Object? decoded;
    try {
      decoded = jsonDecode(raw);
    } on FormatException {
      return const {};
    }
    if (decoded is! Map) return const {};
    final result = <String, int>{};
    decoded.forEach((key, value) {
      if (key is! String || value is! Map) return;
      final ewma = value['ewmaMs'];
      if (ewma is num && ewma > 0) {
        result[key] = ewma.round();
      }
    });
    return result;
  }

  void setUserProvidersJson(String json) =>
      _store.putString(container, 'user_providers_json', json);

  List<String> get smartPredictionProviderIds =>
      _idList('smart_prediction_provider_ids');

  List<String> get parallelRaceProviderIds =>
      _idList('parallel_race_provider_ids');

  List<String> get primaryBackupProviderIds =>
      _idList('primary_backup_provider_ids');

  List<String> get raceProviderIds => _idList('race_provider_ids');

  void setRaceProviderIds(List<String> ids) =>
      _store.putString(container, 'race_provider_ids', jsonEncode(ids));

  List<String> get latencyTestProviderIds =>
      _idList('latency_test_provider_ids');

  void setLatencyTestProviderIds(List<String> ids) =>
      _store.putString(container, 'latency_test_provider_ids', jsonEncode(ids));

  String get latencyTestProtocolRaw =>
      _string(container, 'latency_test_protocol') ?? '';

  void setLatencyTestProtocolRaw(String value) =>
      _store.putString(container, 'latency_test_protocol', value);

  String get presetDnsServiceRaw =>
      _string(container, 'preset_dns_service') ?? 'DNS';

  void setPresetDnsServiceRaw(String value) =>
      _store.putString(container, 'preset_dns_service', value);

  String get raceTestDomain =>
      _string(container, 'race_test_domain') ?? 'mihoyo.com';

  void setRaceTestDomain(String domain) =>
      _store.putString(container, 'race_test_domain', domain);

  void setSmartPredictionProviderIds(List<String> ids) => _store.putString(
    container,
    'smart_prediction_provider_ids',
    jsonEncode(ids),
  );

  void setParallelRaceProviderIds(List<String> ids) => _store.putString(
    container,
    'parallel_race_provider_ids',
    jsonEncode(ids),
  );

  void setPrimaryBackupProviderIds(List<String> ids) => _store.putString(
    container,
    'primary_backup_provider_ids',
    jsonEncode(ids),
  );

  List<String> providerIdsOf(String resolutionMode) => switch (resolutionMode) {
    'smart_prediction' => smartPredictionProviderIds,
    'parallel_race' => parallelRaceProviderIds,
    'primary_backup' => primaryBackupProviderIds,
    _ => const [],
  };

  void setProviderIdsOf(String resolutionMode, List<String> ids) {
    switch (resolutionMode) {
      case 'smart_prediction':
        setSmartPredictionProviderIds(ids);
      case 'parallel_race':
        setParallelRaceProviderIds(ids);
      case 'primary_backup':
        setPrimaryBackupProviderIds(ids);
      default:
        break;
    }
  }

  List<String> get providerDisplayOrderIds =>
      _idList('provider_display_order_ids', fallback: const []);

  void setProviderDisplayOrderIds(List<String> ids) => _store.putString(
    container,
    'provider_display_order_ids',
    jsonEncode(ids),
  );

  Set<String> get homeVisibleProtocols =>
      _stringSet('home_visible_protocols') ?? const {'DNS', 'DOH', 'DOT'};

  Set<String> get homeHiddenProviderIds =>
      _stringSet('home_hidden_provider_ids') ?? const {};

  Set<String> get homeVisibleProviderIds =>
      _stringSet('home_visible_provider_ids') ?? const {};

  void setHomeProviderVisibility({
    required Set<String> visibleProtocols,
    required Set<String> hiddenProviderIds,
    required Set<String> visibleProviderIds,
  }) {
    _store.putString(
      container,
      'home_visible_protocols',
      _encodeSet(visibleProtocols),
    );
    _store.putString(
      container,
      'home_hidden_provider_ids',
      _encodeSet(hiddenProviderIds),
    );
    _store.putString(
      container,
      'home_visible_provider_ids',
      _encodeSet(visibleProviderIds),
    );
  }

  bool get cacheEnabled => _bool(container, 'dns_cache_enabled_v2', true);

  String? get cachePresetV4 => _string(container, 'dns_cache_preset_v4');

  int? get cacheScalePercentV4 {
    final value = _store.read(container, 'dns_cache_scale_percent_v4');
    return value is int ? value : null;
  }

  void writeCachePolicy({
    required bool enabled,
    required String preset,
    required int scalePercent,
  }) {
    _store.putBool(container, 'dns_cache_enabled_v2', enabled);
    _store.putString(container, 'dns_cache_preset_v4', preset);
    _store.putLong(
      container,
      'dns_cache_scale_percent_v4',
      scalePercent.clamp(10, 500),
    );
  }

  String get blockResponseModeRaw =>
      _string(container, 'block_response_mode') ?? 'nxdomain';

  void setBlockResponseModeRaw(String value) =>
      _store.putString(container, 'block_response_mode', value);

  bool get dynamicBlockEnabled =>
      _bool(container, 'dynamic_block_response_enabled', true);

  int get dynamicBlockRequestThreshold =>
      _int(container, 'dynamic_block_request_threshold', 3);

  int get dynamicBlockWindowSeconds =>
      _int(container, 'dynamic_block_window_seconds', 60);

  int get dynamicBlockNxDomainDurationSeconds =>
      _int(container, 'dynamic_block_nxdomain_duration_seconds', 600);

  void setDynamicBlockPolicy({
    required bool enabled,
    required int requestThreshold,
    required int windowSeconds,
    required int nxDurationSeconds,
  }) {
    _store.putBool(container, 'dynamic_block_response_enabled', enabled);
    _store.putInt(
      container,
      'dynamic_block_request_threshold',
      requestThreshold.clamp(2, 100),
    );
    _store.putInt(
      container,
      'dynamic_block_window_seconds',
      windowSeconds.clamp(10, 300),
    );
    _store.putInt(
      container,
      'dynamic_block_nxdomain_duration_seconds',
      nxDurationSeconds.clamp(60, 3600),
    );
  }

  bool get domainRulesEnabled => _bool(container, 'domain_rules_enabled', true);

  void setDomainRulesEnabled(bool value) =>
      _store.putBool(container, 'domain_rules_enabled', value);

  bool get bootstrapEnabled => _bool(container, 'bootstrap_enabled', true);

  List<String> get bootstrapPresetIds => _idList(
    'bootstrap_preset_ids',
    fallback: const ['preset_volcengine', 'preset_dnspod', 'preset_alidns'],
  );

  String? get bootstrapCustomJson =>
      _string(container, 'bootstrap_custom_json');

  void setBootstrapEnabled(bool value) =>
      _store.putBool(container, 'bootstrap_enabled', value);

  void setBootstrapPresetIds(Set<String> ids) =>
      _store.putString(container, 'bootstrap_preset_ids', _encodeSet(ids));

  void setBootstrapCustomJson(String json) =>
      _store.putString(container, 'bootstrap_custom_json', json);
}

extension LegacyDatasetParity on DatasetSettings {
  String get dnsLogModeRaw => _string(container, 'dns_log_mode') ?? 'all';

  void setDnsLogModeRaw(String storageValue) =>
      _store.putString(container, 'dns_log_mode', storageValue);

  int get logRetentionDays => _int(container, 'log_retention_days', 7);

  void setLogRetentionDays(int days) =>
      _store.putInt(container, 'log_retention_days', days.clamp(1, 30));

  void setIpv6Mode(Ipv6Mode mode) {
    _store.putString(container, LegacySettings.ipv6ModeKey, mode.storageValue);
  }

  bool get subscriptionAutoUpdateEnabled =>
      _bool(container, LegacySettings.subscriptionAutoUpdateEnabledKey, false);

  int get subscriptionAutoUpdateIntervalHours {
    final value = _int(
      container,
      LegacySettings.subscriptionAutoUpdateIntervalKey,
      LegacySettings.defaultSubscriptionAutoUpdateIntervalHours,
    );
    return value >= LegacySettings.minSubscriptionAutoUpdateIntervalHours &&
            value <= LegacySettings.maxSubscriptionAutoUpdateIntervalHours
        ? value
        : LegacySettings.defaultSubscriptionAutoUpdateIntervalHours;
  }

  void setSubscriptionAutoUpdateEnabled(bool value) => _store.putBool(
    container,
    LegacySettings.subscriptionAutoUpdateEnabledKey,
    value,
  );

  void setSubscriptionAutoUpdateIntervalHours(int hours) => _store.putInt(
    container,
    LegacySettings.subscriptionAutoUpdateIntervalKey,
    hours.clamp(
      LegacySettings.minSubscriptionAutoUpdateIntervalHours,
      LegacySettings.maxSubscriptionAutoUpdateIntervalHours,
    ),
  );

  String get subscriptionAutoUpdateScheduleRaw {
    final value = _string(
      container,
      LegacySettings.subscriptionAutoUpdateScheduleKey,
    );
    return const {'interval', 'daily', 'every_other_day'}.contains(value)
        ? value!
        : 'interval';
  }

  void setSubscriptionAutoUpdateScheduleRaw(String value) => _store.putString(
    container,
    LegacySettings.subscriptionAutoUpdateScheduleKey,
    value,
  );

  int get subscriptionAutoUpdateTimeMinutes {
    final value = _int(
      container,
      LegacySettings.subscriptionAutoUpdateTimeKey,
      LegacySettings.defaultSubscriptionAutoUpdateTimeMinutes,
    );
    return value >= 0 && value < 24 * 60
        ? value
        : LegacySettings.defaultSubscriptionAutoUpdateTimeMinutes;
  }

  void setSubscriptionAutoUpdateTimeMinutes(int minutes) => _store.putInt(
    container,
    LegacySettings.subscriptionAutoUpdateTimeKey,
    minutes.clamp(0, 24 * 60 - 1),
  );

  int get subscriptionAutoUpdateSinceMs =>
      _int(container, LegacySettings.subscriptionAutoUpdateSinceKey, 0);

  void setSubscriptionAutoUpdateSinceMs(int epochMs) => _store.putLong(
    container,
    LegacySettings.subscriptionAutoUpdateSinceKey,
    epochMs,
  );
}
