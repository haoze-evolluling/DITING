package com.haoze.diting.rulespages

import com.haoze.diting.composeshared.ComposePageChrome
import org.json.JSONObject

/** 「规则与订阅」页面共用的主题与文案快照（Flutter 侧生成）。 */
internal data class RulesUiState(
    val chrome: ComposePageChrome,
    val strings: Map<String, String>,
    val page: String,
    val kind: String,
    val subscriptionId: Int?,
    val prefillUrl: String?,
    val domain: String?,
) {
    fun text(key: String, fallback: String = ""): String =
        strings[key]?.takeIf { it.isNotEmpty() } ?: fallback

    fun template(key: String, values: Map<String, Any?>): String {
        var result = text(key)
        for ((name, value) in values) {
            result = result.replace("{$name}", value?.toString() ?: "")
        }
        return result
    }

    companion object {
        fun fromPayload(payload: Map<*, *>?): RulesUiState {
            val chrome = ComposePageChrome.fromPayload(payload)
            val strings = parseStrings(payload?.get("stringsJson") as? String)
            val page = (payload?.get("page") as? String)?.takeIf { it.isNotEmpty() } ?: "rules"
            val kind = (payload?.get("kind") as? String)?.takeIf { it.isNotEmpty() } ?: "block"
            val subscriptionId = (payload?.get("subscriptionId") as? Number)?.toInt()
            val prefillUrl = (payload?.get("prefillUrl") as? String)?.takeIf { it.isNotEmpty() }
            val domain = (payload?.get("domain") as? String)?.takeIf { it.isNotEmpty() }
            return RulesUiState(chrome, strings, page, kind, subscriptionId, prefillUrl, domain)
        }

        private fun parseStrings(raw: String?): Map<String, String> {
            if (raw.isNullOrEmpty()) return emptyMap()
            return runCatching {
                val json = JSONObject(raw)
                val result = HashMap<String, String>()
                val keys = json.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = json.optString(key)
                    if (value.isNotEmpty()) result[key] = value
                }
                result
            }.getOrDefault(emptyMap())
        }
    }
}

internal fun Map<*, *>.str(key: String): String = (this[key] as? String) ?: ""

internal fun Map<*, *>.strOrNull(key: String): String? =
    (this[key] as? String)?.takeIf { it.isNotEmpty() }

internal fun Map<*, *>.int(key: String, fallback: Int = 0): Int =
    (this[key] as? Number)?.toInt() ?: fallback

internal fun Map<*, *>.intOrNull(key: String): Int? = (this[key] as? Number)?.toInt()

internal fun Map<*, *>.long(key: String, fallback: Long = 0L): Long =
    (this[key] as? Number)?.toLong() ?: fallback

internal fun Map<*, *>.bool(key: String, fallback: Boolean = false): Boolean =
    this[key] as? Boolean ?: fallback

internal fun Map<*, *>.map(key: String): Map<*, *>? = this[key] as? Map<*, *>

internal fun Map<*, *>.list(key: String): List<*> = (this[key] as? List<*>) ?: emptyList<Any?>()

internal fun Map<*, *>.mapList(key: String): List<Map<*, *>> =
    list(key).mapNotNull { it as? Map<*, *> }

internal data class RuleItem(
    val id: String,
    val pattern: String,
    val target: String?,
    val source: String,
    val enabled: Boolean,
    val important: Boolean,
    val group: String?,
    val subscriptionName: String?,
) {
    companion object {
        fun from(raw: Map<*, *>): RuleItem = RuleItem(
            id = raw.str("id"),
            pattern = raw.str("pattern"),
            target = raw.strOrNull("target"),
            source = raw.str("source").ifEmpty { "user" },
            enabled = raw.bool("enabled", true),
            important = raw.bool("important"),
            group = raw.strOrNull("group"),
            subscriptionName = raw.strOrNull("subscriptionName"),
        )
    }
}

