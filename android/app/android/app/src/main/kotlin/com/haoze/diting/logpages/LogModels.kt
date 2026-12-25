package com.haoze.diting.logpages

import com.haoze.diting.composeshared.ComposeDockDestination
import com.haoze.diting.composeshared.ComposePageChrome

internal fun Map<*, *>.strOf(key: String, fallback: String = ""): String =
    this[key] as? String ?: fallback

internal fun Map<*, *>.intOf(key: String, fallback: Int = 0): Int =
    (this[key] as? Number)?.toInt() ?: fallback

internal fun Map<*, *>.floatOf(key: String, fallback: Float = 0f): Float =
    (this[key] as? Number)?.toFloat() ?: fallback

internal fun Map<*, *>.boolOf(key: String, fallback: Boolean = false): Boolean =
    this[key] as? Boolean ?: fallback

private fun Map<*, *>.mapOfKey(key: String): Map<*, *>? = this[key] as? Map<*, *>

private fun Map<*, *>.listOfKey(key: String): List<*>? = this[key] as? List<*>

private fun stringsOf(raw: Any?): Map<String, String> {
    val map = raw as? Map<*, *> ?: return emptyMap()
    val result = HashMap<String, String>(map.size)
    for ((key, value) in map) {
        val name = key as? String ?: continue
        if (value is String) result[name] = value
    }
    return result
}

internal data class LogAvailableCard(val kind: String, val label: String)

internal data class LogIntColor(val value: Int, val color: String)

internal data class LogMetricCellData(val label: String, val value: String, val color: String)

internal data class LogStatsSectionData(
    val title: String,
    val windowLabel: String,
    val windows: List<Pair<String, String>>,
    val selected: String,
    val cells: List<LogMetricCellData>,
    val segments: List<LogIntColor>,
)

internal data class LogRateRowData(val label: String, val value: String, val progress: Float?)

internal data class LogLegendData(val label: String, val value: String, val color: String)

internal data class LogRowData(
    val title: String,
    val subtitle: String,
    val tag: String? = null,
    val tagColor: String? = null,
)

internal sealed interface LogCardData {
    val kind: String
    val label: String
}

internal data class LogHeroCardData(
    override val kind: String,
    override val label: String,
    val title: String,
    val description: String,
) : LogCardData

internal data class LogStatsCardData(
    override val kind: String,
    override val label: String,
    val title: String,
    val recentActivity: String,
    val recentRoute: String,
    val requests: LogStatsSectionData,
    val data: LogStatsSectionData,
) : LogCardData

internal data class LogTrafficMonitorCardData(
    override val kind: String,
    override val label: String,
    val title: String,
    val detailRoute: String,
    val todayLabel: String,
    val todayValue: String,
    val liveLabel: String,
    val liveValue: String,
) : LogCardData

internal data class LogMetricQuadCardData(
    override val kind: String,
    override val label: String,
    val title: String,
    val glyph: Int,
    val cells: List<LogMetricCellData>,
) : LogCardData

internal data class LogPrivacyCardData(
    override val kind: String,
    override val label: String,
    val title: String,
    val chip: String,
    val body: String,
) : LogCardData

internal data class LogPerfCardData(
    override val kind: String,
    override val label: String,
    val title: String,
    val chip: String,
    val rows: List<LogRateRowData>,
) : LogCardData

internal data class LogAiCardData(
    override val kind: String,
    override val label: String,
    val title: String,
    val chip: String,
    val tone: String,
    val headline: String?,
    val body: String?,
    val meta: String,
    val buttonLabel: String,
    val hasReport: Boolean,
) : LogCardData

internal data class LogTrafficStructureCardData(
    override val kind: String,
    override val label: String,
    val title: String,
    val chip: String,
    val total: Int,
    val centerText: String,
    val segments: List<LogIntColor>,
    val legends: List<LogLegendData>,
    val rates: List<LogRateRowData>,
) : LogCardData

internal data class LogListCardData(
    override val kind: String,
    override val label: String,
    val glyph: Int,
    val title: String,
    val emptyText: String,
    val detailRoute: String,
    val rows: List<LogRowData>,
) : LogCardData

