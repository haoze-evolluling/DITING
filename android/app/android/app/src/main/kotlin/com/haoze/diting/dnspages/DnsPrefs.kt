package com.haoze.diting.dnspages

import android.content.Context
import org.json.JSONArray

/** DNS 相关 SharedPreferences 读写，键名与类型与 Flutter 侧 `DatasetSettings` 完全一致。 */
internal class DnsPrefs(context: Context) {
    private val appContext = context.applicationContext

    private fun prefs() = appContext.getSharedPreferences(CONTAINER, Context.MODE_PRIVATE)

    private fun string(key: String): String? = prefs().all[key] as? String

    private fun int(key: String): Int? = (prefs().all[key] as? Number)?.toInt()

    private fun bool(key: String, fallback: Boolean): Boolean =
        prefs().all[key] as? Boolean ?: fallback

    private fun idList(key: String, fallback: List<String>): List<String> {
        val raw = string(key) ?: return fallback
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return fallback
        val result = ArrayList<String>(array.length())
        for (index in 0 until array.length()) {
            val value = array.opt(index) as? String ?: continue
            if (value.isNotEmpty()) result.add(value)
        }
        return result
    }

    private fun stringSet(key: String): Set<String>? {
        val value = prefs().all[key] ?: return null
        if (value is Set<*>) {
            return value.mapNotNull { it as? String }.filter { it.isNotEmpty() }.toSet()
        }
        if (value !is String) return null
        val array = runCatching { JSONArray(value) }.getOrNull() ?: return null
        val result = LinkedHashSet<String>()
        for (index in 0 until array.length()) {
            val item = array.opt(index) as? String ?: continue
            if (item.isNotEmpty()) result.add(item)
        }
        return result
    }

    private fun encodeSet(values: Set<String>): String = JSONArray(values.sorted()).toString()

    private fun encodeList(values: List<String>): String = JSONArray(values).toString()

    // ---- 服务商 ----
    fun selectedProviderId(): String = string("selected_provider_id") ?: "preset_alidns_dns"

    fun setSelectedProviderId(id: String) = writeString("selected_provider_id", id)

    fun userProvidersRaw(): String? = string("user_providers_json")

    fun setUserProvidersRaw(json: String) = writeString("user_providers_json", json)

    // ---- 解析策略 ----
    fun resolutionModeRaw(): String = string("dns_resolution_mode") ?: "single"

    fun setResolutionModeRaw(value: String) = writeString("dns_resolution_mode", value)

    fun smartPredictionProviderIds(): List<String> =
        idList("smart_prediction_provider_ids", DEFAULT_RACE_IDS)

    fun setSmartPredictionProviderIds(ids: List<String>) =
        writeString("smart_prediction_provider_ids", encodeList(ids))

    fun parallelRaceProviderIds(): List<String> =
        idList("parallel_race_provider_ids", DEFAULT_RACE_IDS)

    fun setParallelRaceProviderIds(ids: List<String>) =
        writeString("parallel_race_provider_ids", encodeList(ids))

    fun primaryBackupProviderIds(): List<String> =
        idList("primary_backup_provider_ids", DEFAULT_RACE_IDS)

    fun setPrimaryBackupProviderIds(ids: List<String>) =
        writeString("primary_backup_provider_ids", encodeList(ids))

    fun providerIdsOf(mode: ResolutionMode): List<String> = when (mode) {
        ResolutionMode.SMART -> smartPredictionProviderIds()
        ResolutionMode.PARALLEL -> parallelRaceProviderIds()
        ResolutionMode.PRIMARY_BACKUP -> primaryBackupProviderIds()
        ResolutionMode.SINGLE -> emptyList()
    }

    fun setProviderIdsOf(mode: ResolutionMode, ids: List<String>) {
        when (mode) {
            ResolutionMode.SMART -> setSmartPredictionProviderIds(ids)
            ResolutionMode.PARALLEL -> setParallelRaceProviderIds(ids)
            ResolutionMode.PRIMARY_BACKUP -> setPrimaryBackupProviderIds(ids)
            ResolutionMode.SINGLE -> Unit
        }
    }

    fun presetDnsServiceRaw(): String = string("preset_dns_service") ?: "DNS"

    fun setPresetDnsServiceRaw(value: String) = writeString("preset_dns_service", value)