internal data class SubscriptionEntry(
    val id: Int,
    val name: String,
    val url: String,
    val enabled: Boolean,
    val ruleCount: Int,
    val sourceType: String,
    val importState: String,
    val importError: String?,
    val consecutiveFailureCount: Int,
    val lastUpdated: Long,
    val lastAttemptAt: Long,
    val isRemote: Boolean,
    val isFailed: Boolean,
    val isImporting: Boolean,
    val health: String,
    val groupId: Int?,
    val groupName: String?,
    val groupKey: String,
    val mirrorTemplate: String?,
    val mirrorFallback: Boolean,
) {
    companion object {
        fun from(raw: Map<*, *>): SubscriptionEntry = SubscriptionEntry(
            id = raw.int("id"),
            name = raw.str("name"),
            url = raw.str("url"),
            enabled = raw.bool("enabled", true),
            ruleCount = raw.int("ruleCount"),
            sourceType = raw.str("sourceType").ifEmpty { "remote" },
            importState = raw.str("importState"),
            importError = raw.strOrNull("importError"),
            consecutiveFailureCount = raw.int("consecutiveFailureCount"),
            lastUpdated = raw.long("lastUpdated"),
            lastAttemptAt = raw.long("lastAttemptAt"),
            isRemote = raw.bool("isRemote", true),
            isFailed = raw.bool("isFailed"),
            isImporting = raw.bool("isImporting"),
            health = raw.str("health").ifEmpty { "ok" },
            groupId = raw.intOrNull("groupId"),
            groupName = raw.strOrNull("groupName"),
            groupKey = raw.str("groupKey"),
            mirrorTemplate = raw.strOrNull("mirrorTemplate"),
            mirrorFallback = raw.bool("mirrorFallback", true),
        )
    }
}

internal data class SubscriptionGroup(
    val id: Int,
    val name: String,
    val autoUpdateEnabled: Boolean,
) {
    companion object {
        fun from(raw: Map<*, *>): SubscriptionGroup = SubscriptionGroup(
            id = raw.int("id"),
            name = raw.str("name"),
            autoUpdateEnabled = raw.bool("autoUpdateEnabled", true),
        )
    }
}

internal data class SubscriptionUpdateState(
    val updatingIds: Set<Int>,
    val updatingAll: Boolean,
    val progress: Float,
    val currentIndex: Int,
    val totalCount: Int,
    val progressVisible: Boolean,
    val cardProgressId: Int?,
    val cardProgress: Float,
    val cardProgressVisible: Boolean,
    val lastMessage: String?,
) {
    val isBusy: Boolean get() = updatingAll || updatingIds.isNotEmpty()

    companion object {
        val idle = SubscriptionUpdateState(
            updatingIds = emptySet(),
            updatingAll = false,
            progress = 0f,
            currentIndex = 0,
            totalCount = 0,
            progressVisible = false,
            cardProgressId = null,
            cardProgress = 0f,
            cardProgressVisible = false,
            lastMessage = null,
        )

        fun from(raw: Map<*, *>?): SubscriptionUpdateState {
            if (raw == null) return idle
            val ids = raw.list("updatingIds").mapNotNull { (it as? Number)?.toInt() }.toSet()
            return SubscriptionUpdateState(
                updatingIds = ids,
                updatingAll = raw.bool("updatingAll"),
                progress = (raw["progress"] as? Number)?.toFloat() ?: 0f,
                currentIndex = raw.int("currentIndex"),
                totalCount = raw.int("totalCount"),
                progressVisible = raw.bool("progressVisible"),
                cardProgressId = raw.intOrNull("cardProgressId"),
                cardProgress = (raw["cardProgress"] as? Number)?.toFloat() ?: 0f,
                cardProgressVisible = raw.bool("cardProgressVisible"),
                lastMessage = raw.strOrNull("lastMessage"),
            )
        }
    }
}

internal data class MirrorTemplate(
    val id: Int,
    val name: String,
    val template: String,
) {
    companion object {
        fun from(raw: Map<*, *>): MirrorTemplate = MirrorTemplate(
            id = raw.int("id"),
            name = raw.str("name"),
            template = raw.str("template"),
        )
    }
}

internal data class RuleVersion(
    val id: Int,
    val hash: String,
    val ruleCount: Int,
    val createdAt: Long,
) {
    companion object {
        fun from(raw: Map<*, *>): RuleVersion = RuleVersion(
            id = raw.int("id"),
            hash = raw.str("hash"),
            ruleCount = raw.int("ruleCount"),
            createdAt = raw.long("createdAt"),
        )
    }
}

