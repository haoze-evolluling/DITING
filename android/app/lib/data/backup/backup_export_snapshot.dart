part of 'backup_exporter.dart';

extension _BackupExportSnapshot on BackupExporter {
  Future<Map<String, Object?>> _snapshot(
    BackupExportSource source,
    Set<BackupGroup> selected,
  ) async {
    final fields = <String, Object?>{};
    List<Map<String, Object?>>? rewriteRows;
    for (final group in BackupGroup.values) {
      if (!selected.contains(group)) continue;
      fields[group.key] = switch (group) {
        BackupGroup.providers => _providers(source),
        BackupGroup.bootstrap => _bootstrap(source),
        BackupGroup.cache => _cache(source),
        BackupGroup.outbound => _outbound(source),
        BackupGroup.subscriptions => await _subscriptions(source.database),
        BackupGroup.domainRules => await _domainRules(source.database),
        BackupGroup.rewriteDomain || BackupGroup.rewriteCname => {
          'rows': rewriteRows ??= await _userRuleRows(
            source.database,
            table: 'rewrite_rule',
            sourceTable: 'rewrite_rule_source',
          ),
        },
        BackupGroup.addressRules => {
          'rows': await _userRuleRows(
            source.database,
            table: 'go_url_rule',
            sourceTable: 'go_url_rule_source',
          ),
        },
        BackupGroup.excluded => {
          'packages': source.settings.excludedPackages.toList(),
        },
        BackupGroup.blocked => {
          'enabled': source.settings.blockedAppsEnabled,
          'packages': source.settings.blockedAppPackages.toList(),
        },
        BackupGroup.allowlist => {
          'enabled': source.settings.appAllowlistEnabled,
          'rules': {
            for (final entry in source.settings.appAllowlistRules.entries)
              entry.key: entry.value.toList(),
          },
        },
        BackupGroup.httpInspection => {
          'enabled': source.settings.httpInspectionEnabled,
          'http3Enabled': source.settings.http3InspectionEnabled,
          'packages': source.settings.httpInspectionPackages.toList(),
        },
        BackupGroup.appearance => _appearance(source),
        BackupGroup.system => _system(source),
      };
    }
    return fields;
  }

  Map<String, Object?> _providers(BackupExportSource source) {
    final settings = source.settings.dataset;
    return {
      'itemsJson': settings.userProvidersJson,
      'catalog': [
        for (final provider in defaultDnsProviders(currentL10n))
          {
            'id': provider.id,
            'name': provider.name,
            'protocol': provider.protocol.storageValue,
          },
        for (final record in readUserProviders(settings))
          {
            'id': record.id,
            'name': record.name,
            'protocol': record.protocol.storageValue,
          },
      ],
      'selectedProviderId': settings.selectedProviderId,
      'resolutionMode': settings.resolutionModeRaw,
      'presetDnsService': settings.presetDnsServiceRaw,
      'raceTestDomain': settings.raceTestDomain,
      'raceProviderIds': settings.raceProviderIds,
      'smartPredictionProviderIds': settings.smartPredictionProviderIds,
      'parallelRaceProviderIds': settings.parallelRaceProviderIds,
      'primaryBackupProviderIds': settings.primaryBackupProviderIds,
      'latencyTestProviderIds': settings.latencyTestProviderIds,
      'homeVisibleProtocols': settings.homeVisibleProtocols.toList(),
      'homeHiddenProviderIds': settings.homeHiddenProviderIds.toList(),
      'homeVisibleProviderIds': settings.homeVisibleProviderIds.toList(),
    };
  }

  Map<String, Object?> _bootstrap(BackupExportSource source) {
    final settings = source.settings.dataset;
    return {
      'enabled': settings.bootstrapEnabled,
      'presetIds': settings.bootstrapPresetIds,
      'customJson': settings.bootstrapCustomJson,
    };
  }

