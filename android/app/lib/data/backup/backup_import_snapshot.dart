part of 'backup_importer.dart';

extension _BackupImportSnapshot on BackupImporter {
  Future<Map<String, Object?>> _current(BackupImportTarget target) async {
    final settings = target.settings;
    final store = target.store;
    final db = target.database;
    final cachePolicy = DnsCachePolicy.read(settings.dataset);
    List<Map<String, Object?>>? rewriteRows;
    return {
      'providers': {
        'itemsJson': settings.dataset.userProvidersJson,
        'presets': [
          for (final provider in defaultDnsProviders(currentL10n))
            {
              'id': provider.id,
              'name': provider.name,
              'protocol': provider.protocol.storageValue,
            },
        ],
        'homeVisibleProtocols': settings.dataset.homeVisibleProtocols.toList(),
      },
      'bootstrap': {
        'enabled': settings.dataset.bootstrapEnabled,
        'presetIds': settings.dataset.bootstrapPresetIds,
        'customJson': settings.dataset.bootstrapCustomJson,
      },
      'cache': {
        'enabled': settings.dataset.cacheEnabled,
        'preset': cachePolicy.tier.storageValue,
        'ttlScalePercent': cachePolicy.scalePercent,
      },
      'outbound': {
        'protocol': store.read(
          LegacySettings.uiContainer,
          'outbound_proxy_protocol',
        ),
        'host': store.read(LegacySettings.uiContainer, 'outbound_proxy_host'),
        'port': store.read(LegacySettings.uiContainer, 'outbound_proxy_port'),
        'proxyAppPackage': store.read(
          LegacySettings.uiContainer,
          'outbound_proxy_app',
        ),
      },
      'subscriptions': await _subscriptions(db),
      'domainRules': await _domainRules(db),
      'rewriteDomain': {'rows': rewriteRows ??= await _rewriteRows(db)},
      'rewriteCname': {'rows': rewriteRows},
      'addressRules': await _addressRules(db),
      'excluded': {'packages': settings.excludedPackages.toList()},
      'blocked': {
        'enabled': settings.blockedAppsEnabled,
        'packages': settings.blockedAppPackages.toList(),
      },
      'allowlist': {
        'enabled': settings.appAllowlistEnabled,
        'rules': {
          for (final entry in settings.appAllowlistRules.entries)
            entry.key: entry.value.toList(),
        },
      },
      'httpInspection': {
        'enabled': settings.httpInspectionEnabled,
        'http3Enabled': settings.http3InspectionEnabled,
        'packages': settings.httpInspectionPackages.toList(),
      },
      'appearance': {
        'themeMode': settings.themeModeRaw,
        'palette': settings.paletteRaw,
        'themeColors': settings.themeColorsRaw,
        'liquidGlassMode': settings.liquidGlassModeRaw,
        'hapticEnabled': settings.hapticEnabled,
        'bottomBarIds': settings.bottomBarIds,
        'componentOpacity': settings.componentOpacity,
        'homePowerButtonOpacity': settings.homeOpacity(
          'home_power_button_opacity',
        ),
        'homeProviderSelectorOpacity': settings.homeOpacity(
          'home_provider_selector_opacity',
        ),
        'homeModeButtonOpacity': settings.homeOpacity(
          'home_mode_button_opacity',
        ),
        'homePoemOpacity': settings.homeOpacity('home_poem_opacity'),
        'homeDnsDetailOpacity': settings.homeOpacity('home_dns_detail_opacity'),
        'homeSentenceRunning': settings.homeSentences.running,
        'homeSentenceStopped': settings.homeSentences.stopped,
      },
      'system': {
        'bypassLan': settings.bypassLanEnabled,
        'ipv6Mode': settings.dataset.ipv6Mode.storageValue,
        'routeAddress': settings.vpnRouteAddress,
        'routeExcludeAddress': settings.vpnRouteExcludeAddress,
        'logRetentionDays': settings.dataset.logRetentionDays,
        'autoCleanupPolicies': settings.autoCleanupPoliciesRaw,
        'dnsLogMode': settings.dataset.dnsLogModeRaw,
        'hideFromRecents': settings.hideFromRecentsEnabled,
        'floatingLogEnabled': settings.floatingLogEnabled,
        'floating_log_panel_size': store.read(
          LegacySettings.uiContainer,
          'floating_log_panel_size',
        ),
        'disableStartupUpdateCheck': settings.disableStartupUpdateCheck,
        'appLanguageMode': settings.appLanguageModeRaw,
        'notificationPersistent': settings.notificationPersistent,
        'notificationSpeed': settings.notificationSpeed,
        'notificationStatsItems': settings.notificationStatsItems,
        'customRunningNotificationText': settings.notificationTexts.running,
        'customStoppedNotificationText': settings.notificationTexts.stopped,
        'domainRulesEnabled': settings.dataset.domainRulesEnabled,
        'addressRulesEnabled': settings.addressRulesEnabled,
        'encryptedDnsBlockingEnabled': settings.encryptedDnsBlockingEnabled,
        'http3Enabled': settings.http3InspectionEnabled,
        'blockResponseMode': settings.dataset.blockResponseModeRaw,
        'allow_edit_default_whitelist': store.read(
          LegacySettings.uiContainer,
          'allow_edit_default_whitelist',
        ),
        'dynamicBlockResponse': {
          'enabled': settings.dataset.dynamicBlockEnabled,
          'requestThreshold': settings.dataset.dynamicBlockRequestThreshold,
          'windowSeconds': settings.dataset.dynamicBlockWindowSeconds,
          'nxDomainDurationSeconds':
              settings.dataset.dynamicBlockNxDomainDurationSeconds,
        },
        'app_traffic_stats_enabled': store.read(
          LegacySettings.uiContainer,
          'app_traffic_stats_enabled',
        ),
        'traffic_stats_retention_days': store.read(
          LegacySettings.uiContainer,
          'traffic_stats_retention_days',
        ),
        'traffic_stats_hide_system_apps': store.read(
          LegacySettings.uiContainer,
          'traffic_stats_hide_system_apps',
        ),
        'subscriptionAutoUpdateEnabled':
            settings.dataset.subscriptionAutoUpdateEnabled,
        'subscriptionAutoUpdateIntervalHours':
            settings.dataset.subscriptionAutoUpdateIntervalHours,
        'subscriptionAutoUpdateSchedule':
            settings.dataset.subscriptionAutoUpdateScheduleRaw,
        'subscriptionAutoUpdateTimeMinutes':
            settings.dataset.subscriptionAutoUpdateTimeMinutes,
      },
    };
  }

