library;

import 'package:diting_android/data/db/storage_contract.dart';

abstract final class DatabaseSchema {
  static final RegExp _schemaObjectName = RegExp(
    r'CREATE\s+(?:UNIQUE\s+)?(?:TABLE|INDEX|TRIGGER)\s+'
    r'(?:IF\s+NOT\s+EXISTS\s+)?`?([A-Za-z_][A-Za-z0-9_]*)`?',
    caseSensitive: false,
  );

  static String? objectNameFor(String statement) =>
      _schemaObjectName.firstMatch(statement)?.group(1);

  static List<String> statementsFor(DatabaseKind kind) => switch (kind) {
    DatabaseKind.normalRules ||
    DatabaseKind.expressRules ||
    DatabaseKind.serverRules => [
      ..._ruleSchemaStatements,
      ..._subscriptionTables,
      _ruleVersion,
      ..._ruleIndexes,
      ..._subscriptionIndexes,
      _ruleVersionIndex,
    ],
    DatabaseKind.normalLogs ||
    DatabaseKind.expressLogs ||
    DatabaseKind.serverLogs => [
      ..._logTables,
      _httpRequestLog,
      ..._httpRequestLogIndexes,
      _appTrafficDaily,
      ..._appTrafficDailyIndexes,
      _appTrafficHourly,
      ..._appTrafficHourlyIndexes,
      ..._logIndexes,
    ],
    DatabaseKind.global => [..._automationTables, ..._automationIndexes],
  };

  static Set<String> tableNamesFor(DatabaseKind kind) => switch (kind) {
    DatabaseKind.normalRules ||
    DatabaseKind.expressRules ||
    DatabaseKind.serverRules => {
      ...ruleTableNames,
      ...subscriptionTableNames,
      ruleVersionTableName,
    },
    DatabaseKind.normalLogs ||
    DatabaseKind.expressLogs ||
    DatabaseKind.serverLogs => {...logTableNames, ...httpTrafficTableNames},
    DatabaseKind.global => {...automationTableNames},
  };

  static const _blockRule = '''
CREATE TABLE `block_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pattern` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `groupName` TEXT, `important` INTEGER NOT NULL, `appScope` TEXT, `appInverted` INTEGER NOT NULL, `isWildcard` INTEGER NOT NULL, `denyallow` TEXT, `isRegex` INTEGER NOT NULL, `dnsType` TEXT)''';

  static const _blockRuleSource = '''
CREATE TABLE `block_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`), FOREIGN KEY(`ruleId`) REFERENCES `block_rule`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )''';

  static const _allowRule = '''
CREATE TABLE `allow_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pattern` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `groupName` TEXT, `appScope` TEXT, `appInverted` INTEGER NOT NULL, `isWildcard` INTEGER NOT NULL, `important` INTEGER NOT NULL, `denyallow` TEXT, `isRegex` INTEGER NOT NULL, `dnsType` TEXT)''';

  static const _allowRuleSource = '''
CREATE TABLE `allow_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`), FOREIGN KEY(`ruleId`) REFERENCES `allow_rule`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )''';

  static const _rewriteRule = '''
CREATE TABLE `rewrite_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pattern` TEXT NOT NULL, `targetType` TEXT NOT NULL, `targetValue` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL)''';

  static const _rewriteRuleSource = '''
CREATE TABLE `rewrite_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`), FOREIGN KEY(`ruleId`) REFERENCES `rewrite_rule`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )''';

  static const _goUrlRule = '''
CREATE TABLE `go_url_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pattern` TEXT NOT NULL, `kind` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL)''';

  static const _goUrlRuleSource = '''
CREATE TABLE `go_url_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`), FOREIGN KEY(`ruleId`) REFERENCES `go_url_rule`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )''';

  static const _cosmeticRule = '''
CREATE TABLE `cosmetic_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `domain` TEXT NOT NULL, `selector` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `isException` INTEGER NOT NULL)''';

  static const _cosmeticRuleSource = '''
CREATE TABLE `cosmetic_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`))''';

