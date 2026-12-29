package com.haoze.diting.log

import android.database.sqlite.SQLiteDatabase
import com.haoze.diting.core.rule.StorageContract

internal object DatabaseSchemaRepair {
    private val logTables = listOf(
        "CREATE TABLE IF NOT EXISTS dns_log (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, timestamp INTEGER NOT NULL, queryName TEXT NOT NULL, queryType INTEGER NOT NULL, result TEXT NOT NULL, message TEXT, cached INTEGER NOT NULL, blockSubscriptionId INTEGER, packageName TEXT, clientIp TEXT NOT NULL DEFAULT '', clientName TEXT NOT NULL DEFAULT '', protocol TEXT NOT NULL DEFAULT '', upstreamProvider TEXT NOT NULL DEFAULT '', rcode TEXT NOT NULL DEFAULT '', cacheHit TEXT NOT NULL DEFAULT '', durationMs INTEGER NOT NULL DEFAULT 0, ttl INTEGER)",
        "CREATE TABLE IF NOT EXISTS dns_race_log (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, timestamp INTEGER NOT NULL, queryName TEXT NOT NULL, queryType INTEGER NOT NULL, strategy TEXT NOT NULL, providerCount INTEGER NOT NULL, success INTEGER NOT NULL, elapsedMs INTEGER NOT NULL, selectedProviderId TEXT, selectedProviderName TEXT, selectedElapsedMs INTEGER, winnerProviderId TEXT, winnerProviderName TEXT, winnerElapsedMs INTEGER, fallbackUsed INTEGER NOT NULL, fallbackSuccess INTEGER NOT NULL, message TEXT)",
        "CREATE TABLE IF NOT EXISTS bootstrap_log (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, timestamp INTEGER NOT NULL, ipId TEXT NOT NULL, ipName TEXT NOT NULL, ip TEXT NOT NULL, host TEXT NOT NULL, success INTEGER NOT NULL, elapsedMs INTEGER NOT NULL, fallbackUsed INTEGER NOT NULL, message TEXT)",
        "CREATE TABLE IF NOT EXISTS http_request_log (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, timestamp INTEGER NOT NULL, packageName TEXT NOT NULL, authority TEXT, protocol TEXT NOT NULL, outcome TEXT NOT NULL, matchedRule TEXT, blockSubscriptionId INTEGER)",
        "CREATE TABLE IF NOT EXISTS app_traffic_daily (date TEXT NOT NULL, package_name TEXT NOT NULL, app_name TEXT NOT NULL, tx_bytes INTEGER NOT NULL, rx_bytes INTEGER NOT NULL, updated_at INTEGER NOT NULL, PRIMARY KEY(date, package_name))",
        "CREATE TABLE IF NOT EXISTS app_traffic_hourly (date TEXT NOT NULL, hour INTEGER NOT NULL, package_name TEXT NOT NULL, app_name TEXT NOT NULL, tx_bytes INTEGER NOT NULL, rx_bytes INTEGER NOT NULL, updated_at INTEGER NOT NULL, PRIMARY KEY(date, hour, package_name))",
        "CREATE TABLE IF NOT EXISTS dns_cache (key TEXT NOT NULL, queryName TEXT NOT NULL, queryType INTEGER NOT NULL, queryClass INTEGER NOT NULL, createdAt INTEGER NOT NULL, expiresAt INTEGER NOT NULL, lastHitAt INTEGER, hitCount INTEGER NOT NULL DEFAULT 0, originalTtlSeconds INTEGER NOT NULL, ttlOffsets TEXT NOT NULL, response BLOB NOT NULL, responseSize INTEGER NOT NULL, PRIMARY KEY(key))",
    )

    private val automationTables = listOf(
        "CREATE TABLE IF NOT EXISTS automation_rule (id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, enabled INTEGER NOT NULL DEFAULT 1, priority INTEGER NOT NULL DEFAULT 100, match TEXT NOT NULL DEFAULT 'all', spec_json TEXT NOT NULL, last_run_at INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS automation_profile (id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, payload_json TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS automation_event (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, ts INTEGER NOT NULL, rule_id TEXT, event TEXT NOT NULL, outcome TEXT, detail_json TEXT)",
    )

