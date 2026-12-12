part of 'backup_importer.dart';

extension _BackupImportApply on BackupImporter {
  Future<void> _applyPlan(
    Map<String, Object?> answer,
    BackupImportTarget target,
    DateTime now,
  ) async {
    final db = target.database;
    if (db != null) {
      await db.transaction((txn) async {
        final groupIds = <String, int>{};
        for (final op in answer['ops'] as List? ?? const []) {
          if (op is! Map) continue;
          await _applyOp(txn, op, groupIds);
        }
      });
    }
    final settings = target.settings;
    for (final write in answer['writes'] as List? ?? const []) {
      if (write is! Map) continue;
      _applyWrite(settings, target, write, now);
    }
  }

  void _applyWrite(
    LegacySettings settings,
    BackupImportTarget target,
    Map write,
    DateTime now,
  ) {
    final store = target.store;
    final dataset = settings.dataset;
    final value = write['value'];
    switch ('${write['field']}') {
      case 'providers.items':
        dataset.setUserProvidersJson('$value');
      case 'providers.selectedId':
        dataset.setSelectedProviderId('$value');
      case 'providers.resolutionMode':
        dataset.setResolutionModeRaw('$value');
      case 'providers.raceTestDomain':
        dataset.setRaceTestDomain('$value');
      case 'providers.race':
        dataset.setRaceProviderIds(_strings(value));
      case 'providers.smartPrediction':
        dataset.setSmartPredictionProviderIds(_strings(value));
      case 'providers.parallelRace':
        dataset.setParallelRaceProviderIds(_strings(value));
      case 'providers.primaryBackup':
        dataset.setPrimaryBackupProviderIds(_strings(value));
      case 'providers.latencyTest':
        dataset.setLatencyTestProviderIds(_strings(value));
      case 'providers.homeVisibility':
        final record = value as Map;
        dataset.setHomeProviderVisibility(
          visibleProtocols: _strings(record['visibleProtocols']).toSet(),
          hiddenProviderIds: _strings(record['hiddenProviderIds']).toSet(),
          visibleProviderIds: _strings(record['visibleProviderIds']).toSet(),
        );
      case 'bootstrap.enabled':
        dataset.setBootstrapEnabled(value == true);
      case 'bootstrap.presetIds':
        dataset.setBootstrapPresetIds(_strings(value).toSet());
      case 'bootstrap.customJson':
        dataset.setBootstrapCustomJson('$value');
      case 'cache.config':
        final record = value as Map;
        final tier =
            DnsCacheTier.fromStorage('${record['preset']}') ??
            DnsCacheTier.standard;
        final percent = switch (record['ttlScalePercent']) {
          final num value => value.toInt(),
          _ => tier.defaultScalePercent,
        };
        DnsCachePolicy(
          tier: tier,
          scalePercent: percent,
        ).write(dataset, enabled: record['enabled'] == true);
      case 'outbound.protocol':
        store.putString(
          LegacySettings.uiContainer,
          'outbound_proxy_protocol',
          '$value',
        );
      case 'outbound.host':
        store.putString(
          LegacySettings.uiContainer,
          'outbound_proxy_host',
          '$value',
        );
      case 'outbound.app':
        store.putString(
          LegacySettings.uiContainer,
          'outbound_proxy_app',
          '$value',
        );
      case 'outbound.port':
        store.putInt(
          LegacySettings.uiContainer,
          'outbound_proxy_port',
          value as int,
        );
      case 'excluded.packages':
        settings.setExcludedPackages(_strings(value).toSet());
      case 'blocked.packages':
        settings.setBlockedApps(
          packages: _strings(value).toSet(),
          enabled: settings.blockedAppsEnabled,
        );
      case 'blocked.enabled':
        settings.setBlockedApps(
          packages: settings.blockedAppPackages,
          enabled: value == true,
        );
      case 'allowlist.rules':
        settings.setAppAllowlistRules({
          for (final entry in (value as Map).entries)
            '${entry.key}': _strings(entry.value).toSet(),
        });
      case 'allowlist.enabled':
        settings.setAppAllowlistEnabled(value == true);
      case 'httpInspection.packages':
        settings.setHttpInspectionApps(
          packages: _strings(value).toSet(),
          enabled: settings.httpInspectionEnabled,
        );
      case 'httpInspection.http3':
        settings.setHttpInspectionToggles(
          http3: value == true,
          encryptedDns: settings.encryptedDnsBlockingEnabled,
          addressRules: settings.addressRulesEnabled,
        );
      case 'appearance.themeMode':
        settings.setThemeModeRaw('$value');
      case 'appearance.palette':
        settings.setPaletteRaw('$value');
      case 'appearance.themeColors':
        settings.setThemeColorsRaw(value == null ? null : '$value');
      case 'appearance.bottomBarIds':
        settings.setBottomBarIds(_strings(value));
      case 'appearance.liquidGlassMode':
        settings.setLiquidGlassModeRaw('$value');
      case 'appearance.hapticEnabled':
        settings.setHapticEnabled(value == true);
      case 'appearance.homeOpacity':
        final record = value as Map;
        settings.setHomeOpacity(
          '${record['key']}',
          (record['value'] as num).toDouble(),
        );
      case 'appearance.componentOpacity':
        settings.setHomeComponentOpacity((value as num).toDouble());
      case 'appearance.homeSentences':
        final record = value as Map;
        settings.setHomeSentences(
          running: '${record['running']}',
          stopped: '${record['stopped']}',
        );
      case 'system.bypassLan':
        settings.setBypassLanEnabled(value == true);
      case 'system.ipv6Mode':
        final mode = Ipv6Mode.fromStorage('$value');
        if (mode != null) dataset.setIpv6Mode(mode);
      case 'system.routeAddress':
        settings.setVpnRouteAddress(_strings(value));
      case 'system.routeExcludeAddress':
        settings.setVpnRouteExcludeAddress(_strings(value));
      case 'system.logRetentionDays':
        dataset.setLogRetentionDays(value as int);
      case 'system.autoCleanupPolicies':
        if (value is String && value.isNotEmpty) {
          settings.setAutoCleanupPoliciesRaw(value);
          unawaited(AutoCleanupBridge().sync(value));
        }
      case 'system.dnsLogMode':
        dataset.setDnsLogModeRaw('$value');
      case 'system.hideFromRecents':
        settings.setHideFromRecentsEnabled(value == true);
      case 'system.floatingLogEnabled':
        settings.setFloatingLogEnabled(value == true);
      case 'system.floatingLogPanelSize':
        settings.setFloatingLogPanelSize(value as int);
      case 'system.disableStartupUpdateCheck':
        settings.setDisableStartupUpdateCheck(value == true);
      case 'system.appLanguageMode':
        settings.setAppLanguageModeRaw('$value');
      case 'system.notificationPersistent':
        settings.setNotificationPersistent(value == true);
      case 'system.notificationSpeed':
        settings.setNotificationSpeed(value == true);
      case 'system.notificationStatsItems':
        settings.setNotificationStatsItems(_strings(value));
      case 'system.notificationTexts':
        final record = value as Map;
        settings.setNotificationTexts(
          running: '${record['running']}',
          stopped: '${record['stopped']}',
        );
      case 'system.domainRulesEnabled':
        dataset.setDomainRulesEnabled(value == true);
      case 'system.httpInspectionToggles':
        final record = value as Map;
        settings.setHttpInspectionToggles(
          http3: record['http3'] == true,
          encryptedDns: record['encryptedDns'] == true,
          addressRules: record['addressRules'] == true,
        );
      case 'system.blockResponseMode':
        dataset.setBlockResponseModeRaw('$value');
      case 'system.allowEditDefaultWhitelist':
        store.putBool(
          LegacySettings.uiContainer,
          'allow_edit_default_whitelist',
          value == true,
        );
      case 'system.dynamicBlockPolicy':
        final record = value as Map;
        dataset.setDynamicBlockPolicy(
          enabled: record['enabled'] == true,
          requestThreshold: record['requestThreshold'] as int? ?? 0,
          windowSeconds: record['windowSeconds'] as int? ?? 0,
          nxDurationSeconds: record['nxDomainDurationSeconds'] as int? ?? 0,
        );
      case 'system.trafficStats':
        final record = value as Map;
        final key = '${record['key']}';
        final raw = record['value'];
        if (raw is bool) {
          store.putBool(LegacySettings.uiContainer, key, raw);
        } else if (raw is int) {
          store.putInt(LegacySettings.uiContainer, key, raw);
        }
      case 'system.subscriptionAutoUpdateEnabled':
        dataset.setSubscriptionAutoUpdateEnabled(value == true);
      case 'system.subscriptionAutoUpdateIntervalHours':
        dataset.setSubscriptionAutoUpdateIntervalHours(value as int);
      case 'system.subscriptionAutoUpdateSchedule':
        final record = value as Map;
        dataset.setSubscriptionAutoUpdateScheduleRaw('${record['schedule']}');
        dataset.setSubscriptionAutoUpdateTimeMinutes(
          record['timeMinutes'] as int? ?? 0,
        );
        dataset.setSubscriptionAutoUpdateSinceMs(now.millisecondsSinceEpoch);
      default:
        debugPrint('backup import: unknown write ${write['field']}');
    }
  }