internal data class RuleControlState(
    val domainRules: Boolean,
    val withTunnel: Boolean,
    val caReady: Boolean,
    val httpInspectionEnabled: Boolean,
    val addressRulesEnabled: Boolean,
    val inspectionAppsCount: Int,
    val dynamicBlockEnabled: Boolean,
    val blockMode: String,
) {
    companion object {
        fun from(raw: Map<*, *>): RuleControlState = RuleControlState(
            domainRules = raw.bool("domainRules", true),
            withTunnel = raw.bool("withTunnel"),
            caReady = raw.bool("caReady"),
            httpInspectionEnabled = raw.bool("httpInspectionEnabled"),
            addressRulesEnabled = raw.bool("addressRulesEnabled"),
            inspectionAppsCount = raw.int("inspectionAppsCount"),
            dynamicBlockEnabled = raw.bool("dynamicBlockEnabled"),
            blockMode = raw.str("blockMode").ifEmpty { "nxdomain" },
        )
    }
}

internal data class BlockResponseState(
    val mode: String,
    val enabled: Boolean,
    val threshold: Int,
    val window: Int,
    val duration: Int,
) {
    companion object {
        fun from(raw: Map<*, *>): BlockResponseState = BlockResponseState(
            mode = raw.str("mode").ifEmpty { "nxdomain" },
            enabled = raw.bool("enabled"),
            threshold = raw.int("threshold", 3),
            window = raw.int("window", 60),
            duration = raw.int("duration", 600),
        )
    }
}

internal data class RuleTestRewrite(
    val cname: String?,
    val ip4: String?,
    val ip6: String?,
) {
    val isEmpty: Boolean get() = cname.isNullOrEmpty() && ip4.isNullOrEmpty() && ip6.isNullOrEmpty()

    val entries: List<String>
        get() = buildList {
            if (!cname.isNullOrEmpty()) add("CNAME → $cname")
            if (!ip4.isNullOrEmpty()) add("A → $ip4")
            if (!ip6.isNullOrEmpty()) add("AAAA → $ip6")
        }

    companion object {
        fun from(raw: Map<*, *>?): RuleTestRewrite? {
            if (raw == null) return null
            return RuleTestRewrite(
                cname = raw.strOrNull("cname"),
                ip4 = raw.strOrNull("ip4"),
                ip6 = raw.strOrNull("ip6"),
            )
        }
    }
}

internal data class RuleTestResult(
    val action: String,
    val blocked: Boolean,
    val reason: String,
    val rewrite: RuleTestRewrite?,
) {
    val matchedRule: String?
        get() = if (reason.isEmpty() || reason == "__ALLOW__") null else reason

    companion object {
        fun from(raw: Map<*, *>): RuleTestResult = RuleTestResult(
            action = raw.str("action").ifEmpty { "pass" },
            blocked = raw.bool("blocked"),
            reason = raw.str("reason"),
            rewrite = RuleTestRewrite.from(raw.map("rewrite")),
        )
    }
}

internal data class AutoUpdateState(
    val enabled: Boolean,
    val intervalHours: Int,
    val schedule: String,
    val timeMinutes: Int,
    val isCustom: Boolean,
    val groups: List<SubscriptionGroup>?,
    val nextText: String,
    val lastText: String,
    val presetHours: List<Int>,
    val minInterval: Int,
    val maxInterval: Int,
) {
    companion object {
        fun from(raw: Map<*, *>): AutoUpdateState = AutoUpdateState(
            enabled = raw.bool("enabled"),
            intervalHours = raw.int("intervalHours", 24),
            schedule = raw.str("schedule").ifEmpty { "interval" },
            timeMinutes = raw.int("timeMinutes"),
            isCustom = raw.bool("isCustom"),
            groups = if (raw.containsKey("groups")) raw.mapList("groups").map { SubscriptionGroup.from(it) } else null,
            nextText = raw.str("nextText"),
            lastText = raw.str("lastText"),
            presetHours = raw.list("presetHours").mapNotNull { (it as? Number)?.toInt() },
            minInterval = raw.int("minInterval", 1),
            maxInterval = raw.int("maxInterval", 168),
        )
    }
}

internal data class OtherModeState(
    val mode: String,
    val entries: List<SubscriptionEntry>,
    val currentKeys: Set<String>,
    val error: String?,
) {
    companion object {
        fun from(raw: Map<*, *>): OtherModeState = OtherModeState(
            mode = raw.str("mode").ifEmpty { "normal" },
            entries = raw.mapList("entries").map { SubscriptionEntry.from(it) },
            currentKeys = raw.list("currentKeys").mapNotNull { it as? String }.toSet(),
            error = raw.strOrNull("error"),
        )
    }
}

