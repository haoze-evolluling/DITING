package com.haoze.diting.automation

import com.haoze.diting.composeshared.ComposePageChrome
import org.json.JSONObject

/** 自动化与配置页面共用的主题与文案快照（Flutter 侧生成）。 */
internal data class AutomationUiState(
    val chrome: ComposePageChrome,
    val strings: Map<String, String>,
    val page: String,
    val ruleId: String?,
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
        fun fromPayload(payload: Map<*, *>?): AutomationUiState {
            val chrome = ComposePageChrome.fromPayload(payload)
            val strings = parseStrings(payload?.get("stringsJson") as? String)
            val page = (payload?.get("page") as? String)?.takeIf { it.isNotEmpty() } ?: "automation"
            val ruleId = (payload?.get("ruleId") as? String)?.takeIf { it.isNotEmpty() }
            return AutomationUiState(chrome, strings, page, ruleId)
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

internal data class MockUserAgent(
    val value: String,
    val name: String = "",
    val isDefault: Boolean = false,
) {
    val displayName: String get() = if (name.trim().isEmpty()) value else name
}

internal data class SsidRule(
    val ssid: String,
    val cellular: Boolean = true,
    val wifi: Boolean = true,
    val delayMs: Int = 0,
) {
    val enabled: Boolean get() = cellular || wifi
}

internal data class ConfigSnapshot(
    val userAgents: List<MockUserAgent>,
    val selectedUserAgent: String?,
    val ssidRules: List<SsidRule>,
    val onDemand: Boolean,
)

internal data class AutomationRuleRecord(
    val id: String,
    val name: String,
    val enabled: Boolean,
    val priority: Int,
    val match: String,
    val spec: JSONObject,
    val lastRunAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
) {
    val triggerType: String
        get() = spec.optJSONObject("trigger")?.optString("type")?.takeIf { it.isNotEmpty() } ?: "manual"

    val conditions: List<JSONObject>
        get() {
            val array = spec.optJSONArray("conditions") ?: return emptyList()
            return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
        }

    val actions: List<JSONObject>
        get() {
            val array = spec.optJSONArray("actions") ?: return emptyList()
            return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
        }
}

internal data class AutomationProfileRecord(
    val id: String,
    val name: String,
    val payload: JSONObject,
    val createdAt: Long,
    val updatedAt: Long,
) {
    val workMode: String get() = payload.optString("workMode").ifEmpty { "normal" }
    val upstreamSet: String get() = payload.optString("upstreamSet")
}

internal data class AutomationEventRecord(
    val id: Int,
    val ts: Long,
    val ruleId: String,
    val event: String,
    val outcome: String,
)

internal enum class SsidMatchState { DISABLED, UNKNOWN, NO_WIFI, MATCHED, UNMATCHED }

internal data class SsidDecision(
    val state: SsidMatchState,
    val rule: SsidRule? = null,
)

internal fun decideSsid(
    enabled: Boolean,
    rules: List<SsidRule>,
    currentSsid: String?,
): SsidDecision {
    if (!enabled) return SsidDecision(SsidMatchState.DISABLED)
    if (currentSsid == null) return SsidDecision(SsidMatchState.UNKNOWN)
    if (currentSsid.isEmpty()) return SsidDecision(SsidMatchState.NO_WIFI)
    val matched = rules.firstOrNull { it.ssid == currentSsid }
    return if (matched != null) {
        SsidDecision(SsidMatchState.MATCHED, matched)
    } else {
        SsidDecision(SsidMatchState.UNMATCHED)
    }
}
