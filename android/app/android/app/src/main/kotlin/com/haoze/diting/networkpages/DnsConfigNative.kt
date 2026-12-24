package com.haoze.diting.networkpages

import org.json.JSONArray
import org.json.JSONObject

internal data class PresetProvider(
    val id: String,
    val name: String,
    val protocol: String,
    val url: String,
    val host: String,
    val port: Int,
)

internal data class PresetBootstrap(
    val id: String,
    val name: String,
    val ip: String,
)

internal data class DnsProviderRow(
    val id: String,
    val name: String,
    val protocol: String,
    val url: String,
    val host: String,
    val port: Int,
)

internal data class DnsConfigResult(
    val mode: String,
    val document: String,
    val providers: List<DnsProviderRow>,
)

internal fun parsePresetProviders(raw: String?): List<PresetProvider> {
    if (raw.isNullOrEmpty()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(
                    PresetProvider(
                        id = item.optString("id"),
                        name = item.optString("name"),
                        protocol = item.optString("protocol", "DNS"),
                        url = item.optString("url"),
                        host = item.optString("host"),
                        port = item.optInt("port", 853),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())
}

internal fun parsePresetBootstrap(raw: String?): List<PresetBootstrap> {
    if (raw.isNullOrEmpty()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(
                    PresetBootstrap(
                        id = item.optString("id"),
                        name = item.optString("name"),
                        ip = item.optString("ip"),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())
}

/**
 * 把 Flutter 侧 `RustDnsConfigCore.buildTunnel` 的输入按相同字节布局打包，
 * 交给 Rust 内核的 `diting_dns_config_core_tunnel` 生成隧道文档。
 */
internal class DnsConfigPacker(
    private val prefs: android.content.SharedPreferences,
    private val uiPrefs: android.content.SharedPreferences,
    private val presetProviders: List<PresetProvider>,
    private val presetBootstrap: List<PresetBootstrap>,
) {
    fun pack(): ByteArray {
        val writer = ByteWriter()
        val bootstrapEnabled = prefs.getBoolean("bootstrap_enabled", true)
        val cacheEnabled = prefs.getBoolean("dns_cache_enabled_v2", true)
        val dynamicEnabled = prefs.getBoolean("dynamic_block_response_enabled", true)
        val blockHttps = uiPrefs.getBoolean(KEY_BLOCK_HTTPS_SVCB, false)
        val rebinding = uiPrefs.getBoolean(KEY_REBINDING_PROTECTION, false)
        val dns64 = uiPrefs.getBoolean(KEY_DNS64_ENABLED, false)
        val rateEnabled = uiPrefs.getBoolean(KEY_RATE_LIMIT_ENABLED, false)
        val flags =
            (if (bootstrapEnabled) 0x1 else 0) or
                (if (cacheEnabled) 0x2 else 0) or
                (if (dynamicEnabled) 0x10 else 0) or
                (if (blockHttps) 0x20 else 0) or
                (if (rebinding) 0x40 else 0) or
                (if (dns64) 0x80 else 0)
        writer.u8(flags)
        writer.u8(if (rateEnabled) 0x1 else 0)
        writer.utf8(prefs.getString("dns_resolution_mode", null) ?: "single")
        writer.utf8(prefs.getString("selected_provider_id", null) ?: "preset_alidns_dns")
        writer.strings(idList(prefs, "smart_prediction_provider_ids", DEFAULT_RACE_IDS))
        writer.strings(idList(prefs, "parallel_race_provider_ids", DEFAULT_RACE_IDS))
        writer.strings(idList(prefs, "primary_backup_provider_ids", DEFAULT_RACE_IDS))
        writer.optionalUtf8(prefs.getString("user_providers_json", null))
        writer.strings(
            idList(
                prefs,
                "bootstrap_preset_ids",
                listOf("preset_volcengine", "preset_dnspod", "preset_alidns"),
            ),
        )
        writer.optionalUtf8(prefs.getString("bootstrap_custom_json", null))
        writer.utf8(prefs.getString("block_response_mode", null) ?: "nxdomain")
        writer.i32(cacheScalePercent(prefs))
        writer.i32(prefs.getInt("dynamic_block_request_threshold", 3))
        writer.i32(prefs.getInt("dynamic_block_window_seconds", 60))
        writer.i32(prefs.getInt("dynamic_block_nxdomain_duration_seconds", 600))
        writer.i32(RateLimitSettings.clampRate(uiPrefs.getInt(KEY_RATE_LIMIT_RATE, 50)))
        writer.i32(RateLimitSettings.clampBurst(uiPrefs.getInt(KEY_RATE_LIMIT_BURST, 100)))
        writer.providerRows(presetProviders)
        writer.bootstrapRows(presetBootstrap)
        return writer.toByteArray()
    }

    private fun idList(
        prefs: android.content.SharedPreferences,
        key: String,
        fallback: List<String>,
    ): List<String> {
        val raw = prefs.getString(key, null) ?: return fallback
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val value = array.optString(index)
                    if (value.isNotEmpty()) add(value)
                }
            }
        }.getOrElse { fallback }
    }

    private fun cacheScalePercent(prefs: android.content.SharedPreferences): Int {
        val tier = prefs.getString("dns_cache_preset_v4", null)
        return when (tier) {
            "conservative" -> 50
            "standard" -> 100
            "aggressive" -> 200
            "custom" -> {
                val stored = (prefs.all["dns_cache_scale_percent_v4"] as? Number)?.toInt() ?: 100
                val rounded = ((stored + 5) / 10) * 10
                rounded.coerceIn(10, 500)
            }
            else -> 100
        }
    }

    companion object {
        private val DEFAULT_RACE_IDS = listOf("preset_alidns_dns", "preset_dnspod_dns")
    }
}

private class ByteWriter {
    private val out = java.io.ByteArrayOutputStream()

    fun u8(value: Int) {
        out.write(value and 0xFF)
    }

    fun u32(value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 24) and 0xFF)
    }

    fun i32(value: Int) = u32(value)

    fun utf8(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        u32(bytes.size)
        out.write(bytes)
    }

    fun optionalUtf8(value: String?) {
        if (value == null) u32(-1) else utf8(value)
    }

    fun strings(values: List<String>) {
        u32(values.size)
        for (value in values) utf8(value)
    }

    fun providerRows(rows: List<PresetProvider>) {
        u32(rows.size)
        for (row in rows) {
            utf8(row.id)
            utf8(row.name)
            utf8(row.protocol)
            utf8(row.url)
            utf8(row.host)
            i32(row.port)
        }
    }

    fun bootstrapRows(rows: List<PresetBootstrap>) {
        u32(rows.size)
        for (row in rows) {
            utf8(row.id)
            utf8(row.name)
            utf8(row.ip)
        }
    }

    fun toByteArray(): ByteArray = out.toByteArray()
}