    fun raceTestDomain(): String = string("race_test_domain") ?: "mihoyo.com"

    // ---- 显示顺序与可见性 ----
    fun providerDisplayOrderIds(): List<String> =
        idList("provider_display_order_ids", emptyList())

    fun setProviderDisplayOrderIds(ids: List<String>) =
        writeString("provider_display_order_ids", encodeList(ids))

    fun homeVisibleProtocols(): Set<String> =
        stringSet("home_visible_protocols") ?: setOf("DNS", "DOH", "DOT")

    fun homeHiddenProviderIds(): Set<String> =
        stringSet("home_hidden_provider_ids") ?: emptySet()

    fun homeVisibleProviderIds(): Set<String> =
        stringSet("home_visible_provider_ids") ?: emptySet()

    fun setHomeProviderVisibility(
        visibleProtocols: Set<String>,
        hiddenProviderIds: Set<String>,
        visibleProviderIds: Set<String>,
    ) {
        prefs().edit()
            .putString("home_visible_protocols", encodeSet(visibleProtocols))
            .putString("home_hidden_provider_ids", encodeSet(hiddenProviderIds))
            .putString("home_visible_provider_ids", encodeSet(visibleProviderIds))
            .apply()
    }

    // ---- 缓存 ----
    fun cacheEnabled(): Boolean = bool("dns_cache_enabled_v2", true)

    fun cachePresetV4(): String? = string("dns_cache_preset_v4")

    fun cacheScalePercentV4(): Int? = int("dns_cache_scale_percent_v4")

    fun writeCachePolicy(enabled: Boolean, preset: String, scalePercent: Int) {
        prefs().edit()
            .putBoolean("dns_cache_enabled_v2", enabled)
            .putString("dns_cache_preset_v4", preset)
            .putLong("dns_cache_scale_percent_v4", scalePercent.coerceIn(10, 500).toLong())
            .apply()
    }

    private fun writeString(key: String, value: String) {
        prefs().edit().putString(key, value).apply()
    }

    companion object {
        const val CONTAINER = "dns_vpn_prefs"
        private val DEFAULT_RACE_IDS = listOf("preset_alidns_dns", "preset_dnspod_dns")
    }
}

/** 缓存策略（`DnsCachePolicy`）。 */
internal data class CachePolicy(val tier: CacheTier, val scalePercent: Int) {
    companion object {
        const val MIN_SCALE_PERCENT = 10
        const val MAX_SCALE_PERCENT = 500
        const val SCALE_STEP_PERCENT = 10
        const val MAX_TTL_SECONDS = 86400
        const val STALE_FALLBACK_SECONDS = 300
        const val SAMPLE_UPSTREAM_SECONDS = 300

        fun clampScale(percent: Int): Int {
            val rounded = Math.round(percent / SCALE_STEP_PERCENT.toFloat()) * SCALE_STEP_PERCENT
            return rounded.coerceIn(MIN_SCALE_PERCENT, MAX_SCALE_PERCENT)
        }

        fun effectiveTtl(upstreamSeconds: Int, scalePercent: Int): Int {
            val scaled = (upstreamSeconds * clampScale(scalePercent) + 50) / 100
            return scaled.coerceIn(0, MAX_TTL_SECONDS)
        }

        fun read(prefs: DnsPrefs): CachePolicy {
            val stored = CacheTier.fromStorage(prefs.cachePresetV4())
                ?: return CachePolicy(CacheTier.STANDARD, 100)
            if (!stored.isCustom) return CachePolicy(stored, stored.defaultScalePercent)
            return CachePolicy(CacheTier.CUSTOM, clampScale(prefs.cacheScalePercentV4() ?: 100))
        }

        fun formatScale(percent: Int): String {
            val clamped = clampScale(percent)
            if (clamped % 100 == 0) return (clamped / 100).toString()
            return String.format(java.util.Locale.US, "%.1f", clamped / 100.0)
        }
    }

    fun write(prefs: DnsPrefs, enabled: Boolean) {
        prefs.writeCachePolicy(
            enabled = enabled,
            preset = tier.storageValue,
            scalePercent = if (tier.isCustom) clampScale(scalePercent) else tier.defaultScalePercent,
        )
    }
}