  static const _scriptletRule = '''
CREATE TABLE `scriptlet_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `domain` TEXT NOT NULL, `name` TEXT NOT NULL, `argsJson` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `isException` INTEGER NOT NULL)''';

  static const _scriptletRuleSource = '''
CREATE TABLE `scriptlet_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`))''';

  static const _removeParamRule = '''
CREATE TABLE `remove_param_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pattern` TEXT NOT NULL, `param` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL)''';

  static const _removeParamRuleSource = '''
CREATE TABLE `remove_param_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`))''';

  static const _ipRule = '''
CREATE TABLE `ip_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `cidr` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `isAllow` INTEGER NOT NULL)''';

  static const _ipRuleSource = '''
CREATE TABLE `ip_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`))''';

  static const _mirrorTemplate = '''
CREATE TABLE `mirror_template` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `template` TEXT NOT NULL, `addedAt` INTEGER NOT NULL)''';

  static const _ruleListState = '''
CREATE TABLE `rule_list_cache_state` (`id` INTEGER PRIMARY KEY CHECK (`id` = 1), `instance` INTEGER NOT NULL)''';

  static const _ruleListDirty = '''
CREATE TABLE `rule_list_cache_dirty` (`id` INTEGER PRIMARY KEY)''';

  static const _ruleListStateSeed =
      'INSERT OR IGNORE INTO `rule_list_cache_state` (`id`, `instance`) '
      'VALUES (1, random())';

  static const _ruleListStateTrackedTables = <String>[
    'block_rule',
    'block_rule_source',
    'allow_rule',
    'allow_rule_source',
    'rewrite_rule',
    'rewrite_rule_source',
  ];

  static final List<String> _ruleListStateTriggers = [
    for (final table in _ruleListStateTrackedTables)
      for (final operation in const ['INSERT', 'UPDATE', 'DELETE'])
        'CREATE TRIGGER IF NOT EXISTS '
            '`rule_list_cache_state_${table}_${operation.toLowerCase()}` '
            'AFTER $operation ON `$table` BEGIN '
            'INSERT OR IGNORE INTO `rule_list_cache_dirty` (`id`) VALUES (1); END',
  ];

  static const _ruleSnapshotVersion = '''
CREATE TABLE `rule_snapshot_version` (`id` INTEGER PRIMARY KEY CHECK (`id` = 1), `version` INTEGER NOT NULL)''';

  static const _ruleSnapshotVersionSeed =
      'INSERT OR IGNORE INTO `rule_snapshot_version` (`id`, `version`) '
      'VALUES (1, 0)';

  static final List<String> _ruleSnapshotVersionTriggers = [
    for (final table in _ruleListStateTrackedTables)
      for (final operation in const ['INSERT', 'UPDATE', 'DELETE'])
        'CREATE TRIGGER IF NOT EXISTS '
            '`rule_snapshot_version_${table}_${operation.toLowerCase()}` '
            'AFTER $operation ON `$table` BEGIN '
            'UPDATE `rule_snapshot_version` SET `version` = `version` + 1 '
            'WHERE `id` = 1; END',
  ];

  static const _ruleTables = <String>[
    _blockRule,
    _blockRuleSource,
    _allowRule,
    _allowRuleSource,
    _rewriteRule,
    _rewriteRuleSource,
    _goUrlRule,
    _goUrlRuleSource,
    _cosmeticRule,
    _cosmeticRuleSource,
    _scriptletRule,
    _scriptletRuleSource,
    _removeParamRule,
    _removeParamRuleSource,
    _ipRule,
    _ipRuleSource,
    _mirrorTemplate,
    _ruleListState,
    _ruleListDirty,
    _ruleListStateSeed,
    _ruleSnapshotVersion,
    _ruleSnapshotVersionSeed,
  ];

  static final List<String> _ruleSchemaStatements = [
    ..._ruleTables,
    ..._ruleListStateTriggers,
    ..._ruleSnapshotVersionTriggers,
  ];