internal data class SubscriptionEditLoad(
    val entry: SubscriptionEntry?,
    val groups: List<SubscriptionGroup>,
    val templates: List<MirrorTemplate>,
) {
    companion object {
        fun from(raw: Map<*, *>): SubscriptionEditLoad = SubscriptionEditLoad(
            entry = raw.map("entry")?.let { SubscriptionEntry.from(it) },
            groups = raw.mapList("groups").map { SubscriptionGroup.from(it) },
            templates = raw.mapList("templates").map { MirrorTemplate.from(it) },
        )
    }
}

internal data class VersionsLoadState(
    val entries: List<SubscriptionEntry>,
    val available: Boolean,
    val error: String?,
) {
    companion object {
        fun from(raw: Map<*, *>): VersionsLoadState = VersionsLoadState(
            entries = raw.mapList("entries").map { SubscriptionEntry.from(it) },
            available = raw.bool("available"),
            error = raw.strOrNull("error"),
        )
    }
}

internal data class VersionsHistoryState(
    val available: Boolean,
    val versions: List<RuleVersion>,
) {
    companion object {
        fun from(raw: Map<*, *>): VersionsHistoryState = VersionsHistoryState(
            available = raw.bool("available"),
            versions = raw.mapList("versions").map { RuleVersion.from(it) },
        )
    }
}

internal data class VersionDiffState(
    val addedCount: Int,
    val removedCount: Int,
    val added: List<String>,
    val removed: List<String>,
    val error: String?,
) {
    companion object {
        fun from(raw: Map<*, *>): VersionDiffState = VersionDiffState(
            addedCount = raw.int("addedCount"),
            removedCount = raw.int("removedCount"),
            added = raw.list("added").mapNotNull { it as? String },
            removed = raw.list("removed").mapNotNull { it as? String },
            error = raw.strOrNull("error"),
        )
    }
}

internal data class MirrorTemplatesState(
    val hasError: Boolean,
    val templates: List<MirrorTemplate>,
    val globalEnabled: Boolean,
    val globalTemplate: String?,
) {
    companion object {
        fun from(raw: Map<*, *>): MirrorTemplatesState = MirrorTemplatesState(
            hasError = raw.bool("hasError"),
            templates = raw.mapList("templates").map { MirrorTemplate.from(it) },
            globalEnabled = raw.bool("globalEnabled"),
            globalTemplate = raw.strOrNull("globalTemplate"),
        )
    }
}

internal fun formatCount(value: Int): String {
    val digits = kotlin.math.abs(value).toString()
    val buffer = StringBuilder(if (value < 0) "-" else "")
    for (index in digits.indices) {
        if (index > 0 && (digits.length - index) % 3 == 0) buffer.append(',')
        buffer.append(digits[index])
    }
    return buffer.toString()
}

internal fun formatTimestamp(epochMs: Long): String {
    val time = java.util.Calendar.getInstance().apply { timeInMillis = epochMs }
    fun two(value: Int) = value.toString().padStart(2, '0')
    return "${two(time.get(java.util.Calendar.MONTH) + 1)}-${two(time.get(java.util.Calendar.DAY_OF_MONTH))} " +
        "${two(time.get(java.util.Calendar.HOUR_OF_DAY))}:${two(time.get(java.util.Calendar.MINUTE))}"
}

internal fun formatVersionTime(epochMs: Long): String {
    val time = java.util.Calendar.getInstance().apply { timeInMillis = epochMs }
    fun two(value: Int) = value.toString().padStart(2, '0')
    return "${time.get(java.util.Calendar.YEAR)}-${two(time.get(java.util.Calendar.MONTH) + 1)}-" +
        "${two(time.get(java.util.Calendar.DAY_OF_MONTH))} " +
        "${two(time.get(java.util.Calendar.HOUR_OF_DAY))}:${two(time.get(java.util.Calendar.MINUTE))}"
}

internal fun subscriptionFileNameOf(uri: String): String {
    val parsed = android.net.Uri.parse(uri)
    val segment = parsed.pathSegments.lastOrNull()
    return if (segment.isNullOrEmpty()) uri else segment
}