    private val logIndexes = listOf(
        "CREATE INDEX IF NOT EXISTS index_dns_cache_expiresAt ON dns_cache (expiresAt)",
        "CREATE INDEX IF NOT EXISTS index_dns_cache_lastHitAt ON dns_cache (lastHitAt)",
        "CREATE INDEX IF NOT EXISTS index_dns_cache_lastHitAt_createdAt ON dns_cache (COALESCE(lastHitAt, createdAt))",
        "CREATE INDEX IF NOT EXISTS index_dns_cache_queryName ON dns_cache (queryName)",
        "CREATE INDEX IF NOT EXISTS index_dns_cache_queryType_expiresAt ON dns_cache (queryType, expiresAt)",
        "CREATE INDEX IF NOT EXISTS index_dns_log_timestamp ON dns_log (timestamp)",
        "CREATE INDEX IF NOT EXISTS index_dns_log_queryName ON dns_log (queryName)",
        "CREATE INDEX IF NOT EXISTS index_dns_log_packageName ON dns_log (packageName)",
        "CREATE INDEX IF NOT EXISTS index_dns_log_result_timestamp ON dns_log (result, timestamp)",
        "CREATE INDEX IF NOT EXISTS index_dns_log_result_cached_timestamp ON dns_log (result, cached, timestamp)",
        "CREATE INDEX IF NOT EXISTS index_dns_log_block_subscription_timestamp ON dns_log (blockSubscriptionId, timestamp)",
        "CREATE INDEX IF NOT EXISTS index_dns_log_clientIp_timestamp ON dns_log (clientIp, timestamp)",
        "CREATE INDEX IF NOT EXISTS index_dns_log_upstream_provider_timestamp ON dns_log (upstreamProvider, timestamp)",
        "CREATE INDEX IF NOT EXISTS index_dns_race_log_timestamp ON dns_race_log (timestamp)",
        "CREATE INDEX IF NOT EXISTS index_dns_race_log_strategy_timestamp ON dns_race_log (strategy, timestamp)",
        "CREATE INDEX IF NOT EXISTS index_dns_race_log_selected_timestamp ON dns_race_log (selectedProviderId, timestamp)",
        "CREATE INDEX IF NOT EXISTS index_dns_race_log_winner_timestamp ON dns_race_log (winnerProviderId, timestamp)",
        "CREATE INDEX IF NOT EXISTS index_bootstrap_log_timestamp ON bootstrap_log (timestamp)",
        "CREATE INDEX IF NOT EXISTS index_bootstrap_log_ip_timestamp ON bootstrap_log (ipId, timestamp)",
        "CREATE INDEX IF NOT EXISTS index_bootstrap_log_success_timestamp ON bootstrap_log (success, timestamp)",
        "CREATE INDEX IF NOT EXISTS index_http_request_log_timestamp ON http_request_log (timestamp)",
        "CREATE INDEX IF NOT EXISTS index_http_request_log_authority ON http_request_log (authority)",
        "CREATE INDEX IF NOT EXISTS index_http_request_log_outcome_timestamp ON http_request_log (outcome, timestamp)",
        "CREATE INDEX IF NOT EXISTS index_http_request_log_block_subscription_timestamp ON http_request_log (blockSubscriptionId, timestamp)",
        "CREATE INDEX IF NOT EXISTS index_app_traffic_daily_date ON app_traffic_daily (date)",
        "CREATE INDEX IF NOT EXISTS index_app_traffic_daily_package_name ON app_traffic_daily (package_name)",
        "CREATE INDEX IF NOT EXISTS index_app_traffic_hourly_date ON app_traffic_hourly (date)",
        "CREATE INDEX IF NOT EXISTS index_app_traffic_hourly_package_name ON app_traffic_hourly (package_name)",
    )