  static const ruleTableNames = <String>[
    'block_rule',
    'block_rule_source',
    'allow_rule',
    'allow_rule_source',
    'rewrite_rule',
    'rewrite_rule_source',
    'go_url_rule',
    'go_url_rule_source',
    'cosmetic_rule',
    'cosmetic_rule_source',
    'scriptlet_rule',
    'scriptlet_rule_source',
    'remove_param_rule',
    'remove_param_rule_source',
    'ip_rule',
    'ip_rule_source',
    'mirror_template',
    'rule_list_cache_state',
    'rule_list_cache_dirty',
    'rule_snapshot_version',
  ];

  static const subscriptionTableNames = <String>[
    'subscription',
    'subscription_group',
    'subscription_auto_update_item',
  ];

  static const logTableNames = <String>[
    'dns_cache',
    'dns_log',
    'dns_race_log',
    'bootstrap_log',
  ];

  static const httpTrafficTableNames = <String>[
    'http_request_log',
    'app_traffic_daily',
    'app_traffic_hourly',
  ];

  static const automationTableNames = <String>[
    'automation_rule',
    'automation_profile',
    'automation_event',
  ];

  static const ruleVersionTableName = 'rule_version';

  static const _subscription = '''
CREATE TABLE `subscription` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `url` TEXT NOT NULL, `name` TEXT NOT NULL, `sourceType` TEXT NOT NULL, `kind` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `ruleCount` INTEGER NOT NULL, `lastUpdated` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, `importState` TEXT NOT NULL, `importError` TEXT, `httpEtag` TEXT, `httpLastModified` TEXT, `ruleSetHash` TEXT, `lastAttemptAt` INTEGER NOT NULL, `consecutiveFailureCount` INTEGER NOT NULL, `mirrorTemplate` TEXT, `mirrorFallback` INTEGER NOT NULL, `groupId` INTEGER)''';

  static const _subscriptionGroup = '''
CREATE TABLE `subscription_group` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `autoUpdateEnabled` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL)''';

  static const _subscriptionAutoUpdateItem = '''
CREATE TABLE `subscription_auto_update_item` (`batchId` TEXT NOT NULL, `subscriptionId` INTEGER NOT NULL, `status` TEXT NOT NULL, `changed` INTEGER NOT NULL, `ruleCount` INTEGER NOT NULL, PRIMARY KEY(`batchId`, `subscriptionId`), FOREIGN KEY(`subscriptionId`) REFERENCES `subscription`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )''';

  static const _subscriptionTables = <String>[
    _subscription,
    _subscriptionGroup,
    _subscriptionAutoUpdateItem,
  ];

  static const _ruleVersion = '''
CREATE TABLE `rule_version` (`id` INTEGER PRIMARY KEY AUTOINCREMENT, `group_id` TEXT NOT NULL, `hash` TEXT NOT NULL, `rule_count` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `rules_json` TEXT NOT NULL)''';

  static const _dnsCache = '''
CREATE TABLE `dns_cache` (`key` TEXT NOT NULL, `queryName` TEXT NOT NULL, `queryType` INTEGER NOT NULL, `queryClass` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, `lastHitAt` INTEGER, `hitCount` INTEGER NOT NULL DEFAULT 0, `originalTtlSeconds` INTEGER NOT NULL, `ttlOffsets` TEXT NOT NULL, `response` BLOB NOT NULL, `responseSize` INTEGER NOT NULL, PRIMARY KEY(`key`))''';

  static const _dnsLog = '''
CREATE TABLE `dns_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `queryName` TEXT NOT NULL, `queryType` INTEGER NOT NULL, `result` TEXT NOT NULL, `message` TEXT, `cached` INTEGER NOT NULL, `blockSubscriptionId` INTEGER, `packageName` TEXT, `clientIp` TEXT NOT NULL DEFAULT '', `clientName` TEXT NOT NULL DEFAULT '', `protocol` TEXT NOT NULL DEFAULT '', `upstreamProvider` TEXT NOT NULL DEFAULT '', `rcode` TEXT NOT NULL DEFAULT '', `cacheHit` TEXT NOT NULL DEFAULT '', `durationMs` INTEGER NOT NULL DEFAULT 0, `ttl` INTEGER)''';