/** 「日志仪表盘」页的界面快照。 */
internal data class LogDashboardUiState(
    val chrome: ComposePageChrome,
    val title: String,
    val editTitle: String,
    val editTooltip: String,
    val doneTooltip: String,
    val modeTooltip: String,
    val refreshTooltip: String,
    val detailTooltip: String,
    val editHint: String,
    val cards: List<LogCardData>,
    val available: List<LogAvailableCard>,
    val dock: List<ComposeDockDestination>,
    val selectedIndex: Int,
    val strings: Map<String, String>,
    val standalone: Boolean,
) {
    val colors get() = chrome.colors
    val textScale get() = chrome.textScale

    companion object {
        fun fromPayload(payload: Map<*, *>?): LogDashboardUiState {
            val map = payload ?: emptyMap<String, Any?>()
            val dock = (map.listOfKey("dock") ?: emptyList<Any?>()).mapNotNull { entry ->
                val item = entry as? Map<*, *> ?: return@mapNotNull null
                val key = item.strOf("key")
                if (key.isEmpty()) return@mapNotNull null
                ComposeDockDestination(
                    key = key,
                    label = item.strOf("label"),
                    glyph = item.intOf("glyph"),
                    filledGlyph = (item["filledGlyph"] as? Number)?.toInt(),
                )
            }
            val selectedKey = map.strOf("selectedKey")
            val selectedIndex = dock.indexOfFirst { it.key == selectedKey }
            return LogDashboardUiState(
                chrome = ComposePageChrome.fromPayload(map),
                title = map.strOf("title"),
                editTitle = map.strOf("editTitle", map.strOf("title")),
                editTooltip = map.strOf("editTooltip"),
                doneTooltip = map.strOf("doneTooltip"),
                modeTooltip = map.strOf("modeTooltip"),
                refreshTooltip = map.strOf("refreshTooltip"),
                detailTooltip = map.strOf("detailTooltip"),
                editHint = map.strOf("editHint"),
                cards = (map.listOfKey("cards") ?: emptyList<Any?>()).mapNotNull { cardOf(it as? Map<*, *>) },
                available = (map.listOfKey("available") ?: emptyList<Any?>()).mapNotNull { entry ->
                    val item = entry as? Map<*, *> ?: return@mapNotNull null
                    val kind = item.strOf("kind")
                    if (kind.isEmpty()) return@mapNotNull null
                    LogAvailableCard(kind, item.strOf("label"))
                },
                dock = dock,
                selectedIndex = if (selectedIndex < 0) 0 else selectedIndex,
                strings = stringsOf(map["strings"]),
                standalone = map.boolOf("standalone"),
            )
        }

        private fun cellOf(raw: Any?): LogMetricCellData? {
            val item = raw as? Map<*, *> ?: return null
            return LogMetricCellData(
                label = item.strOf("label"),
                value = item.strOf("value"),
                color = item.strOf("color", "onSurface"),
            )
        }

        private fun segmentsOf(raw: Any?): List<LogIntColor> =
            (raw as? List<*> ?: emptyList<Any?>()).mapNotNull { entry ->
                val item = entry as? Map<*, *> ?: return@mapNotNull null
                LogIntColor(item.intOf("value"), item.strOf("color"))
            }

        private fun statsSectionOf(raw: Any?): LogStatsSectionData {
            val map = raw as? Map<*, *> ?: emptyMap<String, Any?>()
            return LogStatsSectionData(
                title = map.strOf("title"),
                windowLabel = map.strOf("windowLabel"),
                windows = (map.listOfKey("windows") ?: emptyList<Any?>()).mapNotNull { entry ->
                    val item = entry as? Map<*, *> ?: return@mapNotNull null
                    item.strOf("id") to item.strOf("label")
                },
                selected = map.strOf("selected"),
                cells = (map.listOfKey("cells") ?: emptyList<Any?>()).mapNotNull(::cellOf),
                segments = segmentsOf(map["segments"]),
            )
        }

        private fun ratesOf(raw: Any?): List<LogRateRowData> =
            (raw as? List<*> ?: emptyList<Any?>()).mapNotNull { entry ->
                val item = entry as? Map<*, *> ?: return@mapNotNull null
                LogRateRowData(
                    label = item.strOf("label"),
                    value = item.strOf("value"),
                    progress = (item["progress"] as? Number)?.toFloat(),
                )
            }

        private fun cardOf(map: Map<*, *>?): LogCardData? {
            if (map == null) return null
            val kind = map.strOf("kind")
            val label = map.strOf("label")
            return when (kind) {
                "hero" -> LogHeroCardData(
                    kind = kind,
                    label = label,
                    title = map.strOf("title"),
                    description = map.strOf("description"),
                )
                "stats" -> LogStatsCardData(
                    kind = kind,
                    label = label,
                    title = map.strOf("title"),
                    recentActivity = map.strOf("recentActivity"),
                    recentRoute = map.strOf("recentRoute"),
                    requests = statsSectionOf(map["requests"]),
                    data = statsSectionOf(map["data"]),
                )
                "trafficMonitor" -> LogTrafficMonitorCardData(
                    kind = kind,
                    label = label,
                    title = map.strOf("title"),
                    detailRoute = map.strOf("detailRoute"),
                    todayLabel = map.strOf("todayLabel"),
                    todayValue = map.strOf("todayValue"),
                    liveLabel = map.strOf("liveLabel"),
                    liveValue = map.strOf("liveValue"),
                )
                "requestOverview", "filteredHighlight", "offModeMetric" -> LogMetricQuadCardData(
                    kind = kind,
                    label = label,
                    title = map.strOf("title"),
                    glyph = map.intOf("glyph"),
                    cells = (map.listOfKey("cells") ?: emptyList<Any?>()).mapNotNull(::cellOf),
                )
                "privacyMode" -> LogPrivacyCardData(
                    kind = kind,
                    label = label,
                    title = map.strOf("title"),
                    chip = map.strOf("chip"),
                    body = map.strOf("body"),
                )
                "resolutionPerf" -> LogPerfCardData(
                    kind = kind,
                    label = label,
                    title = map.strOf("title"),
                    chip = map.strOf("chip"),
                    rows = ratesOf(map["rows"]),
                )
                "aiInsight" -> LogAiCardData(
                    kind = kind,
                    label = label,
                    title = map.strOf("title"),
                    chip = map.strOf("chip"),
                    tone = map.strOf("tone"),
                    headline = map["headline"] as? String,
                    body = map["body"] as? String,
                    meta = map.strOf("meta"),
                    buttonLabel = map.strOf("buttonLabel"),
                    hasReport = map.boolOf("hasReport"),
                )
                "trafficStructure" -> LogTrafficStructureCardData(
                    kind = kind,
                    label = label,
                    title = map.strOf("title"),
                    chip = map.strOf("chip"),
                    total = map.intOf("total"),
                    centerText = map.strOf("centerText"),
                    segments = segmentsOf(map["segments"]),
                    legends = (map.listOfKey("legends") ?: emptyList<Any?>()).mapNotNull { entry ->
                        val item = entry as? Map<*, *> ?: return@mapNotNull null
                        LogLegendData(
                            item.strOf("label"),
                            item.strOf("value"),
                            item.strOf("color"),
                        )
                    },
                    rates = ratesOf(map["rates"]),
                )
                "recentRequests",
                "recentBlocked",
                "cacheHotspots",
                "raceWinners",
                "bootstrapDns",
                "ruleBlocks" -> LogListCardData(
                    kind = kind,
                    label = label,
                    glyph = map.intOf("glyph"),
                    title = map.strOf("title"),
                    emptyText = map.strOf("emptyText"),
                    detailRoute = map.strOf("detailRoute"),
                    rows = (map.listOfKey("rows") ?: emptyList<Any?>()).mapNotNull { entry ->
                        val item = entry as? Map<*, *> ?: return@mapNotNull null
                        LogRowData(
                            title = item.strOf("title"),
                            subtitle = item.strOf("subtitle"),
                            tag = item["tag"] as? String,
                            tagColor = item["tagColor"] as? String,
                        )
                    },
                )
                else -> null
            }
        }
    }
}

