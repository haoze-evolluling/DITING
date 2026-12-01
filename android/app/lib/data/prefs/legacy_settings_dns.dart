part of 'legacy_settings.dart';

/// 全局 DNS/网络开关：这些键三种模式共用一份，固定写在
/// [LegacySettings.uiContainer]，不随工作模式切换。
extension LegacyDnsSettings on LegacySettings {
  bool get vpnRunning =>
      _bool(LegacySettings.uiContainer, 'vpn_running', false);

  void setVpnRunning(bool value) =>
      _store.putBool(LegacySettings.uiContainer, 'vpn_running', value);

  bool get expressVpnRunning => _bool(
    LegacySettings.expressRunningContainer,
    'express_vpn_running',
    false,
  );

  void setExpressVpnRunning(bool value) => _store.putBool(
    LegacySettings.expressRunningContainer,
    'express_vpn_running',
    value,
  );

  bool get http3InspectionEnabled =>
      _bool(LegacySettings.uiContainer, 'http3_inspection_enabled', false);

  bool get encryptedDnsBlockingEnabled => _bool(
    LegacySettings.uiContainer,
    'encrypted_dns_blocking_enabled',
    false,
  );

  bool get addressRulesEnabled =>
      _bool(LegacySettings.uiContainer, 'address_rules_enabled', true);

  void setHttpInspectionToggles({
    required bool http3,
    required bool encryptedDns,
    required bool addressRules,
  }) {
    _store.putBool(
      LegacySettings.uiContainer,
      'http3_inspection_enabled',
      http3,
    );
    _store.putBool(
      LegacySettings.uiContainer,
      'encrypted_dns_blocking_enabled',
      encryptedDns,
    );
    _store.putBool(
      LegacySettings.uiContainer,
      'address_rules_enabled',
      addressRules,
    );
  }

  bool get blockHttpsSvcbRecordTypes =>
      _bool(LegacySettings.uiContainer, 'block_https_svcb_record_types', false);

  void setBlockHttpsSvcbRecordTypes(bool value) => _store.putBool(
    LegacySettings.uiContainer,
    'block_https_svcb_record_types',
    value,
  );

  bool get dnsRebindingProtection =>
      _bool(LegacySettings.uiContainer, 'dns_rebinding_protection', false);

  void setDnsRebindingProtection(bool value) => _store.putBool(
    LegacySettings.uiContainer,
    'dns_rebinding_protection',
    value,
  );

  bool get dns64Enabled =>
      _bool(LegacySettings.uiContainer, 'dns64_enabled', false);

  void setDns64Enabled(bool value) =>
      _store.putBool(LegacySettings.uiContainer, 'dns64_enabled', value);

  bool get connectionRateLimitEnabled =>
      _bool(LegacySettings.uiContainer, 'connection_rate_limit_enabled', false);

  void setConnectionRateLimitEnabled(bool value) => _store.putBool(
    LegacySettings.uiContainer,
    'connection_rate_limit_enabled',
    value,
  );

  int get connectionRateLimitRate =>
      _int(LegacySettings.uiContainer, 'connection_rate_limit_rate', 50);

  void setConnectionRateLimitRate(int value) => _store.putInt(
    LegacySettings.uiContainer,
    'connection_rate_limit_rate',
    value,
  );

  int get connectionRateLimitBurst =>
      _int(LegacySettings.uiContainer, 'connection_rate_limit_burst', 100);

  void setConnectionRateLimitBurst(int value) => _store.putInt(
    LegacySettings.uiContainer,
    'connection_rate_limit_burst',
    value,
  );

  /// 返回一份指向简洁模式数据集设置的视图。
  LegacySettings forExpress() =>
      LegacySettings(_store, dnsContainer: LegacySettings.expressContainer);
}
