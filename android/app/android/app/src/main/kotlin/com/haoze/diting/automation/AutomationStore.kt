package com.haoze.diting.automation

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import com.haoze.diting.core.rule.StorageContract
import com.haoze.diting.log.AppDatabase
import com.haoze.diting.platform.BatteryOptimizationProbe
import com.haoze.diting.platform.WifiSsidReader
import org.json.JSONArray
import org.json.JSONObject

/** 自动化规则/档案/事件与配置资源的原生读写（对应 Flutter 侧 SQLite 与 LegacyPrefs）。 */
internal class AutomationStore(context: Context) {
    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(CONFIG_CONTAINER, Context.MODE_PRIVATE)
    private val wifiReader = WifiSsidReader(appContext)

    // --- SQLite -------------------------------------------------------------

    private fun database() = (AppDatabase.open(appContext, StorageContract.GLOBAL) as? AppDatabase.Open.Ready)?.db

    fun rules(): List<AutomationRuleRecord> {
        val db = database() ?: return emptyList()
        val result = ArrayList<AutomationRuleRecord>()
        runCatching {
            db.query(
                "automation_rule",
                arrayOf(
                    "id", "name", "enabled", "priority", "match", "spec_json",
                    "last_run_at", "created_at", "updated_at",
                ),
                null,
                null,
                null,
                null,
                "priority DESC, updated_at DESC",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(readRule(cursor))
                }
            }
        }
        return result
    }

    fun rule(id: String): AutomationRuleRecord? {
        val db = database() ?: return null
        var result: AutomationRuleRecord? = null
        runCatching {
            db.query(
                "automation_rule",
                arrayOf(
                    "id", "name", "enabled", "priority", "match", "spec_json",
                    "last_run_at", "created_at", "updated_at",
                ),
                "id = ?",
                arrayOf(id),
                null,
                null,
                null,
                "1",
            ).use { cursor ->
                if (cursor.moveToFirst()) result = readRule(cursor)
            }
        }
        return result
    }

    private fun readRule(cursor: android.database.Cursor): AutomationRuleRecord {
        val specRaw = cursor.getString(5) ?: "{}"
        val spec = runCatching { JSONObject(specRaw) }.getOrElse { JSONObject() }
        return AutomationRuleRecord(
            id = cursor.getString(0) ?: "",
            name = cursor.getString(1) ?: "",
            enabled = cursor.getInt(2) != 0,
            priority = cursor.getInt(3),
            match = cursor.getString(4) ?: "all",
            spec = spec,
            lastRunAt = cursor.getLong(6),
            createdAt = cursor.getLong(7),
            updatedAt = cursor.getLong(8),
        )
    }

    fun saveRule(rule: AutomationRuleRecord) {
        val db = database() ?: return
        val values = ContentValues().apply {
            put("id", rule.id)
            put("name", rule.name)
            put("enabled", if (rule.enabled) 1 else 0)
            put("priority", rule.priority)
            put("match", rule.match)
            put("spec_json", rule.spec.toString())
            put("last_run_at", rule.lastRunAt)
            put("created_at", rule.createdAt)
            put("updated_at", rule.updatedAt)
        }
        runCatching { db.insertWithOnConflict("automation_rule", null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE) }
    }

    fun setRuleEnabled(id: String, enabled: Boolean) {
        val db = database() ?: return
        val values = ContentValues().apply {
            put("enabled", if (enabled) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        runCatching { db.update("automation_rule", values, "id = ?", arrayOf(id)) }
    }

    fun deleteRule(id: String) {
        val db = database() ?: return
        runCatching { db.delete("automation_rule", "id = ?", arrayOf(id)) }
    }

    fun profiles(): List<AutomationProfileRecord> {
        val db = database() ?: return emptyList()
        val result = ArrayList<AutomationProfileRecord>()
        runCatching {
            db.query(
                "automation_profile",
                arrayOf("id", "name", "payload_json", "created_at", "updated_at"),
                null,
                null,
                null,
                null,
                "updated_at DESC",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val payloadRaw = cursor.getString(2) ?: "{}"
                    val payload = runCatching { JSONObject(payloadRaw) }.getOrElse { JSONObject() }
                    result.add(
                        AutomationProfileRecord(
                            id = cursor.getString(0) ?: "",
                            name = cursor.getString(1) ?: "",
                            payload = payload,
                            createdAt = cursor.getLong(3),
                            updatedAt = cursor.getLong(4),
                        )
                    )
                }
            }
        }
        return result
    }

    fun saveProfile(profile: AutomationProfileRecord) {
        val db = database() ?: return
        val values = ContentValues().apply {
            put("id", profile.id)
            put("name", profile.name)
            put("payload_json", profile.payload.toString())
            put("created_at", profile.createdAt)
            put("updated_at", profile.updatedAt)
        }
        runCatching { db.insertWithOnConflict("automation_profile", null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE) }
    }

    fun deleteProfile(id: String) {
        val db = database() ?: return
        runCatching { db.delete("automation_profile", "id = ?", arrayOf(id)) }
    }

    fun events(limit: Int = 200): List<AutomationEventRecord> {
        val db = database() ?: return emptyList()
        val result = ArrayList<AutomationEventRecord>()
        runCatching {
            db.query(
                "automation_event",
                arrayOf("id", "ts", "rule_id", "event", "outcome"),
                null,
                null,
                null,
                null,
                "ts DESC",
                limit.toString(),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(
                        AutomationEventRecord(
                            id = cursor.getInt(0),
                            ts = cursor.getLong(1),
                            ruleId = cursor.getString(2) ?: "",
                            event = cursor.getString(3) ?: "",
                            outcome = cursor.getString(4) ?: "",
                        )
                    )
                }
            }
        }
        return result
    }

    fun logEvent(event: AutomationEventRecord) {
        val db = database() ?: return
        val values = ContentValues().apply {
            put("ts", event.ts)
            put("rule_id", event.ruleId)
            put("event", event.event)
            put("outcome", event.outcome)
            put("detail_json", "{}")
        }
        runCatching { db.insert("automation_event", null, values) }
    }

    // --- 配置资源 -----------------------------------------------------------

    fun loadConfig(): ConfigSnapshot {
        val storedAgents = decodeUserAgents(prefs.getString(KEY_USER_AGENTS, null))
        val agents = reconcileUserAgents(storedAgents)
        val rawSelected = prefs.getString(KEY_SELECTED_USER_AGENT, null)
        val selectedValue = rawSelected?.takeIf { it.isNotEmpty() }
        val selected = selectedValue?.takeIf { value -> agents.any { it.value == value } }
        val ssidRules = decodeSsidRules(prefs.getString(KEY_SSID_RULES, null)) ?: mockSsidRules
        val onDemand = runCatching { prefs.getBoolean(KEY_ON_DEMAND, false) }.getOrDefault(false)
        return ConfigSnapshot(
            userAgents = agents,
            selectedUserAgent = selected,
            ssidRules = ssidRules,
            onDemand = onDemand,
        )
    }

    private fun decodeUserAgents(raw: String?): List<MockUserAgent>? {
        if (raw == null || raw.trim().isEmpty()) return null
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return null
        val result = ArrayList<MockUserAgent>()
        for (index in 0 until array.length()) {
            val map = array.optJSONObject(index) ?: continue
            val value = map.optString("value", "")
            if (value.trim().isEmpty()) continue
            val rawName = map.optString("name", "").trim()
            result.add(
                MockUserAgent(
                    value = value,
                    name = if (rawName.isNotEmpty()) rawName else inferName(value),
                    isDefault = map.optBoolean("isDefault", false),
                )
            )
        }
        return result
    }

    private fun reconcileUserAgents(stored: List<MockUserAgent>?): List<MockUserAgent> {
        if (stored == null) return mockUserAgents
        val builtinValues = mockUserAgents.filter { it.isDefault }.map { it.value }.toSet()
        val kept = stored.filter { !it.isDefault || it.value in builtinValues }.toMutableList()
        val present = kept.map { it.value }.toMutableSet()
        for (agent in mockUserAgents) {
            if (agent.isDefault && agent.value !in present) {
                kept.add(agent)
                present.add(agent.value)
            }
        }
        return kept
    }

    private fun inferName(value: String): String {
        if (value.startsWith("curl/")) return "curl"
        if (value.contains("Edg/")) return "Edge"
        if (value.contains("Firefox/")) return "Firefox"
        if (value.contains("Chrome/")) {
            return if (value.contains("Mobile") || value.contains("Android")) "Chrome / Android" else "Chrome / Windows"
        }
        if (value.contains("Safari/")) {
            return if (value.contains("iPhone") || value.contains("Mobile")) "Safari / iPhone" else "Safari / macOS"
        }
        return if (value.length <= 32) value else value.substring(0, 32) + "…"
    }

    private fun decodeSsidRules(raw: String?): List<SsidRule>? {
        if (raw == null || raw.trim().isEmpty()) return null
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return null
        val result = ArrayList<SsidRule>()
        for (index in 0 until array.length()) {
            val map = array.optJSONObject(index) ?: continue
            val ssid = map.optString("ssid", "")
            if (ssid.trim().isEmpty()) continue
            val delayRaw = map.opt("delayMs")
            result.add(
                SsidRule(
                    ssid = ssid,
                    cellular = map.optBoolean("cellular", false),
                    wifi = if (map.has("wifi") && !map.isNull("wifi")) map.optBoolean("wifi", true) else true,
                    delayMs = (delayRaw as? Number)?.toInt() ?: 0,
                )
            )
        }
        return result
    }

    private fun saveUserAgents(agents: List<MockUserAgent>) {
        val array = JSONArray()
        for (agent in agents) {
            array.put(
                JSONObject()
                    .put("value", agent.value)
                    .put("name", agent.name)
                    .put("isDefault", agent.isDefault)
            )
        }
        prefs.edit().putString(KEY_USER_AGENTS, array.toString()).apply()
    }

    private fun saveSelectedUserAgent(value: String?) {
        prefs.edit().putString(KEY_SELECTED_USER_AGENT, value ?: "").apply()
    }

    private fun saveSsidRules(rules: List<SsidRule>) {
        val array = JSONArray()
        for (rule in rules) {
            array.put(
                JSONObject()
                    .put("ssid", rule.ssid)
                    .put("cellular", rule.cellular)
                    .put("wifi", rule.wifi)
                    .put("delayMs", rule.delayMs)
            )
        }
        prefs.edit().putString(KEY_SSID_RULES, array.toString()).apply()
    }

    fun saveOnDemand(value: Boolean) {
        prefs.edit().putBoolean(KEY_ON_DEMAND, value).apply()
    }

    fun setOnDemand(value: Boolean): ConfigSnapshot {
        saveOnDemand(value)
        return loadConfig()
    }

    fun addUserAgent(value: String, name: String): Boolean {
        val snapshot = loadConfig()
        val trimmed = value.trim()
        val label = name.trim()
        if (trimmed.isEmpty() ||
            snapshot.userAgents.any { it.value == trimmed } ||
            (label.isNotEmpty() && snapshot.userAgents.any { it.name == label })
        ) {
            return false
        }
        val next = snapshot.userAgents + MockUserAgent(value = trimmed, name = label)
        saveUserAgents(next)
        return true
    }

    fun updateUserAgent(original: String, value: String, name: String?): Boolean {
        val snapshot = loadConfig()
        val trimmed = value.trim()
        val label = name?.trim()
        if (trimmed.isEmpty() ||
            snapshot.userAgents.any { it.value == trimmed && it.value != original } ||
            (label != null && label.isNotEmpty() && snapshot.userAgents.any { it.name == label && it.value != original })
        ) {
            return false
        }
        val selectedWasOriginal = snapshot.selectedUserAgent == original
        val nextAgents = snapshot.userAgents.map { item ->
            if (item.value == original) {
                MockUserAgent(
                    value = trimmed,
                    name = label ?: item.name,
                    isDefault = item.isDefault,
                )
            } else {
                item
            }
        }
        saveUserAgents(nextAgents)
        if (selectedWasOriginal) saveSelectedUserAgent(trimmed)
        return true
    }

    fun removeUserAgent(value: String) {
        val snapshot = loadConfig()
        if (snapshot.userAgents.any { it.value == value && it.isDefault }) return
        val selectedWasRemoved = snapshot.selectedUserAgent == value
        val next = snapshot.userAgents.filter { it.value != value }
        saveUserAgents(next)
        if (selectedWasRemoved) saveSelectedUserAgent(null)
    }

    fun selectUserAgent(value: String?) {
        saveSelectedUserAgent(value)
    }

    fun putSsid(original: String?, rule: SsidRule): Boolean {
        val snapshot = loadConfig()
        val trimmed = rule.ssid.trim()
        if (trimmed.isEmpty() ||
            snapshot.ssidRules.any { it.ssid == trimmed && it.ssid != original }
        ) {
            return false
        }
        val normalized = SsidRule(
            ssid = trimmed,
            cellular = rule.cellular,
            wifi = rule.wifi,
            delayMs = rule.delayMs,
        )
        val next = if (original == null) {
            snapshot.ssidRules + normalized
        } else {
            snapshot.ssidRules.map { if (it.ssid == original) normalized else it }
        }
        saveSsidRules(next)
        return true
    }

    fun removeSsid(ssid: String) {
        val snapshot = loadConfig()
        saveSsidRules(snapshot.ssidRules.filter { it.ssid != ssid })
    }

    // --- 原生探针 -----------------------------------------------------------

    fun currentSsid(): String? = wifiReader.currentSsid()

    fun batteryIgnoring(): Boolean = BatteryOptimizationProbe.isIgnoring(appContext)

    fun requestBatteryIntent() = BatteryOptimizationProbe.requestIntent(appContext)

    fun awaitBatterySettled(callback: (Boolean) -> Unit) =
        BatteryOptimizationProbe.awaitSettled(appContext, callback)

    companion object {
        const val CONFIG_CONTAINER = "diting_config_resources"
        const val KEY_USER_AGENTS = "user_agents_json"
        const val KEY_SELECTED_USER_AGENT = "selected_user_agent"
        const val KEY_SSID_RULES = "ssid_rules_json"
        const val KEY_ON_DEMAND = "on_demand_enabled"

        val mockUserAgents: List<MockUserAgent> = listOf(
            MockUserAgent(
                name = "Chrome / Android",
                value = "Mozilla/5.0 (Linux; Android 14; Pixel 8) " +
                    "AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "Chrome/126.0.0.0 Mobile Safari/537.36",
                isDefault = true,
            ),
            MockUserAgent(
                name = "Safari / iPhone",
                value = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) " +
                    "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 " +
                    "Mobile/15E148 Safari/604.1",
                isDefault = true,
            ),
            MockUserAgent(
                name = "Edge / Windows",
                value = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                    "AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "Chrome/126.0.0.0 Safari/537.36 Edg/126.0.0.0",
                isDefault = true,
            ),
            MockUserAgent(
                name = "Firefox / Windows",
                value = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:127.0) " +
                    "Gecko/20100101 Firefox/127.0",
                isDefault = true,
            ),
            MockUserAgent(
                name = "Chrome / Windows",
                value = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                    "AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "Chrome/126.0.0.0 Safari/537.36",
            ),
            MockUserAgent(
                name = "Safari / macOS",
                value = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) " +
                    "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Safari/605.1.15",
            ),
            MockUserAgent(name = "curl", value = "curl/8.7.1"),
        )

        val mockSsidRules: List<SsidRule> = listOf(
            SsidRule(ssid = "Home-5G", cellular = false, wifi = true, delayMs = 800),
            SsidRule(ssid = "Office-WiFi", cellular = true, wifi = true, delayMs = 0),
            SsidRule(ssid = "Starbucks", cellular = true, wifi = false, delayMs = 1500),
        )

        private var sequence = 0

        @Synchronized
        fun newId(prefix: String): String {
            sequence += 1
            return "$prefix-${System.currentTimeMillis() * 1000 + sequence}-$sequence"
        }
    }
}
