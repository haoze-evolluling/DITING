part of 'legacy_settings.dart';

extension LegacyHubSettings on LegacySettings {
  String get excludedAppsFilterRaw =>
      _string(LegacySettings.uiContainer, 'excluded_apps_filter') ?? 'USER';

  void setExcludedAppsFilterRaw(String value) => _store.putString(
    LegacySettings.uiContainer,
    'excluded_apps_filter',
    value,
  );

  String get excludedAppsSortRaw =>
      _string(LegacySettings.uiContainer, 'excluded_apps_sort') ?? 'LABEL_ASC';

  void setExcludedAppsSortRaw(String value) =>
      _store.putString(LegacySettings.uiContainer, 'excluded_apps_sort', value);

  String get appAllowlistFilterRaw =>
      _string(LegacySettings.uiContainer, 'app_allowlist_filter') ?? 'USER';

  void setAppAllowlistFilterRaw(String value) => _store.putString(
    LegacySettings.uiContainer,
    'app_allowlist_filter',
    value,
  );

  String get appAllowlistSortRaw =>
      _string(LegacySettings.uiContainer, 'app_allowlist_sort') ?? 'LABEL_ASC';

  void setAppAllowlistSortRaw(String value) =>
      _store.putString(LegacySettings.uiContainer, 'app_allowlist_sort', value);

  String get blockedAppsFilterRaw =>
      _string(LegacySettings.uiContainer, 'blocked_apps_filter') ??
      excludedAppsFilterRaw;

  void setBlockedAppsFilterRaw(String value) => _store.putString(
    LegacySettings.uiContainer,
    'blocked_apps_filter',
    value,
  );

  String get blockedAppsSortRaw =>
      _string(LegacySettings.uiContainer, 'blocked_apps_sort') ?? 'LABEL_ASC';

  void setBlockedAppsSortRaw(String value) =>
      _store.putString(LegacySettings.uiContainer, 'blocked_apps_sort', value);

  String get httpInspectionAppsFilterRaw =>
      _string(LegacySettings.uiContainer, 'http_inspection_apps_filter') ??
      excludedAppsFilterRaw;

  void setHttpInspectionAppsFilterRaw(String value) => _store.putString(
    LegacySettings.uiContainer,
    'http_inspection_apps_filter',
    value,
  );

  String get httpInspectionAppsSortRaw =>
      _string(LegacySettings.uiContainer, 'http_inspection_apps_sort') ??
      'LABEL_ASC';

  void setHttpInspectionAppsSortRaw(String value) => _store.putString(
    LegacySettings.uiContainer,
    'http_inspection_apps_sort',
    value,
  );

  bool get globalMirrorEnabled =>
      _bool(LegacySettings.uiContainer, 'global_mirror_enabled', false);

  void setGlobalMirrorEnabled(bool value) => _store.putBool(
    LegacySettings.uiContainer,
    'global_mirror_enabled',
    value,
  );

  String? get globalMirrorTemplate {
    final value = _string(LegacySettings.uiContainer, 'global_mirror_template');
    return value == null || value.trim().isEmpty ? null : value;
  }

  void setGlobalMirrorTemplate(String template) => _store.putString(
    LegacySettings.uiContainer,
    'global_mirror_template',
    template,
  );

  Set<String> get httpsBypassRules =>
      _stringSet('https_bypass_rules', container: LegacySettings.uiContainer) ??
      const {};

  void setHttpsBypassRules(Set<String> rules) =>
      _store.putStringSet(LegacySettings.uiContainer, 'https_bypass_rules', {
        for (final rule in rules)
          if (rule.trim().isNotEmpty) rule.trim(),
      });

  // Ordered newline list: the engine evaluates entries in file order, so an
  // exclusion must be able to precede the wider entry it carves out. An empty
  // value keeps the engine default.
  String get httpsHostScopeRaw =>
      _string(LegacySettings.uiContainer, 'https_host_scope') ?? '';

  List<String> get httpsHostScopeRules => [
    for (final line in httpsHostScopeRaw.split('\n'))
      if (line.trim().isNotEmpty) line.trim(),
  ];

  void setHttpsHostScopeRules(Iterable<String> rules) {
    final kept = <String>[];
    for (final rule in rules) {
      final value = rule.trim();
      if (value.isEmpty || kept.contains(value)) continue;
      kept.add(value);
    }
    _store.putString(
      LegacySettings.uiContainer,
      'https_host_scope',
      kept.join('\n'),
    );
  }

  bool get externalAutomationEnabled =>
      _bool(LegacySettings.uiContainer, 'external_automation_enabled', false);

  void setExternalAutomationEnabled(bool value) => _store.putBool(
    LegacySettings.uiContainer,
    'external_automation_enabled',
    value,
  );
}
