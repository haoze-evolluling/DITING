package com.haoze.diting.apprules

import android.content.Context
import android.content.SharedPreferences
import com.haoze.diting.composeshared.AppFilter
import com.haoze.diting.composeshared.AppSort
import com.haoze.diting.composeshared.InstalledAppInfo
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

internal const val APP_RULES_UI_PREFS = "dns_vpn_prefs"
private const val KEY_ALLOWLIST_RULES = "app_allowlist_rules_json"
private const val KEY_ALLOWLIST_ENABLED = "app_allowlist_enabled"
private const val KEY_BLOCKED_PACKAGES = "blocked_app_packages"
private const val KEY_BLOCKED_ENABLED = "blocked_apps_enabled"
private const val KEY_EXCLUDED_PACKAGES = "excluded_app_packages"
private const val KEY_EXCLUDED_FILTER = "excluded_apps_filter"
private const val KEY_EXCLUDED_SORT = "excluded_apps_sort"
private const val KEY_BLOCKED_FILTER = "blocked_apps_filter"
private const val KEY_BLOCKED_SORT = "blocked_apps_sort"
private const val KEY_ALLOWLIST_FILTER = "app_allowlist_filter"
private const val KEY_ALLOWLIST_SORT = "app_allowlist_sort"
private const val KEY_HTTP_INSPECTION_PACKAGES = "http_inspection_app_packages"
private const val KEY_HTTP_INSPECTION_ENABLED = "http_inspection_enabled"

internal data class AppRulesSettings(
    val master: Boolean = false,
    val rules: Map<String, Set<String>> = emptyMap(),
)

internal data class AppRulesSelectionState(
    val packages: Set<String> = emptySet(),
    val enabled: Boolean = false,
)

internal enum class AppRulesSelectionKind { BLOCKED, EXCLUDED }

internal interface AppRulesStore {
    fun readRules(): AppRulesSettings
    fun writeRules(settings: AppRulesSettings)
    fun appAllowlistFilterRaw(): String
    fun setAppAllowlistFilterRaw(value: String)
    fun appAllowlistSortRaw(): String
    fun setAppAllowlistSortRaw(value: String)
    fun readSelection(kind: AppRulesSelectionKind): AppRulesSelectionState
    fun filterRaw(kind: AppRulesSelectionKind): String
    fun setFilterRaw(kind: AppRulesSelectionKind, value: String)
    fun sortRaw(kind: AppRulesSelectionKind): String
    fun setSortRaw(kind: AppRulesSelectionKind, value: String)
    fun saveBlocked(packages: Set<String>, enabled: Boolean)
    fun saveExcluded(packages: Set<String>)
}

internal fun parseAllowlistRules(raw: String?): Map<String, Set<String>> {
    if (raw.isNullOrBlank()) return emptyMap()
    val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
    val result = LinkedHashMap<String, Set<String>>()
    val keys = obj.keys()
    while (keys.hasNext()) {
        val packageName = keys.next()
        if (packageName.isBlank()) continue
        val array = obj.optJSONArray(packageName) ?: continue
        val domains = LinkedHashSet<String>()
        for (index in 0 until array.length()) {
            val item = array.opt(index) as? String ?: continue
            val trimmed = item.trim()
            if (trimmed.isNotEmpty()) domains.add(trimmed)
        }
        if (domains.isNotEmpty()) result[packageName] = domains
    }
    return result
}

internal fun encodeAllowlistRules(rules: Map<String, Set<String>>): String {
    val cleaned = JSONObject()
    for ((packageName, rawDomains) in rules) {
        if (packageName.trim().isEmpty()) continue
        val values = rawDomains.map { it.trim() }.filter { it.isNotEmpty() }
        if (values.isEmpty()) continue
        val array = JSONArray()
        for (value in values) array.put(value)
        cleaned.put(packageName, array)
    }
    return cleaned.toString()
}

private fun deepCopyRules(source: Map<String, Set<String>>): Map<String, Set<String>> {
    val copy = LinkedHashMap<String, Set<String>>(source.size)
    for ((key, value) in source) copy[key] = LinkedHashSet(value)
    return copy
}