  Future<void> _applyOp(
    DatabaseExecutor db,
    Map op,
    Map<String, int> groupIds,
  ) async {
    switch ('${op['op']}') {
      case 'subsGroup':
        final id = await _insertGroup(
          db,
          name: '${op['name']}',
          enabled: op['autoUpdateEnabled'] != false,
          addedAt:
              op['addedAt'] as int? ?? DateTime.now().millisecondsSinceEpoch,
        );
        groupIds['${op['name']}'] = id;
      case 'subsMirror':
        await db.insert('mirror_template', {
          'name': op['name'],
          'template': op['template'],
          'addedAt': op['addedAt'],
        }, conflictAlgorithm: ConflictAlgorithm.ignore);
      case 'subsItem':
        final groupName = op['groupName'];
        await db.insert('subscription', {
          'url': '${op['url']}',
          'name': '${op['name']}',
          'sourceType': SubscriptionSourceType.fromStorage(
            op['sourceType'] as String?,
          ).storageValue,
          'kind': subscriptionRuleKind,
          'enabled': op['enabled'] != false ? 1 : 0,
          'ruleCount': op['ruleCount'] as int? ?? 0,
          'lastUpdated': op['lastUpdated'] as int? ?? 0,
          'addedAt': op['addedAt'] as int? ?? 0,
          'importState': SubscriptionImportState.ready.storageValue,
          'lastAttemptAt': 0,
          'consecutiveFailureCount': 0,
          'mirrorTemplate': op['mirrorTemplate'] as String?,
          'mirrorFallback': op['mirrorFallback'] != false ? 1 : 0,
          'groupId': groupName is String ? groupIds[groupName] : null,
        }, conflictAlgorithm: ConflictAlgorithm.ignore);
      case 'ruleInsert':
        await _insertDomainRule(
          db,
          '${op['table']}',
          op['row'] as Map<String, Object?>,
        );
      case 'rewriteInsert':
        await _insertRule(
          db,
          table: 'rewrite_rule',
          sourceTable: 'rewrite_rule_source',
          row: op['row'] as Map<String, Object?>,
        );
      case 'rewriteUpdate':
        await db.update(
          'rewrite_rule',
          {'targetValue': op['targetValue'], 'rawLine': op['rawLine']},
          where: 'id = ?',
          whereArgs: [op['id']],
        );
      case 'addressInsert':
        await _insertRule(
          db,
          table: 'go_url_rule',
          sourceTable: 'go_url_rule_source',
          row: op['row'] as Map<String, Object?>,
        );
      default:
        debugPrint('backup import: unknown op ${op['op']}');
    }
  }

