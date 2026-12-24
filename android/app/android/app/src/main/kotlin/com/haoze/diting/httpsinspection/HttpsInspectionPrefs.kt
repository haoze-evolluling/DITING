package com.haoze.diting.httpsinspection

import android.content.Context
import android.content.SharedPreferences
import com.haoze.diting.networkpages.WorkModePrefs
import org.json.JSONObject

internal const val HTTPS_UI_PREFS = "dns_vpn_prefs"

internal data class HttpsInspectionSettings(
    val httpInspectionEnabled: Boolean = false,
    val packages: Set<String> = emptySet(),
    val bypassRules: Set<String> = emptySet(),
    val hostScopeRules: List<String> = emptyList(),
    val filterRaw: String = "USER",
    val sortRaw: String = "LABEL_ASC",
    val http3Enabled: Boolean = false,
    val encryptedDnsBlockingEnabled: Boolean = false,
    val addressRulesEnabled: Boolean = true,
    val domainRulesEnabled: Boolean = true,
    val excludedPackages: Set<String> = emptySet(),
    val blockedPackages: Set<String> = emptySet(),
    val blockedAppsEnabled: Boolean = false,
    val inspectionReady: Boolean = false,
    val caBackend: String = "",
)

internal interface HttpsInspectionStore {
    fun read(): HttpsInspectionSettings
    fun setHttpInspectionApps(packages: Set<String>, enabled: Boolean)
    fun writeHttpInspectionPackages(packages: Set<String>)
    fun setFilterRaw(raw: String)
    fun setSortRaw(raw: String)
    fun setHttpInspectionToggles(http3: Boolean, encryptedDns: Boolean, addressRules: Boolean)
    fun setBypassRules(rules: Set<String>)
    fun setHostScopeRules(rules: List<String>)
    fun setDomainRulesEnabled(value: Boolean)
    fun setHttpsInspectionReady(ready: Boolean)
}

/** 直接读写 Flutter 侧 `dns_vpn_prefs`（及当前数据集容器）中 HTTPS 检查相关的键。 */
internal class PrefsHttpsInspectionStore(context: Context) : HttpsInspectionStore {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences(HTTPS_UI_PREFS, Context.MODE_PRIVATE)
    private val datasetPrefs: SharedPreferences by lazy {
        app.getSharedPreferences(WorkModePrefs.datasetContainer(app), Context.MODE_PRIVATE)
    }

    override fun read(): HttpsInspectionSettings {
        val excludedFilter = prefs.getString("excluded_apps_filter", null)
            ?.takeIf { it.isNotEmpty() } ?: "USER"
        val filter = prefs.getString("http_inspection_apps_filter", null)
            ?.takeIf { it.isNotEmpty() } ?: excludedFilter
        val sort = prefs.getString("http_inspection_apps_sort", null)
            ?.takeIf { it.isNotEmpty() } ?: "LABEL_ASC"
        return HttpsInspectionSettings(
            httpInspectionEnabled = prefs.getBoolean("http_inspection_enabled", false),
            packages = readStringSet(prefs, "http_inspection_app_packages"),
            bypassRules = readStringSet(prefs, "https_bypass_rules"),
            hostScopeRules = parseHostScope(prefs.getString("https_host_scope", null) ?: ""),
            filterRaw = filter,
            sortRaw = sort,
            http3Enabled = prefs.getBoolean("http3_inspection_enabled", false),
            encryptedDnsBlockingEnabled = prefs.getBoolean("encrypted_dns_blocking_enabled", false),
            addressRulesEnabled = prefs.getBoolean("address_rules_enabled", true),
            domainRulesEnabled = datasetPrefs.getBoolean("domain_rules_enabled", true),
            excludedPackages = readStringSet(prefs, "excluded_app_packages"),
            blockedPackages = readStringSet(prefs, "blocked_app_packages"),
            blockedAppsEnabled = prefs.getBoolean("blocked_apps_enabled", false),
            inspectionReady = prefs.getBoolean("https_inspection_ready", false) &&
                prefs.getString("https_inspection_ca_backend", null) == "go-v1",
            caBackend = prefs.getString("https_inspection_ca_backend", null) ?: "",
        )
    }

    override fun setHttpInspectionApps(packages: Set<String>, enabled: Boolean) {
        prefs.edit()
            .putStringSet(
                "http_inspection_app_packages",
                packages.filter { it.trim().isNotEmpty() }.toSet(),
            )
            .putBoolean("http_inspection_enabled", enabled)
            .apply()
    }

