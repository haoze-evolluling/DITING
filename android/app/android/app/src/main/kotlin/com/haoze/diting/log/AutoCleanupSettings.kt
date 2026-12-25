package com.haoze.diting.log

import android.content.Context
import org.json.JSONObject

internal data class AutoCleanupPolicy(
    val enabled: Boolean,
    val intervalDays: Int,
    val timeMinutes: Int,
    val useDays: Boolean,
    val keepDays: Int,
    val useMaxRows: Boolean,
    val maxRows: Int,
) {
    fun normalized(category: AutoCleanupCategory): AutoCleanupPolicy = copy(
        intervalDays = intervalDays.coerceIn(MIN_INTERVAL_DAYS, MAX_INTERVAL_DAYS),
        timeMinutes = timeMinutes.coerceIn(0, MINUTES_PER_DAY - 1),
        keepDays = keepDays.coerceIn(1, MAX_KEEP_DAYS),
        maxRows = if (useMaxRows) maxRows.coerceIn(1, category.maxRowsLimit) else 0,
    )

    fun fingerprint(): String = "$intervalDays:$timeMinutes"

    companion object {
        const val MIN_INTERVAL_DAYS = 1
        const val MAX_INTERVAL_DAYS = 90
        const val MAX_KEEP_DAYS = 365
        const val MINUTES_PER_DAY = 24 * 60
        const val DEFAULT_TIME_MINUTES = 3 * 60

        fun defaultFor(
            category: AutoCleanupCategory,
            logKeepDays: Int = 7,
            trafficKeepDays: Int = 30,
        ): AutoCleanupPolicy = when (category) {
            AutoCleanupCategory.dnsLogs,
            AutoCleanupCategory.httpLogs,
            AutoCleanupCategory.raceLogs,
            AutoCleanupCategory.bootstrapLogs,
            -> AutoCleanupPolicy(
                enabled = true,
                intervalDays = 1,
                timeMinutes = DEFAULT_TIME_MINUTES,
                useDays = true,
                keepDays = logKeepDays.coerceIn(1, 30),
                useMaxRows = false,
                maxRows = 0,
            )
            AutoCleanupCategory.trafficStats -> AutoCleanupPolicy(
                enabled = true,
                intervalDays = 1,
                timeMinutes = DEFAULT_TIME_MINUTES,
                useDays = true,
                keepDays = trafficKeepDays.coerceIn(1, 90),
                useMaxRows = false,
                maxRows = 0,
            )
            AutoCleanupCategory.runtimeLogs -> AutoCleanupPolicy(
                enabled = false,
                intervalDays = 1,
                timeMinutes = DEFAULT_TIME_MINUTES,
                useDays = true,
                keepDays = 7,
                useMaxRows = true,
                maxRows = 20,
            )
            AutoCleanupCategory.crashLogs -> AutoCleanupPolicy(
                enabled = false,
                intervalDays = 1,
                timeMinutes = DEFAULT_TIME_MINUTES,
                useDays = true,
                keepDays = 30,
                useMaxRows = true,
                maxRows = 20,
            )
            AutoCleanupCategory.dnsCache -> AutoCleanupPolicy(
                enabled = false,
                intervalDays = 1,
                timeMinutes = DEFAULT_TIME_MINUTES,
                useDays = true,
                keepDays = 7,
                useMaxRows = false,
                maxRows = 0,
            )
        }
    }
}

