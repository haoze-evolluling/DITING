package com.haoze.diting.core.rule

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.haoze.diting.log.AppDatabase
import java.util.Collections
import java.util.WeakHashMap

data class EnabledRule(
    val pattern: String,
    val source: String,
    val important: Boolean = false,
    val appScope: String? = null,
    val appInverted: Boolean = false,
    val isWildcard: Boolean = false,
    val denyallow: String? = null,
    val isRegex: Boolean = false,
    val dnsType: String? = null,
)

data class CosmeticRecord(
    val domain: String,
    val selector: String,
    val isException: Boolean,
)

data class RemoveParamRecord(
    val pattern: String,
    val param: String,
)

data class IpRecord(
    val cidr: String,
    val isAllow: Boolean,
)

data class ScriptletRecord(
    val domain: String,
    val name: String,
    val argsJson: String,
    val isException: Boolean,
)

data class EnabledRuleKeyset(
    val id: Long,
    val pattern: String,
    val source: String,
    val important: Boolean,
    val appScope: String?,
    val appInverted: Boolean,
    val isWildcard: Boolean,
    val denyallow: String?,
    val isRegex: Boolean,
    val dnsType: String?,
) {
    fun toEnabledRule() = EnabledRule(
        pattern, source, important, appScope, appInverted, isWildcard, denyallow, isRegex, dnsType
    )
}

class RuleSnapshotDao private constructor(private val db: SQLiteDatabase) {