  static const _raceLog = '''
CREATE TABLE `dns_race_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `queryName` TEXT NOT NULL, `queryType` INTEGER NOT NULL, `strategy` TEXT NOT NULL, `providerCount` INTEGER NOT NULL, `success` INTEGER NOT NULL, `elapsedMs` INTEGER NOT NULL, `selectedProviderId` TEXT, `selectedProviderName` TEXT, `selectedElapsedMs` INTEGER, `winnerProviderId` TEXT, `winnerProviderName` TEXT, `winnerElapsedMs` INTEGER, `fallbackUsed` INTEGER NOT NULL, `fallbackSuccess` INTEGER NOT NULL, `message` TEXT)''';

  static const _bootstrapLog = '''
CREATE TABLE `bootstrap_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `ipId` TEXT NOT NULL, `ipName` TEXT NOT NULL, `ip` TEXT NOT NULL, `host` TEXT NOT NULL, `success` INTEGER NOT NULL, `elapsedMs` INTEGER NOT NULL, `fallbackUsed` INTEGER NOT NULL, `message` TEXT)''';

  static const _logTables = <String>[
    _dnsCache,
    _dnsLog,
    _raceLog,
    _bootstrapLog,
  ];

  static const _httpRequestLog = '''
CREATE TABLE `http_request_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `timestamp` INTEGER NOT NULL, `packageName` TEXT NOT NULL, `authority` TEXT, `protocol` TEXT NOT NULL, `outcome` TEXT NOT NULL, `matchedRule` TEXT, `blockSubscriptionId` INTEGER)''';

  static const _appTrafficDaily = '''
CREATE TABLE `app_traffic_daily` (`date` TEXT NOT NULL, `package_name` TEXT NOT NULL, `app_name` TEXT NOT NULL, `tx_bytes` INTEGER NOT NULL, `rx_bytes` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`date`, `package_name`))''';

  static const _appTrafficHourly = '''
CREATE TABLE `app_traffic_hourly` (`date` TEXT NOT NULL, `hour` INTEGER NOT NULL, `package_name` TEXT NOT NULL, `app_name` TEXT NOT NULL, `tx_bytes` INTEGER NOT NULL, `rx_bytes` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`date`, `hour`, `package_name`))''';