    override fun writeHttpInspectionPackages(packages: Set<String>) {
        val cleaned = packages.filter { it.trim().isNotEmpty() }.toSet()
        val editor = prefs.edit()
            .putStringSet("http_inspection_app_packages", cleaned)
            .putBoolean("http_inspection_enabled", prefs.getBoolean("http_inspection_enabled", false))
        if (cleaned.isNotEmpty()) {
            editor.putStringSet(
                "excluded_app_packages",
                readStringSet(prefs, "excluded_app_packages").filterNot { it in cleaned }.toSet(),
            )
            editor.putStringSet(
                "blocked_app_packages",
                readStringSet(prefs, "blocked_app_packages").filterNot { it in cleaned }.toSet(),
            )
            val rawAllowlist = prefs.getString("app_allowlist_rules_json", null)
            val allowlist = parseAllowlist(rawAllowlist)
            if (allowlist.keys.any { it in cleaned }) {
                val filtered = allowlist.filterKeys { it !in cleaned }
                editor.putString("app_allowlist_rules_json", encodeAllowlist(filtered))
            }
        }
        editor.apply()
    }

    override fun setFilterRaw(raw: String) {
        prefs.edit().putString("http_inspection_apps_filter", raw).apply()
    }

    override fun setSortRaw(raw: String) {
        prefs.edit().putString("http_inspection_apps_sort", raw).apply()
    }

    override fun setHttpInspectionToggles(http3: Boolean, encryptedDns: Boolean, addressRules: Boolean) {
        prefs.edit()
            .putBoolean("http3_inspection_enabled", http3)
            .putBoolean("encrypted_dns_blocking_enabled", encryptedDns)
            .putBoolean("address_rules_enabled", addressRules)
            .apply()
    }

    override fun setBypassRules(rules: Set<String>) {
        prefs.edit().putStringSet(
            "https_bypass_rules",
            rules.map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
        ).apply()
    }

    override fun setHostScopeRules(rules: List<String>) {
        val kept = ArrayList<String>()
        for (rule in rules) {
            val value = rule.trim()
            if (value.isEmpty() || value in kept) continue
            kept.add(value)
        }
        prefs.edit().putString("https_host_scope", kept.joinToString("\n")).apply()
    }

    override fun setDomainRulesEnabled(value: Boolean) {
        datasetPrefs.edit().putBoolean("domain_rules_enabled", value).apply()
    }

    override fun setHttpsInspectionReady(ready: Boolean) {
        prefs.edit()
            .putBoolean("https_inspection_ready", ready)
            .putString("https_inspection_ca_backend", if (ready) "go-v1" else "")
            .apply()
    }

    companion object {
        fun parseHostScope(raw: String): List<String> =
            raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }

        fun readStringSet(prefs: SharedPreferences, key: String): Set<String> {
            val value = runCatching { prefs.all[key] }.getOrNull() ?: return emptySet()
            if (value is Set<*>) {
                return value.filterIsInstance<String>().filter { it.isNotEmpty() }.toSet()
            }
            if (value is String) {
                return runCatching {
                    val array = org.json.JSONArray(value)
                    buildSet {
                        for (i in 0 until array.length()) {
                            val item = array.optString(i)
                            if (item.isNotEmpty()) add(item)
                        }
                    }
                }.getOrDefault(emptySet())
            }
            return emptySet()
        }

        fun parseAllowlist(raw: String?): Map<String, Set<String>> {
            if (raw.isNullOrBlank()) return emptyMap()
            return runCatching {
                val obj = JSONObject(raw)
                buildMap {
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val array = obj.optJSONArray(key) ?: continue
                        val domains = buildSet {
                            for (i in 0 until array.length()) {
                                val item = array.optString(i).trim()
                                if (item.isNotEmpty()) add(item)
                            }
                        }
                        if (key.trim().isNotEmpty() && domains.isNotEmpty()) put(key, domains)
                    }
                }
            }.getOrDefault(emptyMap())
        }

        fun encodeAllowlist(rules: Map<String, Set<String>>): String {
            val obj = JSONObject()
            for ((key, domains) in rules) {
                if (key.trim().isEmpty()) continue
                val values = domains.map { it.trim() }.filter { it.isNotEmpty() }
                if (values.isEmpty()) continue
                obj.put(key, org.json.JSONArray().apply { values.forEach { put(it) } })
            }
            return obj.toString()
        }
    }
}
