package com.haoze.diting.platform

import java.util.Collections

/** Only cache pure configuration parsing, never counters or preference reads. */
internal class NotificationStatsItemsCache(
    private val parse: (String, Boolean, Boolean) -> List<String>,
) {
    private class Entry(
        val raw: String,
        val hasRaw: Boolean,
        val legacySpeed: Boolean,
        val items: List<String>,
    )

    private var entry: Entry? = null

    @Synchronized
    fun get(raw: String, hasRaw: Boolean, legacySpeed: Boolean): List<String> {
        val cached = entry
        if (cached != null && cached.raw == raw && cached.hasRaw == hasRaw &&
            cached.legacySpeed == legacySpeed
        ) {
            return cached.items
        }
        // A single immutable entry bounds memory and makes sharing safe across readers.
        val items = Collections.unmodifiableList(ArrayList(parse(raw, hasRaw, legacySpeed)))
        entry = Entry(raw, hasRaw, legacySpeed, items)
        return items
    }
}