internal data class CacheEntryData(
    val id: String,
    val domain: String,
    val host: String,
    val typeName: String,
    val expiring: Boolean,
    val statusLabel: String,
    val hitTimes: String,
    val rowSubtitle: String,
    val rowLastHit: String,
    val trailingTtl: String,
    val remainingTtlText: String,
    val originalTtlText: String,
    val expiryText: String,
    val hitCountText: String,
    val lastHitText: String,
    val responseSizeText: String,
    val copyLabel: String,
    val copyEnabled: Boolean,
    val blockLabel: String,
    val blockEnabled: Boolean,
    val allowLabel: String,
    val allowEnabled: Boolean,
)

internal data class LogTileData(
    val label: String,
    val value: String,
    val glyph: Int,
    val color: String?,
)

internal data class LogRatioData(
    val label: String,
    val value: String,
    val segments: List<LogIntColor>,
)

internal data class LogStrategyData(
    val label: String,
    val glyph: Int,
    val subtitle: String,
    val trailing: String,
)

internal data class LogWinnerData(
    val rank: Int,
    val name: String,
    val subtitle: String,
    val share: Float,
    val trailing: String,
)

internal data class LogTitleSubtitleTrailing(
    val title: String,
    val subtitle: String,
    val trailing: String,
)

internal data class LogRaceData(
    val hasData: Boolean,
    val note: String,
    val tiles: List<LogTileData>,
    val ratio: LogRatioData?,
    val strategies: List<LogStrategyData>,
    val winners: List<LogWinnerData>,
    val smartSelections: List<LogTitleSubtitleTrailing>,
)

