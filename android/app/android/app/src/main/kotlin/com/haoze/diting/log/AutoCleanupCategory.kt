package com.haoze.diting.log

internal enum class AutoCleanupCategory(
    val table: String? = null,
    val timeColumn: String? = null,
    val orderColumn: String? = null,
    val dateColumn: Boolean = false,
    val files: FilesKind = FilesKind.NONE,
) {
    dnsLogs(
        table = "dns_log",
        timeColumn = "timestamp",
        orderColumn = "timestamp",
    ),
    httpLogs(
        table = "http_request_log",
        timeColumn = "timestamp",
        orderColumn = "timestamp",
    ),
    raceLogs(
        table = "dns_race_log",
        timeColumn = "timestamp",
        orderColumn = "timestamp",
    ),
    bootstrapLogs(
        table = "bootstrap_log",
        timeColumn = "timestamp",
        orderColumn = "timestamp",
    ),
    trafficStats(
        table = "app_traffic_daily",
        timeColumn = "date",
        orderColumn = "date",
        dateColumn = true,
    ),
    runtimeLogs(files = FilesKind.RUNTIME),
    crashLogs(files = FilesKind.CRASH),
    dnsCache(
        table = "dns_cache",
        timeColumn = "COALESCE(lastHitAt, createdAt)",
        orderColumn = "COALESCE(lastHitAt, createdAt)",
    );

    enum class FilesKind { NONE, RUNTIME, CRASH }

    val maxRowsLimit: Int
        get() = if (files == FilesKind.NONE) 10_000_000 else 1_000

    companion object {
        fun fromId(id: String?): AutoCleanupCategory? =
            values().firstOrNull { it.name == id }
    }
}