  Future<int> _insertGroup(
    DatabaseExecutor db, {
    required String name,
    required bool enabled,
    required int addedAt,
  }) async {
    final existing = await db.query(
      'subscription_group',
      columns: ['id'],
      where: 'name = ? COLLATE NOCASE',
      whereArgs: [name],
      limit: 1,
    );
    if (existing.isNotEmpty) return existing.first['id']! as int;
    return db.insert('subscription_group', {
      'name': name,
      'autoUpdateEnabled': enabled ? 1 : 0,
      'addedAt': addedAt,
    });
  }

  Future<void> _insertDomainRule(
    DatabaseExecutor db,
    String table,
    Map<String, Object?> row,
  ) async {
    final clauses = <String>[];
    final args = <Object?>[];
    final identity = {
      'pattern': row['pattern'],
      'important': row['important'] ?? 0,
      'appScope': row['appScope'],
      'appInverted': row['appInverted'] ?? 0,
      'denyallow': row['denyallow'],
      'dnsType': row['dnsType'],
      'isRegex': row['isRegex'] ?? 0,
    };
    for (final entry in identity.entries) {
      if (entry.value == null) {
        clauses.add('${entry.key} IS NULL');
      } else {
        clauses.add('${entry.key} = ?');
        args.add(entry.value);
      }
    }
    final where = clauses.join(' AND ');
    final existing = await db.query(
      table,
      columns: ['id'],
      where: where,
      whereArgs: args,
      limit: 1,
    );
    final id = existing.isNotEmpty
        ? existing.first['id'] as int
        : await db.insert(
            table,
            row,
            conflictAlgorithm: ConflictAlgorithm.ignore,
          );
    if (id == 0) return;
    await _insertRuleSource(db, '${table}_source', id);
  }

  Future<void> _insertRule(
    DatabaseExecutor db, {
    required String table,
    required String sourceTable,
    required Map<String, Object?> row,
  }) async {
    final (where, args) = switch (table) {
      'rewrite_rule' => (
        'pattern = ? AND targetType = ? AND targetValue = ?',
        <Object?>[row['pattern'], row['targetType'], row['targetValue']],
      ),
      'go_url_rule' => (
        'pattern = ? AND kind = ?',
        <Object?>[row['pattern'], row['kind']],
      ),
      _ => ('0', const <Object?>[]),
    };
    final existing = await db.query(
      table,
      columns: ['id'],
      where: where,
      whereArgs: args,
      limit: 1,
    );
    final id = existing.isNotEmpty
        ? existing.first['id'] as int
        : await db.insert(
            table,
            row,
            conflictAlgorithm: ConflictAlgorithm.ignore,
          );
    if (id == 0) return;
    await _insertRuleSource(db, sourceTable, id);
  }

  Future<void> _insertRuleSource(
    DatabaseExecutor db,
    String table,
    Object? ruleId,
  ) => db.insert(table, {
    'ruleId': ruleId,
    'source': 'useradd',
    'enabled': 1,
  }, conflictAlgorithm: ConflictAlgorithm.ignore);

  static List<String> _strings(Object? value) => [
    if (value is List)
      for (final item in value)
        if (item is String) item,
  ];
}