private class ByteReader(private val bytes: ByteArray) {
    private var offset = 0

    fun u8(): Int = bytes[offset++].toInt() and 0xFF

    fun u32(): Int {
        val value = (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
        offset += 4
        return value
    }

    fun i32(): Int = u32()

    fun string(): String {
        val length = u32()
        val text = String(bytes, offset, length, Charsets.UTF_8)
        offset += length
        return text
    }

    fun providerRows(): List<DnsProviderRow> {
        val count = u32()
        return buildList {
            repeat(count) {
                add(
                    DnsProviderRow(
                        id = string(),
                        name = string(),
                        protocol = string(),
                        url = string(),
                        host = string(),
                        port = i32(),
                    ),
                )
            }
        }
    }

    fun skipBootstrapRows() {
        val count = u32()
        repeat(count) {
            string()
            string()
            string()
        }
    }
}

/** `libditing_native.so` 中 DNS 配置内核的 JNI 入口。 */
internal class DnsConfigNative private constructor() {
    external fun tunnel(request: ByteArray): ByteArray?

    fun build(packed: ByteArray): DnsConfigResult? {
        val reply = tunnel(packed) ?: return null
        val reader = ByteReader(reply)
        val magic = reader.u32()
        val abi = reader.u32()
        if (magic != PAYLOAD_MAGIC || abi != ABI_VERSION) return null
        val mode = reader.string()
        val document = reader.string()
        val providers = reader.providerRows()
        reader.skipBootstrapRows()
        return DnsConfigResult(mode = mode, document = document, providers = providers)
    }

    companion object {
        private const val PAYLOAD_MAGIC = 0x31434444
        private const val ABI_VERSION = 4

        private val instance: DnsConfigNative? = runCatching {
            System.loadLibrary("diting_native")
            DnsConfigNative()
        }.getOrNull()

        fun buildDocument(packed: ByteArray): DnsConfigResult? = instance?.build(packed)
    }
}