    private val automationIndexes = listOf(
        "CREATE INDEX IF NOT EXISTS index_automation_rule_enabled_priority ON automation_rule (enabled, priority)",
        "CREATE INDEX IF NOT EXISTS index_automation_event_ts ON automation_event (ts)",
        "CREATE INDEX IF NOT EXISTS index_automation_event_rule_id_ts ON automation_event (rule_id, ts)",
    )

    private val ruleSnapshotTables = listOf(
        "CREATE TABLE IF NOT EXISTS rule_snapshot_version (id INTEGER PRIMARY KEY CHECK (id = 1), version INTEGER NOT NULL)",
        "INSERT OR IGNORE INTO rule_snapshot_version (id, version) VALUES (1, 0)",
    )

    private val ruleSnapshotTrackedTables = listOf(
        "block_rule",
        "block_rule_source",
        "allow_rule",
        "allow_rule_source",
        "rewrite_rule",
        "rewrite_rule_source",
    )

    private const val RULE_SPECIAL_CONDITION =
        "isWildcard = 1 OR instr(pattern, '*') > 0 OR appScope IS NOT NULL OR " +
            "appInverted = 1 OR isRegex = 1 OR denyallow IS NOT NULL OR dnsType IS NOT NULL"

    private fun ruleSnapshotTriggers(tables: Set<String>): List<String> =
        ruleSnapshotTrackedTables.filter { it in tables }.flatMap { table ->
            listOf("INSERT", "UPDATE", "DELETE").map { operation ->
                "CREATE TRIGGER IF NOT EXISTS rule_snapshot_version_${table}_${operation.lowercase()} " +
                    "AFTER $operation ON $table BEGIN " +
                    "UPDATE rule_snapshot_version SET version = version + 1 WHERE id = 1; END"
            }
        }

    private fun ruleSpecialIndexes(tables: Set<String>): List<String> =
        listOf("block_rule", "allow_rule")
            .filter { it in tables }
            .map { table ->
                "CREATE INDEX IF NOT EXISTS index_${table}_special ON $table (id) " +
                    "WHERE $RULE_SPECIAL_CONDITION"
            }

    fun repair(db: SQLiteDatabase, name: String) {
        if (db.version < 7) return
        if (name == StorageContract.NORMAL_RULES ||
            name == StorageContract.EXPRESS_RULES ||
            name == StorageContract.SERVER_RULES
        ) {
            repairRuleSnapshot(db)
            return
        }
        val statements = when (name) {
            StorageContract.NORMAL_LOGS, StorageContract.EXPRESS_LOGS,
            StorageContract.SERVER_LOGS -> logTables + logIndexes
            StorageContract.GLOBAL -> automationTables + automationIndexes
            else -> return
        }
        db.beginTransaction()
        try {
            statements.forEach(db::execSQL)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun repairRuleSnapshot(db: SQLiteDatabase) {
        val ready = db.rawQuery(
            "SELECT COUNT(*) FROM sqlite_master WHERE " +
                "(type = 'table' AND name = 'rule_snapshot_version') OR " +
                "(type = 'trigger' AND name = 'rule_snapshot_version_block_rule_insert') OR " +
                "(type = 'index' AND name = 'index_block_rule_special')",
            null,
        ).use { it.moveToFirst() && it.getInt(0) >= 3 }
        if (ready) return
        val tables = db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name IN " +
                "('block_rule','block_rule_source','allow_rule','allow_rule_source'," +
                "'rewrite_rule','rewrite_rule_source')",
            null,
        ).use { cursor ->
            val names = HashSet<String>()
            while (cursor.moveToNext()) names.add(cursor.getString(0))
            names
        }
        db.beginTransaction()
        try {
            (
                ruleSnapshotTables +
                    ruleSnapshotTriggers(tables) +
                    ruleSpecialIndexes(tables)
                ).forEach(db::execSQL)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
