package com.haoze.diting.apprules

internal data class AppScopedRule(
    val id: Long,
    val pattern: String,
    val kind: String,
    val important: Boolean,
    val enabled: Boolean,
)

internal data class AppScopedRulesResult(
    val available: Boolean,
    val error: String,
    val block: List<AppScopedRule>,
    val allow: List<AppScopedRule>,
    val fullBlock: Boolean,
) {
    val all: List<AppScopedRule> get() = block + allow

    companion object {
        fun unavailable(error: String = ""): AppScopedRulesResult = AppScopedRulesResult(
            available = false,
            error = error,
            block = emptyList(),
            allow = emptyList(),
            fullBlock = false,
        )
    }
}

internal sealed interface ScopedRulesState {
    data object Loading : ScopedRulesState
    data class Ready(val value: AppScopedRulesResult) : ScopedRulesState
}

internal interface AppRulesRuleGateway {
    suspend fun load(packageName: String): AppScopedRulesResult
    suspend fun addRule(packageName: String, kind: String, pattern: String): Boolean
    suspend fun toggleRule(packageName: String, kind: String, id: Long, enabled: Boolean)
    suspend fun deleteRule(packageName: String, kind: String, id: Long)
    suspend fun setFullBlock(packageName: String, enabled: Boolean): Boolean
}

internal class FlutterAppRulesRuleGateway : AppRulesRuleGateway {
    override suspend fun load(packageName: String): AppScopedRulesResult {
        val result = AppRulesBridge.request(
            "loadScoped",
            mapOf("packageName" to packageName),
        ).getOrNull() ?: return AppScopedRulesResult.unavailable()
        val available = result["available"] == true
        if (!available) {
            return AppScopedRulesResult.unavailable("${result["error"] ?: ""}")
        }
        return AppScopedRulesResult(
            available = true,
            error = "${result["error"] ?: ""}",
            block = parseRules(result["block"], "block"),
            allow = parseRules(result["allow"], "allow"),
            fullBlock = result["fullBlock"] == true,
        )
    }

    override suspend fun addRule(packageName: String, kind: String, pattern: String): Boolean {
        val result = AppRulesBridge.request(
            "addRule",
            mapOf("packageName" to packageName, "kind" to kind, "pattern" to pattern),
        ).getOrNull() ?: return false
        return result["ok"] == true
    }

    override suspend fun toggleRule(
        packageName: String,
        kind: String,
        id: Long,
        enabled: Boolean,
    ) {
        AppRulesBridge.request(
            "toggleRule",
            mapOf(
                "packageName" to packageName,
                "kind" to kind,
                "id" to id,
                "enabled" to enabled,
            ),
        )
    }

    override suspend fun deleteRule(packageName: String, kind: String, id: Long) {
        AppRulesBridge.request(
            "deleteRule",
            mapOf("packageName" to packageName, "kind" to kind, "id" to id),
        )
    }

    override suspend fun setFullBlock(packageName: String, enabled: Boolean): Boolean {
        val result = AppRulesBridge.request(
            "setFullBlock",
            mapOf("packageName" to packageName, "enabled" to enabled),
        ).getOrNull() ?: return false
        return result["fullBlock"] == true
    }

    private fun parseRules(raw: Any?, defaultKind: String): List<AppScopedRule> {
        val list = raw as? List<*> ?: return emptyList()
        return list.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val pattern = map["pattern"] as? String ?: return@mapNotNull null
            AppScopedRule(
                id = (map["id"] as? Number)?.toLong() ?: 0L,
                pattern = pattern,
                kind = (map["kind"] as? String)?.takeIf { it.isNotEmpty() } ?: defaultKind,
                important = map["important"] == true,
                enabled = map["enabled"] != false,
            )
        }
    }
}