  static const _ruleIndexes = <String>[
    'CREATE INDEX `index_block_rule_appScope` ON `block_rule` (`appScope`)',
    'CREATE UNIQUE INDEX `index_block_rule_pattern_important_appScope_appInverted_denyallow_dnsType_isRegex` ON `block_rule` (`pattern`, `important`, `appScope`, `appInverted`, `denyallow`, `dnsType`, `isRegex`)',
    "CREATE INDEX `index_block_rule_special` ON `block_rule` (`id`) WHERE `isWildcard` = 1 OR instr(`pattern`, '*') > 0 OR `appScope` IS NOT NULL OR `appInverted` = 1 OR `isRegex` = 1 OR `denyallow` IS NOT NULL OR `dnsType` IS NOT NULL",
    'CREATE INDEX `index_block_rule_source_source` ON `block_rule_source` (`source`)',
    'CREATE INDEX `index_allow_rule_appScope` ON `allow_rule` (`appScope`)',
    'CREATE UNIQUE INDEX `index_allow_rule_pattern_important_appScope_appInverted_denyallow_dnsType_isRegex` ON `allow_rule` (`pattern`, `important`, `appScope`, `appInverted`, `denyallow`, `dnsType`, `isRegex`)',
    "CREATE INDEX `index_allow_rule_special` ON `allow_rule` (`id`) WHERE `isWildcard` = 1 OR instr(`pattern`, '*') > 0 OR `appScope` IS NOT NULL OR `appInverted` = 1 OR `isRegex` = 1 OR `denyallow` IS NOT NULL OR `dnsType` IS NOT NULL",
    'CREATE INDEX `index_allow_rule_source_source` ON `allow_rule_source` (`source`)',
    'CREATE UNIQUE INDEX `index_rewrite_rule_pattern_targetType_targetValue` ON `rewrite_rule` (`pattern`, `targetType`, `targetValue`)',
    'CREATE INDEX `index_rewrite_rule_source_source` ON `rewrite_rule_source` (`source`)',
    'CREATE UNIQUE INDEX `index_go_url_rule_pattern_kind` ON `go_url_rule` (`pattern`, `kind`)',
    'CREATE INDEX `index_go_url_rule_source_source` ON `go_url_rule_source` (`source`)',
    'CREATE UNIQUE INDEX `index_cosmetic_rule_domain_selector_isException` ON `cosmetic_rule` (`domain`, `selector`, `isException`)',
    'CREATE INDEX `index_cosmetic_rule_source_source` ON `cosmetic_rule_source` (`source`)',
    'CREATE UNIQUE INDEX `index_scriptlet_rule_domain_name_argsJson_isException` ON `scriptlet_rule` (`domain`, `name`, `argsJson`, `isException`)',
    'CREATE INDEX `index_scriptlet_rule_source_source` ON `scriptlet_rule_source` (`source`)',
    'CREATE UNIQUE INDEX `index_remove_param_rule_pattern_param` ON `remove_param_rule` (`pattern`, `param`)',
    'CREATE INDEX `index_remove_param_rule_source_source` ON `remove_param_rule_source` (`source`)',
    'CREATE UNIQUE INDEX `index_ip_rule_cidr_isAllow` ON `ip_rule` (`cidr`, `isAllow`)',
    'CREATE INDEX `index_ip_rule_source_source` ON `ip_rule_source` (`source`)',
    'CREATE UNIQUE INDEX `index_mirror_template_name` ON `mirror_template` (`name`)',
  ];

  static const _subscriptionIndexes = <String>[
    'CREATE UNIQUE INDEX `index_subscription_url` ON `subscription` (`url`)',
    'CREATE INDEX `index_subscription_groupId` ON `subscription` (`groupId`)',
    'CREATE UNIQUE INDEX `index_subscription_group_name` ON `subscription_group` (`name`)',
    'CREATE INDEX `index_subscription_auto_update_item_batchId_status` ON `subscription_auto_update_item` (`batchId`, `status`)',
    'CREATE INDEX `index_subscription_auto_update_item_subscriptionId` ON `subscription_auto_update_item` (`subscriptionId`)',
  ];

  static const _ruleVersionIndex =
      'CREATE INDEX `index_rule_version_group` ON `rule_version` (`group_id`, `created_at` DESC)';