internal data class LogBootstrapData(
    val hasData: Boolean,
    val note: String,
    val tiles: List<LogTileData>,
    val ratio: LogRatioData?,
    val nodes: List<LogTitleSubtitleTrailing>,
)

internal data class LogSubStatsItem(
    val name: String,
    val statusLabel: String,
    val subtitle: String,
    val rate: String,
    val deleted: Boolean,
    val enabled: Boolean,
)

internal data class LogSubStatsData(
    val missingColumn: Boolean,
    val hasData: Boolean,
    val tiles: List<LogTileData>,
    val ratio: LogRatioData?,
    val items: List<LogSubStatsItem>,
)

internal data class LogHitRankingData(
    val empty: Boolean,
    val domains: List<Pair<String, String>>,
    val reasons: List<Pair<String, String>>,
)

/** 日志子页面（缓存表 / 竞速 / Bootstrap / 订阅拦截 / 命中排行）的界面快照。 */
internal data class LogSubpageUiState(
    val chrome: ComposePageChrome,
    val screen: String,
    val title: String,
    val refreshTooltip: String,
    val status: String,
    val errorText: String?,
    val loadingLabel: String,
    val selectedRange: String,
    val strings: Map<String, String>,
    val rangeLabels: Map<String, String>,
    val searchHint: String,
    val clearSearchTooltip: String,
    val cancelLabel: String,
    val showAgent: Boolean,
    val entries: List<CacheEntryData>,
    val race: LogRaceData?,
    val bootstrap: LogBootstrapData?,
    val subStats: LogSubStatsData?,
    val hitRanking: LogHitRankingData?,
) {
    val colors get() = chrome.colors
    val textScale get() = chrome.textScale

    companion object {
        fun fromPayload(payload: Map<*, *>?): LogSubpageUiState {
            val map = payload ?: emptyMap<String, Any?>()
            val strings = stringsOf(map["strings"])
            val rangeMap = map.mapOfKey("strings")?.mapOfKey("rangeLabels")
            val rangeLabels = buildMap {
                if (rangeMap != null) {
                    for ((key, value) in rangeMap) {
                        val name = key as? String ?: continue
                        if (value is String) put(name, value)
                    }
                }
            }
            val data = map.mapOfKey("data")
            return LogSubpageUiState(
                chrome = ComposePageChrome.fromPayload(map),
                screen = map.strOf("screen"),
                title = map.strOf("title"),
                refreshTooltip = map.strOf("refreshTooltip"),
                status = map.strOf("status", "data"),
                errorText = map["errorText"] as? String,
                loadingLabel = map.strOf("loadingLabel"),
                selectedRange = map.strOf("selectedRange"),
                strings = strings,
                rangeLabels = rangeLabels,
                searchHint = map.strOf("searchHint"),
                clearSearchTooltip = map.strOf("clearSearchTooltip"),
                cancelLabel = map.strOf("cancelLabel"),
                showAgent = map.boolOf("showAgent"),
                entries = (map.listOfKey("entries") ?: emptyList<Any?>()).mapNotNull(::cacheEntryOf),
                race = if (data != null && map.strOf("screen") == "race") raceOf(data) else null,
                bootstrap = if (data != null && map.strOf("screen") == "bootstrap") bootstrapOf(data) else null,
                subStats = if (data != null && map.strOf("screen") == "subscriptionStats") subStatsOf(data) else null,
                hitRanking = if (data != null && map.strOf("screen") == "hitRanking") hitRankingOf(data) else null,
            )
        }

        private fun cacheEntryOf(raw: Any?): CacheEntryData? {
            val item = raw as? Map<*, *> ?: return null
            return CacheEntryData(
                id = item.strOf("id"),
                domain = item.strOf("domain"),
                host = item.strOf("host"),
                typeName = item.strOf("typeName"),
                expiring = item.boolOf("expiring"),
                statusLabel = item.strOf("statusLabel"),
                hitTimes = item.strOf("hitTimes"),
                rowSubtitle = item.strOf("rowSubtitle"),
                rowLastHit = item.strOf("rowLastHit"),
                trailingTtl = item.strOf("trailingTtl"),
                remainingTtlText = item.strOf("remainingTtlText"),
                originalTtlText = item.strOf("originalTtlText"),
                expiryText = item.strOf("expiryText"),
                hitCountText = item.strOf("hitCountText"),
                lastHitText = item.strOf("lastHitText"),
                responseSizeText = item.strOf("responseSizeText"),
                copyLabel = item.strOf("copyLabel"),
                copyEnabled = item.boolOf("copyEnabled"),
                blockLabel = item.strOf("blockLabel"),
                blockEnabled = item.boolOf("blockEnabled"),
                allowLabel = item.strOf("allowLabel"),
                allowEnabled = item.boolOf("allowEnabled"),
            )
        }

        private fun tilesOf(raw: Any?): List<LogTileData> =
            (raw as? List<*> ?: emptyList<Any?>()).mapNotNull { entry ->
                val item = entry as? Map<*, *> ?: return@mapNotNull null
                LogTileData(
                    label = item.strOf("label"),
                    value = item.strOf("value"),
                    glyph = item.intOf("glyph"),
                    color = item["color"] as? String,
                )
            }

        private fun ratioOf(raw: Any?): LogRatioData? {
            val map = raw as? Map<*, *> ?: return null
            return LogRatioData(
                label = map.strOf("label"),
                value = map.strOf("value"),
                segments = (map.listOfKey("segments") ?: emptyList<Any?>()).mapNotNull { entry ->
                    val item = entry as? Map<*, *> ?: return@mapNotNull null
                    LogIntColor(item.intOf("value"), item.strOf("color"))
                },
            )
        }

        private fun raceOf(data: Map<*, *>): LogRaceData = LogRaceData(
            hasData = data.boolOf("hasData"),
            note = data.strOf("note"),
            tiles = tilesOf(data["tiles"]),
            ratio = ratioOf(data["ratio"]),
            strategies = (data.listOfKey("strategies") ?: emptyList<Any?>()).mapNotNull { entry ->
                val item = entry as? Map<*, *> ?: return@mapNotNull null
                LogStrategyData(
                    label = item.strOf("label"),
                    glyph = item.intOf("glyph"),
                    subtitle = item.strOf("subtitle"),
                    trailing = item.strOf("trailing"),
                )
            },
            winners = (data.listOfKey("winners") ?: emptyList<Any?>()).mapNotNull { entry ->
                val item = entry as? Map<*, *> ?: return@mapNotNull null
                LogWinnerData(
                    rank = item.intOf("rank"),
                    name = item.strOf("name"),
                    subtitle = item.strOf("subtitle"),
                    share = item.floatOf("share"),
                    trailing = item.strOf("trailing"),
                )
            },
            smartSelections = (data.listOfKey("smartSelections") ?: emptyList<Any?>()).mapNotNull { entry ->
                val item = entry as? Map<*, *> ?: return@mapNotNull null
                LogTitleSubtitleTrailing(
                    title = item.strOf("name"),
                    subtitle = item.strOf("subtitle"),
                    trailing = item.strOf("trailing"),
                )
            },
        )

        private fun bootstrapOf(data: Map<*, *>): LogBootstrapData = LogBootstrapData(
            hasData = data.boolOf("hasData"),
            note = data.strOf("note"),
            tiles = tilesOf(data["tiles"]),
            ratio = ratioOf(data["ratio"]),
            nodes = (data.listOfKey("nodes") ?: emptyList<Any?>()).mapNotNull { entry ->
                val item = entry as? Map<*, *> ?: return@mapNotNull null
                LogTitleSubtitleTrailing(
                    title = item.strOf("title"),
                    subtitle = item.strOf("subtitle"),
                    trailing = item.strOf("trailing"),
                )
            },
        )

        private fun subStatsOf(data: Map<*, *>): LogSubStatsData = LogSubStatsData(
            missingColumn = data.boolOf("missingColumn"),
            hasData = data.boolOf("hasData"),
            tiles = tilesOf(data["tiles"]),
            ratio = ratioOf(data["ratio"]),
            items = (data.listOfKey("items") ?: emptyList<Any?>()).mapNotNull { entry ->
                val item = entry as? Map<*, *> ?: return@mapNotNull null
                LogSubStatsItem(
                    name = item.strOf("name"),
                    statusLabel = item.strOf("statusLabel"),
                    subtitle = item.strOf("subtitle"),
                    rate = item.strOf("rate"),
                    deleted = item.boolOf("deleted"),
                    enabled = item.boolOf("enabled"),
                )
            },
        )

        private fun pairsOf(raw: Any?): List<Pair<String, String>> =
            (raw as? List<*> ?: emptyList<Any?>()).mapNotNull { entry ->
                val item = entry as? Map<*, *> ?: return@mapNotNull null
                item.strOf("label") to item.strOf("count")
            }

        private fun hitRankingOf(data: Map<*, *>): LogHitRankingData = LogHitRankingData(
            empty = data.boolOf("empty"),
            domains = pairsOf(data["domains"]),
            reasons = pairsOf(data["reasons"]),
        )
    }
}
