package com.haoze.diting.log

internal enum class AutoCleanupCategory(
    val tables: List<String> = emptyList(),
    val timeColumn: String? = null,
    val orderColumn: String? = null,
    val dateColumn: Boolean = false,
    val files: FilesKind = FilesKind.NONE,
) {
    dnsLogs(
        tables = listOf("dns_log"),
        timeColumn = "timestamp",
        orderColumn = "timestamp",
    ),
    httpLogs(
        tables = listOf("http_request_log"),
        timeColumn = "timestamp",
        orderColumn = "timestamp",
    ),
    raceLogs(
        tables = listOf("dns_race_log"),
        timeColumn = "timestamp",
        orderColumn = "timestamp",
    ),
    bootstrapLogs(
        tables = listOf("bootstrap_log"),
        timeColumn = "timestamp",
        orderColumn = "timestamp",
    ),
    trafficStats(
        tables = listOf("app_traffic_daily", "app_traffic_hourly"),
        timeColumn = "date",
        orderColumn = "date",
        dateColumn = true,
    ),
    runtimeLogs(files = FilesKind.RUNTIME),
    crashLogs(files = FilesKind.CRASH),
    dnsCache(
        tables = listOf("dns_cache"),
        timeColumn = "COALESCE(lastHitAt, createdAt)",
        orderColumn = "COALESCE(lastHitAt, createdAt)",
    );

    enum class FilesKind { NONE, RUNTIME, CRASH }

    val isFileBased: Boolean
        get() = files != FilesKind.NONE

    val maxRowsLimit: Int
        get() = if (files == FilesKind.NONE) 10_000_000 else 1_000

    companion object {
        fun fromId(id: String?): AutoCleanupCategory? =
            values().firstOrNull { it.name == id }
    }
}
