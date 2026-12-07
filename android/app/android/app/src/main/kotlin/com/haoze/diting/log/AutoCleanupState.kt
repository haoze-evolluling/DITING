package com.haoze.diting.log

import android.content.Context
import org.json.JSONObject

internal data class AutoCleanupEntry(
    val lastRunAtMs: Long,
    val nextRunAtMs: Long,
    val fingerprint: String,
)

internal class AutoCleanupState(
    private val entries: MutableMap<String, AutoCleanupEntry>,
) {
    fun get(category: AutoCleanupCategory): AutoCleanupEntry? =
        entries[category.name]

    fun put(category: AutoCleanupCategory, entry: AutoCleanupEntry) {
        entries[category.name] = entry
    }

    fun remove(category: AutoCleanupCategory) {
        entries.remove(category.name)
    }

    fun save(context: Context) {
        val root = JSONObject()
        for ((id, entry) in entries) {
            root.put(
                id,
                JSONObject()
                    .put("last", entry.lastRunAtMs)
                    .put("next", entry.nextRunAtMs)
                    .put("fp", entry.fingerprint),
            )
        }
        prefs(context).edit()
            .putString(AutoCleanupSettings.STATE_KEY, root.toString())
            .commit()
    }

    companion object {
        fun load(context: Context): AutoCleanupState {
            val raw = prefs(context).getString(AutoCleanupSettings.STATE_KEY, null)
            val entries = LinkedHashMap<String, AutoCleanupEntry>()
            if (!raw.isNullOrBlank()) {
                runCatching {
                    val root = JSONObject(raw)
                    for (id in root.keys()) {
                        val value = root.optJSONObject(id) ?: continue
                        entries[id] = AutoCleanupEntry(
                            lastRunAtMs = value.optLong("last", 0L),
                            nextRunAtMs = value.optLong("next", 0L),
                            fingerprint = value.optString("fp", ""),
                        )
                    }
                }
            }
            return AutoCleanupState(entries)
        }

        private fun prefs(context: Context) = context.getSharedPreferences(
            AutoCleanupSettings.STATE_PREFS,
            Context.MODE_PRIVATE,
        )
    }
}
