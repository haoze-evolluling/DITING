package com.haoze.diting.networkpages

import org.json.JSONObject
import java.util.Locale

internal data class FlowRow(
    val protocol: String,
    val srcIp: String,
    val srcPort: Int,
    val dstIp: String,
    val dstPort: Int,
    val uid: Long,
    val packageName: String,
    val domain: String,
    val upBytes: Long,
    val downBytes: Long,
    val status: String,
    val firstSeenMs: Long,
    val lastSeenMs: Long,
    val seq: Long,
) {
    val key: String get() = "$protocol|$srcIp:$srcPort|$dstIp:$dstPort|$uid"

    val appLabel: String get() = when {
        packageName.isNotEmpty() -> packageName
        uid >= 0 -> "uid:$uid"
        else -> "unknown"
    }

    val hostLabel: String get() = if (domain.isNotEmpty()) domain else dstIp
}

internal data class FlowSnapshot(
    val baseSeq: Long,
    val nextSeq: Long,
    val total: Int,
    val truncated: Boolean,
    val rows: List<FlowRow>,
) {
    companion object {
        val EMPTY = FlowSnapshot(0, 0, 0, false, emptyList())

        fun fromJson(text: String?): FlowSnapshot {
            if (text.isNullOrBlank()) return EMPTY
            return runCatching {
                val map = JSONObject(text)
                val sessions = map.optJSONArray("sessions")
                val rows = ArrayList<FlowRow>(sessions?.length() ?: 0)
                if (sessions != null) {
                    for (index in 0 until sessions.length()) {
                        val item = sessions.optJSONObject(index) ?: continue
                        rows.add(
                            FlowRow(
                                protocol = item.optString("protocol"),
                                srcIp = item.optString("srcIp"),
                                srcPort = item.optInt("srcPort"),
                                dstIp = item.optString("dstIp"),
                                dstPort = item.optInt("dstPort"),
                                uid = item.optLong("uid"),
                                packageName = item.optString("package"),
                                domain = item.optString("domain"),
                                upBytes = item.optLong("upBytes"),
                                downBytes = item.optLong("downBytes"),
                                status = item.optString("status", "active").ifEmpty { "active" },
                                firstSeenMs = item.optLong("firstSeenMs"),
                                lastSeenMs = item.optLong("lastSeenMs"),
                                seq = item.optLong("seq"),
                            ),
                        )
                    }
                }
                FlowSnapshot(
                    baseSeq = map.optLong("baseSeq"),
                    nextSeq = map.optLong("nextSeq"),
                    total = map.optInt("total"),
                    truncated = map.optBoolean("truncated"),
                    rows = rows,
                )
            }.getOrDefault(EMPTY)
        }
    }
}

internal data class FlowViewState(
    val rowsMap: Map<String, FlowRow> = emptyMap(),
    val nextSeq: Long = 0,
    val truncated: Boolean = false,
) {
    val rows: List<FlowRow>
        get() = rowsMap.values.sortedByDescending { it.lastSeenMs }
}

internal data class DomainSummary(
    val domain: String,
    val connectionCount: Int,
    val totalBytes: Long,
    val blockedCount: Int,
) {
    val blocked: Boolean get() = blockedCount > 0
}

internal data class AppReport(
    val appLabel: String,
    val connectionCount: Int,
    val blockedCount: Int,
    val upBytes: Long,
    val downBytes: Long,
    val topDomains: List<DomainSummary>,
) {
    val totalBytes: Long get() = upBytes + downBytes
    val hasBlocked: Boolean get() = blockedCount > 0
}

internal data class AppConnectionGroup(
    val appLabel: String,
    val domains: List<DomainSummary>,
)

private fun isBlocked(row: FlowRow): Boolean = row.status == "failed"

private fun byApp(rows: List<FlowRow>): LinkedHashMap<String, MutableList<FlowRow>> {
    val groups = LinkedHashMap<String, MutableList<FlowRow>>()
    for (row in rows) {
        groups.getOrPut(row.appLabel) { mutableListOf() }.add(row)
    }
    return groups
}

private fun domainsOf(rows: List<FlowRow>): List<DomainSummary> {
    val byDomain = LinkedHashMap<String, MutableList<FlowRow>>()
    for (row in rows) {
        byDomain.getOrPut(row.hostLabel) { mutableListOf() }.add(row)
    }
    val summaries = byDomain.map { (domain, items) ->
        DomainSummary(
            domain = domain,
            connectionCount = items.size,
            totalBytes = items.sumOf { it.upBytes + it.downBytes },
            blockedCount = items.count(::isBlocked),
        )
    }
    return summaries.sortedWith(
        compareByDescending<DomainSummary> { it.totalBytes }.thenBy { it.domain },
    )
}

internal fun buildAppReports(rows: List<FlowRow>): List<AppReport> {
    val reports = byApp(rows).map { (appLabel, appRows) ->
        val domains = domainsOf(appRows)
        AppReport(
            appLabel = appLabel,
            connectionCount = appRows.size,
            blockedCount = appRows.count(::isBlocked),
            upBytes = appRows.sumOf { it.upBytes },
            downBytes = appRows.sumOf { it.downBytes },
            topDomains = domains.take(3),
        )
    }
    return reports.sortedWith(
        compareByDescending<AppReport> { it.totalBytes }.thenBy { it.appLabel },
    )
}

internal fun buildConnectionMap(rows: List<FlowRow>): List<AppConnectionGroup> =
    byApp(rows)
        .map { (appLabel, appRows) -> AppConnectionGroup(appLabel, domainsOf(appRows)) }
        .sortedBy { it.appLabel }

internal fun formatFlowBytes(value: Long): String = when {
    value < 1024 -> "${value}B"
    value < 1024 * 1024 -> String.format(Locale.US, "%.1fKB", value / 1024.0)
    else -> String.format(Locale.US, "%.1fMB", value / (1024.0 * 1024.0))
}