  Map<String, Object?> _cache(BackupExportSource source) {
    final settings = source.settings.dataset;
    final policy = DnsCachePolicy.read(settings);
    return {
      'enabled': settings.cacheEnabled,
      'preset': policy.tier.storageValue,
      'ttlScalePercent': policy.scalePercent,
    };
  }

  Map<String, Object?> _outbound(BackupExportSource source) {
    final settings = source.settings;
    return {
      'enabled': settings.globalValue('outbound_proxy_enabled') == true,
      'protocol': settings.globalValue('outbound_proxy_protocol'),
      'host': settings.globalValue('outbound_proxy_host'),
      'port': settings.globalValue('outbound_proxy_port'),
      'proxyAppPackage': settings.globalValue('outbound_proxy_app'),
    };
  }

  Future<Map<String, Object?>> _subscriptions(Database? db) async {
    if (db == null) return const {'groups': [], 'items': []};
    final repository = SubscriptionRepository(db);
    var templates = const <Map<String, Object?>>[];
    if (await _hasTable(db, 'mirror_template')) {
      templates = await db.query(
        'mirror_template',
        columns: ['name', 'template'],
        orderBy: 'name',
      );
    }
    return {
      'groups': [
        for (final group in await repository.groups())
          {
            'id': group.id,
            'name': group.name,
            'autoUpdateEnabled': group.autoUpdateEnabled,
          },
      ],
      'mirrorTemplates': templates,
      'items': [
        for (final row in await repository.all())
          {
            'url': row.url,
            'name': row.name,
            'kind': subscriptionRuleKind,
            'sourceType': row.sourceType.storageValue,
            'enabled': row.enabled,
            'groupId': row.groupId,
            'mirrorTemplate': row.mirrorTemplate,
            'mirrorFallback': row.mirrorFallback,
          },
      ],
    };
  }

  Future<bool> _hasTable(Database db, String name) async {
    final rows = await db.query(
      'sqlite_master',
      columns: ['name'],
      where: 'type = ? AND name = ?',
      whereArgs: ['table', name],
      limit: 1,
    );
    return rows.isNotEmpty;
  }

  Future<Map<String, Object?>> _domainRules(Database? db) async => {
    'block': await _userRuleRows(
      db,
      table: 'block_rule',
      sourceTable: 'block_rule_source',
    ),
    'allow': await _userRuleRows(
      db,
      table: 'allow_rule',
      sourceTable: 'allow_rule_source',
    ),
  };

  Future<List<Map<String, Object?>>> _userRuleRows(
    Database? db, {
    required String table,
    required String sourceTable,
  }) async {
    if (db == null) return const [];
    return db.rawQuery(
      'SELECT r.* FROM $table r '
      'JOIN $sourceTable s ON s.ruleId = r.id '
      'WHERE s.source IN '
      '(${List.filled(RuleRepository.userSources.length, '?').join(',')}) '
      'GROUP BY r.id ORDER BY r.id DESC',
      RuleRepository.userSources,
    );
  }

  WallpaperProps? _wallpaperProps(LegacySettings settings) {
    final raw = settings.wallpaperPropsRaw;
    if (raw == null || raw.trim().isEmpty) return null;
    try {
      final decoded = jsonDecode(raw);
      return decoded is Map ? WallpaperProps.fromJson(decoded) : null;
    } on FormatException {
      return null;
    }
  }