internal data class AppRulesDraft(
    val master: Boolean,
    val rules: Map<String, Set<String>>,
    val baselineMaster: Boolean,
    val baselineRules: Map<String, Set<String>>,
) {
    val configuredApps: Int get() = rules.size
    val totalDomains: Int get() = rules.values.sumOf { it.size }

    fun domainsOf(packageName: String): Set<String> = rules[packageName].orEmpty()

    fun isConfigured(packageName: String): Boolean = !rules[packageName].isNullOrEmpty()

    fun withMaster(value: Boolean): AppRulesDraft = copy(master = value)

    fun addDomain(packageName: String, domain: String): AppRulesDraft {
        val trimmed = domain.trim()
        if (trimmed.isEmpty()) return this
        val next = LinkedHashMap<String, Set<String>>(rules.size + 1)
        for ((key, value) in rules) next[key] = LinkedHashSet(value)
        val domains = next[packageName]?.toMutableSet() ?: LinkedHashSet()
        if (!domains.add(trimmed)) return this
        next[packageName] = domains
        return copy(rules = next)
    }

    fun removeDomain(packageName: String, domain: String): AppRulesDraft {
        val existing = rules[packageName] ?: return this
        if (domain !in existing) return this
        val next = LinkedHashMap<String, Set<String>>(rules.size)
        for ((key, value) in rules) {
            if (key == packageName) continue
            next[key] = LinkedHashSet(value)
        }
        val remaining = existing.filterNot { it == domain }
        if (remaining.isNotEmpty()) next[packageName] = LinkedHashSet(remaining)
        return copy(rules = next)
    }

    val dirty: Boolean
        get() {
            if (master != baselineMaster || rules.size != baselineRules.size) return true
            for ((packageName, domains) in rules) {
                val baseline = baselineRules[packageName] ?: return true
                if (baseline.size != domains.size || !baseline.containsAll(domains)) return true
            }
            return false
        }

    fun commit(): AppRulesDraft = copy(
        baselineMaster = master,
        baselineRules = deepCopyRules(rules),
    )

    companion object {
        fun load(settings: AppRulesSettings): AppRulesDraft {
            val rules = deepCopyRules(settings.rules)
            return AppRulesDraft(
                master = settings.master,
                rules = rules,
                baselineMaster = settings.master,
                baselineRules = deepCopyRules(rules),
            )
        }
    }
}

internal fun appRulesVisibleApps(
    apps: List<InstalledAppInfo>,
    query: String,
    filter: AppFilter,
    sort: AppSort,
    draft: AppRulesDraft,
): List<InstalledAppInfo> {
    val needle = query.trim().lowercase(Locale.ROOT)
    val configured = apps.filter { draft.isConfigured(it.packageName) }
        .map { it.packageName }
        .toSet()
    val visible = apps.filter { filter.accept(it, configured) && it.matches(needle) }
    return visible.sortedWith { a, b ->
        val aConfigured = draft.isConfigured(a.packageName)
        val bConfigured = draft.isConfigured(b.packageName)
        if (aConfigured != bConfigured) return@sortedWith if (aConfigured) -1 else 1
        sort.compare(a, b)
    }
}

internal class PrefsAppRulesStore(context: Context) : AppRulesStore {
    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(APP_RULES_UI_PREFS, Context.MODE_PRIVATE)

    private fun readStringSet(key: String): Set<String> {
        val raw = prefs.all[key] ?: return emptySet()
        return when (raw) {
            is Set<*> -> raw.mapNotNull { (it as? String)?.takeIf { value -> value.isNotEmpty() } }.toSet()
            is String -> parseStringArray(raw)
            else -> emptySet()
        }
    }

    private fun parseStringArray(raw: String): Set<String> {
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptySet()
        val values = LinkedHashSet<String>()
        for (index in 0 until array.length()) {
            val item = array.opt(index) as? String ?: continue
            if (item.isNotEmpty()) values.add(item)
        }
        return values
    }

    override fun readRules(): AppRulesSettings = AppRulesSettings(
        master = prefs.getBoolean(KEY_ALLOWLIST_ENABLED, false),
        rules = parseAllowlistRules(prefs.getString(KEY_ALLOWLIST_RULES, null)),
    )

    override fun writeRules(settings: AppRulesSettings) {
        val editor = prefs.edit()
            .putBoolean(KEY_ALLOWLIST_ENABLED, settings.master)
            .putString(KEY_ALLOWLIST_RULES, encodeAllowlistRules(settings.rules))
        editor.apply()
    }

    override fun appAllowlistFilterRaw(): String =
        prefs.getString(KEY_ALLOWLIST_FILTER, null) ?: "USER"

    override fun setAppAllowlistFilterRaw(value: String) {
        prefs.edit().putString(KEY_ALLOWLIST_FILTER, value).apply()
    }

    override fun appAllowlistSortRaw(): String =
        prefs.getString(KEY_ALLOWLIST_SORT, null) ?: "LABEL_ASC"

    override fun setAppAllowlistSortRaw(value: String) {
        prefs.edit().putString(KEY_ALLOWLIST_SORT, value).apply()
    }

