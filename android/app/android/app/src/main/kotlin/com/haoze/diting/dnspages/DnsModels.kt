package com.haoze.diting.dnspages

import org.json.JSONArray
import org.json.JSONObject

/** 与服务商协议枚举一致：`ProviderProtocol`（DNS / DoH / DoT）。 */
internal enum class ProviderProtocol(val storageValue: String, val label: String) {
    DNS("DNS", "DNS"),
    DOH("DOH", "DoH"),
    DOT("DOT", "DoT");

    companion object {
        fun fromStorage(value: String?): ProviderProtocol? {
            val upper = value?.uppercase() ?: return null
            return entries.firstOrNull { it.storageValue == upper }
        }
    }
}

/** 解析策略模式（`ResolutionMode`）。 */
internal enum class ResolutionMode(val storageValue: String) {
    SINGLE("single"),
    SMART("smart_prediction"),
    PARALLEL("parallel_race"),
    PRIMARY_BACKUP("primary_backup");

    val isSingle: Boolean get() = this == SINGLE

    companion object {
        fun fromStorage(value: String?): ResolutionMode =
            entries.firstOrNull { it.storageValue == value } ?: SINGLE
    }
}

/** DNS 缓存档位（`DnsCacheTier`）。 */
internal enum class CacheTier(val storageValue: String, val defaultScalePercent: Int) {
    CONSERVATIVE("conservative", 50),
    STANDARD("standard", 100),
    AGGRESSIVE("aggressive", 200),
    CUSTOM("custom", 100);

    val isCustom: Boolean get() = this == CUSTOM

    companion object {
        fun fromStorage(value: String?): CacheTier? =
            entries.firstOrNull { it.storageValue == value }
    }
}

/** 服务商条目（预设来自 Flutter 下发的清单，自定义来自 `user_providers_json`）。 */
internal data class ProviderEntry(
    val id: String,
    val name: String,
    val protocol: ProviderProtocol,
    val url: String = "",
    val host: String = "",
    val port: Int = 853,
) {
    val address: String
        get() = if (protocol == ProviderProtocol.DOH) url else joinHostPort(host, port)
}

/** 目录中的服务商（带是否预设标记）。 */
internal data class ProviderItem(
    val id: String,
    val name: String,
    val protocol: ProviderProtocol,
    val address: String,
    val isPreset: Boolean,
)

internal fun joinHostPort(host: String, port: Int): String =
    if (host.contains(':') && !host.startsWith("[")) "[$host]:$port" else "$host:$port"

internal fun stripBrackets(value: String): String {
    var result = value
    if (result.startsWith("[")) result = result.substring(1)
    if (result.endsWith("]")) result = result.substring(0, result.length - 1)
    return result
}

internal fun defaultPortOf(protocol: ProviderProtocol): Int =
    if (protocol == ProviderProtocol.DOT) 853 else 53

/** 复刻 Rust `split_address`：把地址拆成 url / host / port。 */
internal fun splitAddress(protocol: ProviderProtocol, address: String): Triple<String, String, Int> {
    val trimmed = address.trim()
    if (protocol == ProviderProtocol.DOH) return Triple(trimmed, "", 853)
    val separator = trimmed.lastIndexOf(':')
    if (separator <= 0) return Triple("", trimmed, defaultPortOf(protocol))
    val host = trimmed.substring(0, separator)
    val port = trimmed.substring(separator + 1).toIntOrNull() ?: defaultPortOf(protocol)
    return Triple("", host, port)
}

/** 复刻 Rust `parse_user_providers`：容错解析 `user_providers_json`。 */
internal fun parseUserProviders(raw: String?): List<ProviderEntry> {
    if (raw.isNullOrEmpty()) return emptyList()
    val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    val result = ArrayList<ProviderEntry>(array.length())
    for (index in 0 until array.length()) {
        val record = array.optJSONObject(index) ?: continue
        val protocol = ProviderProtocol.fromStorage(record.optStringOrNull("protocol")) ?: continue
        val id = record.optStringOrNull("id") ?: continue
        val name = record.optStringOrNull("name") ?: continue
        if (id.isEmpty() || name.isEmpty()) continue
        val url = (record.optStringOrNull("url") ?: "").trim()
        val host = (record.optStringOrNull("host") ?: "").trim()
        val port = if (record.has("port") && !record.isNull("port")) {
            record.optInt("port", defaultPortOf(protocol))
        } else {
            defaultPortOf(protocol)
        }
        if (protocol == ProviderProtocol.DOH) {
            if (!url.lowercase().startsWith("https://")) continue
            result.add(ProviderEntry(id, name, protocol, url = url, host = "", port = port))
        } else {
            if (host.isEmpty() || port !in 1..65535) continue
            result.add(ProviderEntry(id, name, protocol, url = "", host = host, port = port))
        }
    }
    return result
}