internal class AutoCleanupSettings(
    private val policies: Map<AutoCleanupCategory, AutoCleanupPolicy>,
) {
    fun policy(category: AutoCleanupCategory): AutoCleanupPolicy =
        policies[category] ?: AutoCleanupPolicy.defaultFor(category)

    fun withPolicy(category: AutoCleanupCategory, policy: AutoCleanupPolicy): AutoCleanupSettings =
        AutoCleanupSettings(policies + (category to policy.normalized(category)))

    fun encode(): String {
        val categories = JSONObject()
        for (category in AutoCleanupCategory.values()) {
            val policy = policy(category)
            categories.put(
                category.name,
                JSONObject()
                    .put("enabled", policy.enabled)
                    .put("intervalDays", policy.intervalDays)
                    .put("timeMinutes", policy.timeMinutes)
                    .put("useDays", policy.useDays)
                    .put("keepDays", policy.keepDays)
                    .put("useMaxRows", policy.useMaxRows)
                    .put("maxRows", policy.maxRows),
            )
        }
        return JSONObject()
            .put("version", SCHEMA_VERSION)
            .put("categories", categories)
            .toString()
    }

    companion object {
        const val PREFS = "dns_vpn_prefs"
        const val POLICY_KEY = "auto_cleanup_policies_v1"
        const val STATE_PREFS = "auto_cleanup_state"
        const val STATE_KEY = "state_v1"
        const val SCHEMA_VERSION = 1

        private const val LEGACY_LOG_DAYS = "log_retention_days"
        private const val LEGACY_TRAFFIC_DAYS = "traffic_stats_retention_days"

        fun load(context: Context): AutoCleanupSettings {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val logDays = prefs.getInt(LEGACY_LOG_DAYS, 7)
            val trafficDays = prefs.getInt(LEGACY_TRAFFIC_DAYS, 30)
            return parse(
                prefs.getString(POLICY_KEY, null),
                logDays = logDays,
                trafficDays = trafficDays,
            ) ?: defaults(logDays, trafficDays)
        }

        fun defaults(
            logKeepDays: Int,
            trafficKeepDays: Int,
        ): AutoCleanupSettings = AutoCleanupSettings(
            policies = AutoCleanupCategory.values().associateWith { category ->
                AutoCleanupPolicy.defaultFor(
                    category,
                    logKeepDays = logKeepDays,
                    trafficKeepDays = trafficKeepDays,
                ).normalized(category)
            },
        )

        fun parse(
            raw: String?,
            logDays: Int = 7,
            trafficDays: Int = 30,
        ): AutoCleanupSettings? {
            if (raw.isNullOrBlank()) return null
            val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
            if (root.has("version") &&
                root.optInt("version", SCHEMA_VERSION) != SCHEMA_VERSION
            ) {
                return null
            }
            val categories = root.optJSONObject("categories") ?: return null
            val policies = LinkedHashMap<AutoCleanupCategory, AutoCleanupPolicy>()
            for (category in AutoCleanupCategory.values()) {
                val fallback = AutoCleanupPolicy.defaultFor(
                    category,
                    logKeepDays = logDays,
                    trafficKeepDays = trafficDays,
                )
                val value = categories.optJSONObject(category.name)
                policies[category] = parsePolicy(value, fallback).normalized(category)
            }
            return AutoCleanupSettings(policies)
        }

        private fun parsePolicy(
            value: JSONObject?,
            fallback: AutoCleanupPolicy,
        ): AutoCleanupPolicy {
            if (value == null) return fallback
            return AutoCleanupPolicy(
                enabled = value.booleanOr("enabled", fallback.enabled),
                intervalDays = value.intOr("intervalDays", fallback.intervalDays),
                timeMinutes = value.intOr("timeMinutes", fallback.timeMinutes),
                useDays = value.booleanOr("useDays", fallback.useDays),
                keepDays = value.intOr("keepDays", fallback.keepDays),
                useMaxRows = value.booleanOr("useMaxRows", fallback.useMaxRows),
                maxRows = value.intOr("maxRows", fallback.maxRows),
            )
        }

        private fun JSONObject.booleanOr(key: String, fallback: Boolean): Boolean =
            if (has(key) && !isNull(key)) optBoolean(key, fallback) else fallback

        private fun JSONObject.intOr(key: String, fallback: Int): Int =
            if (has(key) && !isNull(key)) optInt(key, fallback) else fallback
    }
}