  static const _logIndexes = <String>[
    'CREATE INDEX `index_dns_cache_expiresAt` ON `dns_cache` (`expiresAt`)',
    'CREATE INDEX `index_dns_cache_lastHitAt` ON `dns_cache` (`lastHitAt`)',
    'CREATE INDEX `index_dns_cache_lastHitAt_createdAt` ON `dns_cache` (COALESCE(`lastHitAt`, `createdAt`))',
    'CREATE INDEX `index_dns_cache_queryName` ON `dns_cache` (`queryName`)',
    'CREATE INDEX `index_dns_cache_queryType_expiresAt` ON `dns_cache` (`queryType`, `expiresAt`)',
    'CREATE INDEX `index_dns_log_timestamp` ON `dns_log` (`timestamp`)',
    'CREATE INDEX `index_dns_log_queryName` ON `dns_log` (`queryName`)',
    'CREATE INDEX `index_dns_log_packageName` ON `dns_log` (`packageName`)',
    'CREATE INDEX `index_dns_log_result_timestamp` ON `dns_log` (`result`, `timestamp`)',
    'CREATE INDEX `index_dns_log_result_cached_timestamp` ON `dns_log` (`result`, `cached`, `timestamp`)',
    'CREATE INDEX `index_dns_log_block_subscription_timestamp` ON `dns_log` (`blockSubscriptionId`, `timestamp`)',
    'CREATE INDEX `index_dns_log_clientIp_timestamp` ON `dns_log` (`clientIp`, `timestamp`)',
    'CREATE INDEX `index_dns_log_upstream_provider_timestamp` ON `dns_log` (`upstreamProvider`, `timestamp`)',
    'CREATE INDEX `index_dns_race_log_timestamp` ON `dns_race_log` (`timestamp`)',
    'CREATE INDEX `index_dns_race_log_strategy_timestamp` ON `dns_race_log` (`strategy`, `timestamp`)',
    'CREATE INDEX `index_dns_race_log_selected_timestamp` ON `dns_race_log` (`selectedProviderId`, `timestamp`)',
    'CREATE INDEX `index_dns_race_log_winner_timestamp` ON `dns_race_log` (`winnerProviderId`, `timestamp`)',
    'CREATE INDEX `index_bootstrap_log_timestamp` ON `bootstrap_log` (`timestamp`)',
    'CREATE INDEX `index_bootstrap_log_ip_timestamp` ON `bootstrap_log` (`ipId`, `timestamp`)',
    'CREATE INDEX `index_bootstrap_log_success_timestamp` ON `bootstrap_log` (`success`, `timestamp`)',
  ];

  static const _httpRequestLogIndexes = <String>[
    'CREATE INDEX `index_http_request_log_timestamp` ON `http_request_log` (`timestamp`)',
    'CREATE INDEX `index_http_request_log_packageName` ON `http_request_log` (`packageName`)',
    'CREATE INDEX `index_http_request_log_authority` ON `http_request_log` (`authority`)',
    'CREATE INDEX `index_http_request_log_outcome_timestamp` ON `http_request_log` (`outcome`, `timestamp`)',
    'CREATE INDEX `index_http_request_log_block_subscription_timestamp` ON `http_request_log` (`blockSubscriptionId`, `timestamp`)',
  ];

  static const _appTrafficDailyIndexes = <String>[
    'CREATE INDEX `index_app_traffic_daily_date` ON `app_traffic_daily` (`date`)',
    'CREATE INDEX `index_app_traffic_daily_package_name` ON `app_traffic_daily` (`package_name`)',
  ];

  static const _appTrafficHourlyIndexes = <String>[
    'CREATE INDEX `index_app_traffic_hourly_date` ON `app_traffic_hourly` (`date`)',
    'CREATE INDEX `index_app_traffic_hourly_package_name` ON `app_traffic_hourly` (`package_name`)',
  ];

  static const _automationRule = '''
CREATE TABLE `automation_rule` (`id` TEXT PRIMARY KEY NOT NULL, `name` TEXT NOT NULL, `enabled` INTEGER NOT NULL DEFAULT 1, `priority` INTEGER NOT NULL DEFAULT 100, `match` TEXT NOT NULL DEFAULT 'all', `spec_json` TEXT NOT NULL, `last_run_at` INTEGER NOT NULL DEFAULT 0, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL)''';

  static const _automationProfile = '''
CREATE TABLE `automation_profile` (`id` TEXT PRIMARY KEY NOT NULL, `name` TEXT NOT NULL, `payload_json` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL)''';

  static const _automationEvent = '''
CREATE TABLE `automation_event` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `ts` INTEGER NOT NULL, `rule_id` TEXT, `event` TEXT NOT NULL, `outcome` TEXT, `detail_json` TEXT)''';

  static const _automationTables = <String>[
    _automationRule,
    _automationProfile,
    _automationEvent,
  ];

  static const _automationIndexes = <String>[
    'CREATE INDEX `index_automation_rule_enabled_priority` ON `automation_rule` (`enabled`, `priority`)',
    'CREATE INDEX `index_automation_event_ts` ON `automation_event` (`ts`)',
    'CREATE INDEX `index_automation_event_rule_id_ts` ON `automation_event` (`rule_id`, `ts`)',
  ];
}