/** 复刻 Rust `encode_user_providers`：字段顺序 id/name/protocol/url/host/port。 */
internal fun encodeUserProviders(providers: List<ProviderEntry>): String {
    val array = JSONArray()
    for (provider in providers) {
        val record = JSONObject()
        record.put("id", provider.id)
        record.put("name", provider.name)
        record.put("protocol", provider.protocol.storageValue)
        record.put("url", provider.url)
        record.put("host", provider.host)
        record.put("port", provider.port)
        array.put(record)
    }
    return array.toString()
}

/** 复刻 Rust `upsert_user_provider`：同 id 覆盖，否则追加到末尾。 */
internal fun upsertUserProvider(
    providers: List<ProviderEntry>,
    id: String,
    name: String,
    protocol: ProviderProtocol,
    address: String,
): List<ProviderEntry> {
    val (url, host, port) = splitAddress(protocol, address)
    val record = ProviderEntry(id, name.trim(), protocol, url = url, host = host, port = port)
    val output = ArrayList<ProviderEntry>(providers.size + 1)
    var replaced = false
    for (provider in providers) {
        if (provider.id == id) {
            output.add(record)
            replaced = true
        } else {
            output.add(provider)
        }
    }
    if (!replaced) output.add(record)
    return output
}

internal fun parsePresetProviders(raw: String?): List<ProviderEntry> {
    if (raw.isNullOrEmpty()) return emptyList()
    val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    val result = ArrayList<ProviderEntry>(array.length())
    for (index in 0 until array.length()) {
        val record = array.optJSONObject(index) ?: continue
        val id = record.optStringOrNull("id") ?: continue
        val name = record.optStringOrNull("name") ?: continue
        val protocol = ProviderProtocol.fromStorage(record.optStringOrNull("protocol")) ?: continue
        result.add(
            ProviderEntry(
                id = id,
                name = name,
                protocol = protocol,
                url = record.optStringOrNull("url") ?: "",
                host = record.optStringOrNull("host") ?: "",
                port = record.optInt("port", defaultPortOf(protocol)),
            ),
        )
    }
    return result
}

/** 构建服务商目录：预设在前，自定义在后（与 `buildProviderCatalog` 一致）。 */
internal fun buildProviderCatalog(
    presets: List<ProviderEntry>,
    userProvidersRaw: String?,
): List<ProviderItem> {
    val items = ArrayList<ProviderItem>(presets.size + 4)
    for (preset in presets) {
        items.add(ProviderItem(preset.id, preset.name, preset.protocol, preset.address, true))
    }
    for (entry in parseUserProviders(userProvidersRaw)) {
        items.add(ProviderItem(entry.id, entry.name, entry.protocol, entry.address, false))
    }
    return items
}

/** 按显示顺序排列目录（`orderedProviders`）。 */
internal fun orderedProviders(catalog: List<ProviderItem>, order: List<String>): List<ProviderItem> {
    val byId = catalog.associateBy { it.id }
    val arranged = order.mapNotNull { byId[it] }
    val arrangedIds = arranged.map { it.id }.toSet()
    return arranged + catalog.filter { it.id !in arrangedIds }
}

/** 重排分组内 id，保持它们在完整顺序中的原槽位（`reorderProviderIds`）。 */
internal fun reorderProviderIds(
    order: List<String>,
    groupIds: List<String>,
    oldIndex: Int,
    newIndex: Int,
): List<String> {
    val moved = groupIds.toMutableList()
    val item = moved.removeAt(oldIndex)
    moved.add(newIndex, item)
    val slots = order.indices.filter { groupIds.contains(order[it]) }
    val next = order.toMutableList()
    var index = 0
    while (index < slots.size && index < moved.size) {
        next[slots[index]] = moved[index]
        index += 1
    }
    return next
}

/** 复刻 `presetIdForProtocol`：只对阿里云 / 腾讯云两家预设做协议切换映射。 */
internal fun presetIdForProtocol(
    id: String,
    target: ProviderProtocol,
    presets: List<ProviderEntry>,
    switchableNames: Set<String>,
): String {
    val preset = presets.firstOrNull { it.id == id }
    if (preset == null || !switchableNames.contains(preset.name)) return id
    return presets.firstOrNull { it.name == preset.name && it.protocol == target }?.id ?: id
}

internal fun JSONObject.optStringOrNull(key: String): String? =
    if (!has(key) || isNull(key)) null else optString(key)

internal fun String.template(key: String, value: String): String = replace("{$key}", value)