  Future<Map<String, Object?>> _subscriptions(Database? db) async {
    if (db == null) return const {'groupNames': [], 'urls': []};
    final repository = SubscriptionRepository(db);
    return {
      'groupNames': [for (final group in await repository.groups()) group.name],
      'urls': [
        for (final row in await repository.all())
          {'url': row.url, 'kind': subscriptionRuleKind},
      ],
    };
  }

  Future<Map<String, Object?>> _domainRules(Database? db) async => {
    'block': await _ruleRows(db, 'block_rule'),
    'allow': await _ruleRows(db, 'allow_rule'),
  };

  Future<List<Map<String, Object?>>> _ruleRows(
    Database? db,
    String table,
  ) async {
    if (db == null) return const [];
    final placeholders = List.filled(
      RuleRepository.userSources.length,
      '?',
    ).join(',');
    return db.rawQuery(
      'SELECT r.pattern AS pattern, r.important AS important, '
      'r.appScope AS appScope FROM $table r WHERE EXISTS ('
      'SELECT 1 FROM ${table}_source s WHERE s.ruleId = r.id '
      'AND s.source IN ($placeholders)) GROUP BY r.id ORDER BY r.id',
      RuleRepository.userSources,
    );
  }

  Future<List<Map<String, Object?>>> _rewriteRows(Database? db) async {
    if (db == null) return const [];
    final placeholders = List.filled(
      RuleRepository.userSources.length,
      '?',
    ).join(',');
    return db.rawQuery(
      'SELECT r.id AS id, r.pattern AS pattern, r.targetType AS targetType, '
      'r.targetValue AS targetValue FROM rewrite_rule r WHERE EXISTS ('
      'SELECT 1 FROM rewrite_rule_source s WHERE s.ruleId = r.id '
      'AND s.source IN ($placeholders)) GROUP BY r.id ORDER BY r.id',
      RuleRepository.userSources,
    );
  }

  Future<Map<String, Object?>> _addressRules(Database? db) async {
    if (db == null) return const {'rows': <Map<String, Object?>>[]};
    final placeholders = List.filled(
      RuleRepository.userSources.length,
      '?',
    ).join(',');
    return {
      'rows': await db.rawQuery(
        'SELECT r.pattern AS pattern, r.kind AS kind FROM go_url_rule r '
        'WHERE EXISTS (SELECT 1 FROM go_url_rule_source s '
        'WHERE s.ruleId = r.id AND s.source IN ($placeholders)) '
        'GROUP BY r.id ORDER BY r.id',
        RuleRepository.userSources,
      ),
    };
  }
}