  Map<String, Object?> _appearance(BackupExportSource source) {
    final settings = source.settings;
    final sentences = settings.homeSentences;
    final wallpaper = _wallpaperProps(settings);
    return {
      'themeMode': settings.themeModeRaw,
      'palette': settings.paletteRaw,
      'themeColors': settings.themeColorsRaw,
      'liquidGlassMode': settings.liquidGlassModeRaw,
      'bottomBarStyle': settings.bottomBarStyleRaw,
      'tabTransition': settings.tabTransitionRaw,
      'componentOpacity': settings.componentOpacity,
      'hapticEnabled': settings.hapticEnabled,
      'bottomBarIds': settings.bottomBarIds,
      'customBackgroundEnabled':
          wallpaper?.enabled ?? settings.customBackgroundEnabled,
      'homePowerButtonOpacity': settings.homeOpacity(
        'home_power_button_opacity',
      ),
      'homeProviderSelectorOpacity': settings.homeOpacity(
        'home_provider_selector_opacity',
      ),
      'homeModeButtonOpacity': settings.homeOpacity('home_mode_button_opacity'),
      'homePoemOpacity': settings.homeOpacity('home_poem_opacity'),
      'homeDnsDetailOpacity': settings.homeOpacity('home_dns_detail_opacity'),
      'homeSentenceRunning': sentences.running,
      'homeSentenceStopped': sentences.stopped,
      'customBackgroundUri': wallpaper?.file ?? settings.customBackgroundUri,
    };
  }

  Map<String, Object?> _system(BackupExportSource source) {
    final settings = source.settings;
    final texts = settings.notificationTexts;
    return {
      'bypassLan': settings.bypassLanEnabled,
      'ipv6Mode': settings.dataset.ipv6Mode.storageValue,
      'routeAddress': settings.vpnRouteAddress,
      'routeExcludeAddress': settings.vpnRouteExcludeAddress,
      'logRetentionDays': settings.dataset.logRetentionDays,
      'autoCleanupPolicies': settings.autoCleanupPoliciesRaw,
      'dnsLogMode': settings.dataset.dnsLogModeRaw,
      'hideFromRecents': settings.hideFromRecentsEnabled,
      'floatingLogEnabled': settings.floatingLogEnabled,
      'floatingLogPanelSize': settings.globalValue('floating_log_panel_size'),
      'disableStartupUpdateCheck': settings.disableStartupUpdateCheck,
      'appLanguageMode': settings.appLanguageModeRaw,
      'notificationPersistent': settings.notificationPersistent,
      'notificationSpeed': settings.notificationSpeed,
      'notificationStatsItems': settings.notificationStatsItems,
      'customRunningNotificationText': texts.running,
      'customStoppedNotificationText': texts.stopped,
      'domainRulesEnabled': settings.dataset.domainRulesEnabled,
      'addressRulesEnabled': settings.addressRulesEnabled,
      'encryptedDnsBlockingEnabled': settings.encryptedDnsBlockingEnabled,
      'blockResponseMode': settings.dataset.blockResponseModeRaw,
      'allowEditDefaultWhitelist':
          settings.globalValue('allow_edit_default_whitelist') == true,
      'dynamicBlockResponse': {
        'enabled': settings.dataset.dynamicBlockEnabled,
        'requestThreshold': settings.dataset.dynamicBlockRequestThreshold,
        'windowSeconds': settings.dataset.dynamicBlockWindowSeconds,
        'nxDomainDurationSeconds':
            settings.dataset.dynamicBlockNxDomainDurationSeconds,
      },
      'appTrafficStatsEnabled':
          settings.globalValue('app_traffic_stats_enabled') != false,
      'trafficStatsRetentionDays':
          settings.globalValue('traffic_stats_retention_days') ?? 30,
      'trafficStatsHideSystemApps':
          settings.globalValue('traffic_stats_hide_system_apps') == true,
      'subscriptionAutoUpdateEnabled':
          settings.dataset.subscriptionAutoUpdateEnabled,
      'subscriptionAutoUpdateIntervalHours':
          settings.dataset.subscriptionAutoUpdateIntervalHours,
      'subscriptionAutoUpdateSchedule':
          settings.dataset.subscriptionAutoUpdateScheduleRaw,
      'subscriptionAutoUpdateTimeMinutes':
          settings.dataset.subscriptionAutoUpdateTimeMinutes,
    };
  }
}