    fun forEachSubscriptionRulePage(kind: RuleKind, important: Boolean? = null, action: (EnabledRule) -> Unit) {
        val ruleTable = kind.ruleTable
        val sourceTable = kind.sourceTable
        val importantClause = if (kind == RuleKind.BLOCK && important != null) " AND r.important = ${if (important) 1 else 0}" else ""
        var lastId = 0L
        while (true) {
            val page = mutableListOf<EnabledRuleKeyset>()
            db.rawQuery(
                "SELECT r.id AS id, r.pattern, MIN(s.source) AS source, r.important AS important, " +
                    "r.appScope AS appScope, r.appInverted AS appInverted, r.isWildcard AS isWildcard, " +
                    "r.denyallow AS denyallow, r.isRegex AS isRegex, r.dnsType AS dnsType FROM $ruleTable r " +
                    "JOIN $sourceTable s ON s.ruleId = r.id " +
                    "WHERE r.id > ? AND r.enabled = 1 AND s.enabled = 1 AND s.source GLOB 'sub_*'$importantClause " +
                    "GROUP BY r.id, r.pattern, r.important, r.appScope, r.appInverted, r.isWildcard, r.denyallow, r.isRegex, r.dnsType " +
                    "ORDER BY r.id LIMIT $PAGE_SIZE",
                arrayOf(lastId.toString()),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    page += EnabledRuleKeyset(
                        id = cursor.getLong(0),
                        pattern = cursor.getString(1),
                        source = cursor.getString(2),
                        important = cursor.getInt(3) != 0,
                        appScope = cursor.getString(4),
                        appInverted = cursor.getInt(5) != 0,
                        isWildcard = cursor.getInt(6) != 0,
                        denyallow = cursor.getString(7),
                        isRegex = cursor.getInt(8) != 0,
                        dnsType = cursor.getString(9),
                    )
                }
            }
            if (page.isEmpty()) return
            page.forEach { action(it.toEnabledRule()) }
            lastId = page.last().id
        }
    }

    fun enabledCustomRules(kind: RuleKind): List<EnabledRule> =
        queryRules(
            RULE_COLUMNS + "${kind.ruleTable} r " +
                "JOIN ${kind.sourceTable} s ON s.ruleId = r.id " +
                "WHERE r.enabled = 1 AND s.enabled = 1 AND s.source NOT GLOB 'sub_*' AND s.source NOT GLOB 'staging_sub_*'" +
                GROUP_BY_RULE
        )

    fun enabledSpecialSubscriptionRules(kind: RuleKind): List<EnabledRule> =
        queryRules(
            RULE_COLUMNS + "${kind.ruleTable} r " +
                "JOIN ${kind.sourceTable} s ON s.ruleId = r.id " +
                "WHERE r.enabled = 1 AND s.enabled = 1 AND s.source GLOB 'sub_*' " +
                "AND (r.isWildcard = 1 OR r.pattern LIKE '%*%' OR r.appScope IS NOT NULL OR r.appInverted = 1 OR r.isRegex = 1 OR r.denyallow IS NOT NULL OR r.dnsType IS NOT NULL)" +
                GROUP_BY_RULE
        )

    private fun queryRules(sql: String): List<EnabledRule> = db.rawQuery(sql, null).use { cursor ->
        val result = ArrayList<EnabledRule>()
        while (cursor.moveToNext()) {
            result += EnabledRule(
                pattern = cursor.getString(0),
                source = cursor.getString(1),
                important = cursor.getInt(2) != 0,
                appScope = cursor.getString(3),
                appInverted = cursor.getInt(4) != 0,
                isWildcard = cursor.getInt(5) != 0,
                denyallow = cursor.getString(6),
                isRegex = cursor.getInt(7) != 0,
                dnsType = cursor.getString(8),
            )
        }
        result
    }

    fun cosmeticRules(): List<CosmeticRecord> {
        if (!AppDatabase.hasTable(db, "cosmetic_rule")) return emptyList()
        return queryCosmeticRules()
    }

    private fun queryCosmeticRules(): List<CosmeticRecord> = db.rawQuery(
        "SELECT r.domain, r.selector, r.isException FROM cosmetic_rule r " +
            "JOIN cosmetic_rule_source s ON s.ruleId = r.id " +
            "WHERE r.enabled = 1 AND s.enabled = 1 AND s.source NOT GLOB 'staging_sub_*' " +
            "GROUP BY r.domain, r.selector, r.isException ORDER BY r.id",
        null,
    ).use { cursor ->
        val result = ArrayList<CosmeticRecord>()
        while (cursor.moveToNext()) {
            val domain = cursor.getString(0)?.trim().orEmpty()
            val selector = cursor.getString(1)?.trim().orEmpty()
            if (selector.isNotEmpty()) {
                result += CosmeticRecord(domain, selector, cursor.getInt(2) != 0)
            }
        }
        result
    }

    fun scriptletRules(): List<ScriptletRecord> {
        if (!AppDatabase.hasTable(db, "scriptlet_rule")) return emptyList()
        return queryScriptletRules()
    }

    private fun queryScriptletRules(): List<ScriptletRecord> = db.rawQuery(
        "SELECT r.domain, r.name, r.argsJson, r.isException FROM scriptlet_rule r " +
            "JOIN scriptlet_rule_source s ON s.ruleId = r.id " +
            "WHERE r.enabled = 1 AND s.enabled = 1 AND s.source NOT GLOB 'staging_sub_*' " +
            "GROUP BY r.domain, r.name, r.argsJson, r.isException ORDER BY r.id",
        null,
    ).use { cursor ->
        val result = ArrayList<ScriptletRecord>()
        while (cursor.moveToNext()) {
            val name = cursor.getString(1)?.trim().orEmpty()
            if (name.isEmpty() && cursor.getInt(3) == 0) continue
            result += ScriptletRecord(
                domain = cursor.getString(0)?.trim().orEmpty(),
                name = name,
                argsJson = cursor.getString(2)?.trim().orEmpty().ifEmpty { "[]" },
                isException = cursor.getInt(3) != 0,
            )
        }
        result
    }

    fun removeParamRules(): List<RemoveParamRecord> {
        if (!AppDatabase.hasTable(db, "remove_param_rule")) return emptyList()
        return queryRemoveParamRules()
    }

    private fun queryRemoveParamRules(): List<RemoveParamRecord> = db.rawQuery(
        "SELECT r.pattern, r.param FROM remove_param_rule r " +
            "JOIN remove_param_rule_source s ON s.ruleId = r.id " +
            "WHERE r.enabled = 1 AND s.enabled = 1 AND s.source NOT GLOB 'staging_sub_*' " +
            "GROUP BY r.pattern, r.param ORDER BY r.id",
        null,
    ).use { cursor ->
        val result = ArrayList<RemoveParamRecord>()
        while (cursor.moveToNext()) {
            val pattern = cursor.getString(0)?.trim().orEmpty()
            if (pattern.isNotEmpty()) {
                result += RemoveParamRecord(
                    pattern = pattern,
                    param = cursor.getString(1)?.trim().orEmpty(),
                )
            }
        }
        result
    }

    fun ipRules(): List<IpRecord> {
        if (!AppDatabase.hasTable(db, "ip_rule")) return emptyList()
        return queryIpRules()
    }

    private fun queryIpRules(): List<IpRecord> = db.rawQuery(
        "SELECT r.cidr, r.isAllow FROM ip_rule r " +
            "JOIN ip_rule_source s ON s.ruleId = r.id " +
            "WHERE r.enabled = 1 AND s.enabled = 1 AND s.source NOT GLOB 'staging_sub_*' " +
            "GROUP BY r.cidr, r.isAllow ORDER BY r.id",
        null,
    ).use { cursor ->
        val result = ArrayList<IpRecord>()
        while (cursor.moveToNext()) {
            val cidr = cursor.getString(0)?.trim().orEmpty()
            if (cidr.isNotEmpty()) {
                result += IpRecord(cidr, cursor.getInt(1) != 0)
            }
        }
        result
    }

    fun urlRules(): List<Pair<String, String>> = db.rawQuery(
        "SELECT r.pattern, r.kind FROM go_url_rule r " +
            "JOIN go_url_rule_source s ON s.ruleId = r.id " +
            "WHERE r.enabled = 1 AND s.enabled = 1 AND s.source NOT GLOB 'staging_sub_*' " +
            "GROUP BY r.pattern, r.kind ORDER BY r.id",
        null,
    ).use { cursor ->
        val result = LinkedHashMap<String, Pair<String, String>>()
        while (cursor.moveToNext()) {
            val pattern = cursor.getString(0)?.trim().orEmpty()
            val kind = cursor.getString(1)?.trim().orEmpty()
            if (pattern.isNotEmpty() && kind.isNotEmpty()) {
                result.putIfAbsent("$kind\u0000$pattern", pattern to kind)
            }
        }
        result.values.toList()
    }

    fun rewriteRules(): List<Pair<String, String>> = db.rawQuery(
        "SELECT pattern, targetValue FROM rewrite_rule " +
            "WHERE enabled = 1 AND EXISTS (SELECT 1 FROM rewrite_rule_source s " +
            "WHERE s.ruleId = rewrite_rule.id AND s.enabled = 1 AND s.source NOT GLOB 'staging_sub_*') " +
            "ORDER BY id",
        null,
    ).use { cursor ->
        val result = LinkedHashMap<String, String>()
        while (cursor.moveToNext()) {
            val pattern = cursor.getString(0)?.trim().orEmpty()
            val target = cursor.getString(1)?.trim().orEmpty()
            if (pattern.isNotEmpty() && target.isNotEmpty()) result.putIfAbsent(pattern, target)
        }
        result.map { (pattern, target) -> pattern to target }
    }

    fun close() = Unit

    /**
     * 规则库指纹。写入全部来自 Dart 侧的另一个连接，因此用
     * `PRAGMA data_version` 判断库是否被其他连接修改：
     * 未变化时直接复用上次结果，避免每次热重载都扫描 6 张表。
     */
    fun ruleFingerprint(): String {
        val dataVersion = pragmaLong("PRAGMA data_version")
        synchronized(fingerprintCache) {
            fingerprintCache[db]?.let { cached ->
                if (cached.dataVersion == dataVersion) return cached.value
            }
        }
        val value = computeFingerprint()
        synchronized(fingerprintCache) {
            fingerprintCache[db] = CachedFingerprint(dataVersion, value)
        }
        return value
    }

    private fun computeFingerprint(): String {
        val parts = ArrayList<Pair<String, Triple<Long, Long, Long>?>>(8)
        for (kind in RuleKind.entries) {
            parts += kind.ruleTable to countFingerprint(kind.ruleTable)
            parts += kind.sourceTable to countFingerprint(kind.sourceTable)
        }
        parts += "rewrite_rule" to countFingerprint("rewrite_rule")
        parts += "rewrite_rule_source" to countFingerprint("rewrite_rule_source")
        return RuleIndexNative.ruleFingerprint(parts)
    }

    private fun pragmaLong(sql: String): Long = runCatching {
        db.rawQuery(sql, null).use { if (it.moveToFirst()) it.getLong(0) else -1L }
    }.getOrDefault(-1L)

    private fun countFingerprint(table: String): Triple<Long, Long, Long>? {
        if (!AppDatabase.hasTable(db, table)) return null
        val columns = if (table.endsWith("_source")) "SUM(ruleId), SUM(enabled)" else "SUM(id), SUM(enabled)"
        return db.rawQuery("SELECT COUNT(*), $columns FROM $table", null).use { cursor ->
            if (!cursor.moveToFirst()) Triple(0L, 0L, 0L)
            else Triple(cursor.getLong(0), cursor.getLong(1), cursor.getLong(2))
        }
    }

    enum class RuleKind(val ruleTable: String, val sourceTable: String) {
        BLOCK("block_rule", "block_rule_source"),
        ALLOW("allow_rule", "allow_rule_source"),
    }

    private data class CachedFingerprint(val dataVersion: Long, val value: String)

    companion object {
        private const val PAGE_SIZE = 2000

        private val fingerprintCache =
            Collections.synchronizedMap(WeakHashMap<SQLiteDatabase, CachedFingerprint>())

        private const val RULE_COLUMNS =
            "SELECT r.pattern, MIN(s.source) AS source, r.important AS important, " +
                "r.appScope AS appScope, r.appInverted AS appInverted, r.isWildcard AS isWildcard, " +
                "r.denyallow AS denyallow, r.isRegex AS isRegex, r.dnsType AS dnsType FROM "

        private const val GROUP_BY_RULE =
            " GROUP BY r.id, r.pattern, r.important, r.appScope, r.appInverted, r.isWildcard, " +
                "r.denyallow, r.isRegex, r.dnsType"

        fun open(context: Context, databaseName: String): RuleSnapshotDao? {
            val db = AppDatabase.writable(context, databaseName) ?: return null
            if (!AppDatabase.hasTable(db, "block_rule") || !AppDatabase.hasTable(db, "allow_rule")) {
                return null
            }
            return RuleSnapshotDao(db)
        }
    }
}