    override fun readSelection(kind: AppRulesSelectionKind): AppRulesSelectionState = when (kind) {
        AppRulesSelectionKind.BLOCKED -> AppRulesSelectionState(
            packages = readStringSet(KEY_BLOCKED_PACKAGES),
            enabled = prefs.getBoolean(KEY_BLOCKED_ENABLED, false),
        )
        AppRulesSelectionKind.EXCLUDED -> AppRulesSelectionState(
            packages = readStringSet(KEY_EXCLUDED_PACKAGES),
            enabled = true,
        )
    }

    override fun filterRaw(kind: AppRulesSelectionKind): String = when (kind) {
        AppRulesSelectionKind.BLOCKED ->
            prefs.getString(KEY_BLOCKED_FILTER, null) ?: excludedFilterRaw()
        AppRulesSelectionKind.EXCLUDED -> excludedFilterRaw()
    }

    private fun excludedFilterRaw(): String =
        prefs.getString(KEY_EXCLUDED_FILTER, null) ?: "USER"

    override fun setFilterRaw(kind: AppRulesSelectionKind, value: String) {
        val key = when (kind) {
            AppRulesSelectionKind.BLOCKED -> KEY_BLOCKED_FILTER
            AppRulesSelectionKind.EXCLUDED -> KEY_EXCLUDED_FILTER
        }
        prefs.edit().putString(key, value).apply()
    }

    override fun sortRaw(kind: AppRulesSelectionKind): String = when (kind) {
        AppRulesSelectionKind.BLOCKED ->
            prefs.getString(KEY_BLOCKED_SORT, null) ?: "LABEL_ASC"
        AppRulesSelectionKind.EXCLUDED ->
            prefs.getString(KEY_EXCLUDED_SORT, null) ?: "LABEL_ASC"
    }

    override fun setSortRaw(kind: AppRulesSelectionKind, value: String) {
        val key = when (kind) {
            AppRulesSelectionKind.BLOCKED -> KEY_BLOCKED_SORT
            AppRulesSelectionKind.EXCLUDED -> KEY_EXCLUDED_SORT
        }
        prefs.edit().putString(key, value).apply()
    }

    override fun saveBlocked(packages: Set<String>, enabled: Boolean) {
        val cleaned = packages.filter { it.trim().isNotEmpty() }.toSet()
        prefs.edit()
            .putStringSet(KEY_BLOCKED_PACKAGES, cleaned)
            .putBoolean(KEY_BLOCKED_ENABLED, enabled)
            .apply()
        dropOverlaps(cleaned, AppRulesSelectionKind.BLOCKED)
    }

    override fun saveExcluded(packages: Set<String>) {
        val cleaned = packages.filter { it.trim().isNotEmpty() }.toSet()
        prefs.edit().putStringSet(KEY_EXCLUDED_PACKAGES, cleaned).apply()
        dropOverlaps(cleaned, AppRulesSelectionKind.EXCLUDED)
    }

    private fun dropOverlaps(packages: Set<String>, owner: AppRulesSelectionKind) {
        if (packages.isEmpty()) return
        val editor = prefs.edit()
        if (owner != AppRulesSelectionKind.EXCLUDED) {
            val excluded = readStringSet(KEY_EXCLUDED_PACKAGES)
            val next = excluded - packages
            if (next != excluded) editor.putStringSet(KEY_EXCLUDED_PACKAGES, next)
        }
        if (owner != AppRulesSelectionKind.BLOCKED) {
            val blocked = readStringSet(KEY_BLOCKED_PACKAGES)
            val next = blocked - packages
            if (next != blocked) editor.putStringSet(KEY_BLOCKED_PACKAGES, next)
        }
        val inspection = readStringSet(KEY_HTTP_INSPECTION_PACKAGES)
        val nextInspection = inspection - packages
        val inspectionEnabled =
            prefs.getBoolean(KEY_HTTP_INSPECTION_ENABLED, false) && nextInspection.isNotEmpty()
        editor.putStringSet(KEY_HTTP_INSPECTION_PACKAGES, nextInspection)
        editor.putBoolean(KEY_HTTP_INSPECTION_ENABLED, inspectionEnabled)
        val rules = parseAllowlistRules(prefs.getString(KEY_ALLOWLIST_RULES, null))
        if (rules.keys.any { it in packages }) {
            val nextRules = rules.filterKeys { it !in packages }
            editor.putString(KEY_ALLOWLIST_RULES, encodeAllowlistRules(nextRules))
        }
        editor.apply()
    }
}
