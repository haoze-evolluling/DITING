package com.haoze.diting.homedashboard

import com.haoze.diting.composeshared.ComposeDockDestination
import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string

/** 首页卡片的数据模型，字段与 Flutter 侧 `homePayload` 一一对应。 */
internal sealed interface HomeCardData {
    val kind: String
    val label: String
}

internal data class HomeProviderCard(
    override val kind: String,
    override val label: String,
    val title: String,
    val subtitle: String,
) : HomeCardData

internal data class HomeResolutionOption(val id: String, val label: String)

internal data class HomeResolutionCard(
    override val kind: String,
    override val label: String,
    val title: String,
    val modeLabel: String,
    val description: String,
    val lines: List<String>,
    val selected: String,
    val options: List<HomeResolutionOption>,
) : HomeCardData

internal data class HomeStatusCell(val label: String, val value: String, val hint: String?)

internal data class HomeStatusCard(
    override val kind: String,
    override val label: String,
    val title: String,
    val running: Boolean,
    val chipLabel: String,
    val chipTone: String,
    val uptime: String?,
    val cells: List<HomeStatusCell>,
) : HomeCardData

internal data class HomeSpeedTile(
    val label: String,
    val glyph: Int,
    val color: Int,
    val value: String,
    val unit: String,
    val total: String,
    val values: List<Double>,
)

internal data class HomeSpeedCard(
    override val kind: String,
    override val label: String,
    val title: String,
    val unsupported: Boolean,
    val noChannel: String,
    val tiles: List<HomeSpeedTile>,
) : HomeCardData

internal data class HomeSiteCell(
    val name: String,
    val host: String,
    val glyph: Int?,
    val brandPath: String?,
    val status: String,
    val statusTone: String,
    val dotTone: String,
)

internal data class HomeLatencyCard(
    override val kind: String,
    override val label: String,
    val title: String,
    val chipLabel: String,
    val chipTone: String,
    val probing: Boolean,
    val cells: List<HomeSiteCell>,
    val lastRun: String,
) : HomeCardData

internal data class HomeMemorySegment(val value: Long, val color: Int)

internal data class HomeMemoryLegend(val label: String, val value: String, val color: Int)

internal data class HomeMemoryCard(
    override val kind: String,
    override val label: String,
    val title: String,
    val available: Boolean,
    val pss: String,
    val segments: List<HomeMemorySegment>,
    val legends: List<HomeMemoryLegend>,
) : HomeCardData

internal data class HomeIntranetCard(
    override val kind: String,
    override val label: String,
    val title: String,
    val hasAddress: Boolean,
    val address: String,
    val lanGlyph: Int,
    val lanTitle: String,
    val lanHint: String,
    val interfaceLine: String?,
) : HomeCardData

internal data class HomeAvailableCard(val kind: String, val label: String)

internal data class HomeProviderOption(
    val id: String,
    val name: String,
    val address: String,
    val protocol: String,
    val latency: String?,
)

internal data class HomeProviderSheetStrings(
    val singleTitle: String = "",
    val raceTitle: String = "",
    val searchHint: String = "",
    val noProviders: String = "",
    val noResults: String = "",
    val actions: String = "",
    val manage: String = "",
    val visibility: String = "",
    val done: String = "",
    val minProviders: String = "",
    val raceHint: String = "",
    val ready: String = "",
    val pending: String = "",
)

internal data class HomeProviderSheetData(
    val single: Boolean = true,
    val selectedId: String = "",
    val raceIds: List<String> = emptyList(),
    val protocols: List<String> = emptyList(),
    val providers: List<HomeProviderOption> = emptyList(),
    val manageRoute: String = "",
    val visibilityRoute: String = "",
    val strings: HomeProviderSheetStrings = HomeProviderSheetStrings(),
) {
    val title: String get() = if (single) strings.singleTitle else strings.raceTitle
}

internal data class HomeHeadline(
    val running: Boolean,
    val busy: Boolean,
    val runningLabel: String,
    val stoppedLabel: String,
    val busyLabel: String,
    val poem: String,
    val powerOpacity: Float,
    val poemOpacity: Float,
)

internal data class HomeStrings(
    val editHint: String = "",
    val addCard: String = "",
    val detailTooltip: String = "",
    val uptime: String = "",
    val activeProvider: String = "",
    val notSelected: String = "",
    val todayQueries: String = "",
    val upload: String = "",
    val download: String = "",
    val retest: String = "",
    val allRemovedLabel: String = "",
    val allRemovedDescription: String = "",
    val availableCards: String = "",
    val restoreDefaults: String = "",
    val allCardsAdded: String = "",
    val allCardsAddedDescription: String = "",
    val copy: String = "",
    val copied: String = "",
    val gotIt: String = "",
    val bannerInfo: String = "",
    val bannerSuccess: String = "",
    val bannerWarning: String = "",
    val bannerError: String = "",
)

/** 「首页」的界面快照。 */
internal data class HomeDashboardUiState(
    val chrome: ComposePageChrome,
    val title: String,
    val editTitle: String,
    val editing: Boolean,
    val editTooltip: String,
    val switchTooltip: String,
    val scale: Float,
    val headline: HomeHeadline,
    val cards: List<HomeCardData>,
    val available: List<HomeAvailableCard>,
    val providerSheet: HomeProviderSheetData,
    val dock: List<ComposeDockDestination>,
    val selectedIndex: Int,
    val strings: HomeStrings,
) {
    val colors get() = chrome.colors
    val textScale get() = chrome.textScale

    companion object {
        fun fromPayload(payload: Map<*, *>?): HomeDashboardUiState {
            val map = payload ?: emptyMap<String, Any?>()
            return HomeDashboardUiState(
                chrome = ComposePageChrome.fromPayload(map),
                title = map.string("title", ""),
                editTitle = map.string("editTitle", map.string("title", "")),
                editing = map["editing"] == true,
                editTooltip = map.string("editTooltip", ""),
                switchTooltip = map.string("switchTooltip", ""),
                scale = (map["scale"] as? Number)?.toFloat() ?: 1f,
                headline = headline(map["headline"] as? Map<*, *>),
                cards = cards(map["cards"]),
                available = available(map["available"]),
                providerSheet = providerSheet(map["providerSheet"] as? Map<*, *>),
                dock = dock(map["dock"]),
                selectedIndex = selectedIndex(map["dock"], map["selectedKey"]),
                strings = strings(map["strings"] as? Map<*, *>),
            )
        }

        private fun headline(raw: Map<*, *>?): HomeHeadline {
            val map = raw ?: emptyMap<String, Any?>()
            return HomeHeadline(
                running = map["running"] == true,
                busy = map["busy"] == true,
                runningLabel = map.string("runningLabel", ""),
                stoppedLabel = map.string("stoppedLabel", ""),
                busyLabel = map.string("busyLabel", ""),
                poem = map.string("poem", ""),
                powerOpacity = (map["powerOpacity"] as? Number)?.toFloat() ?: 1f,
                poemOpacity = (map["poemOpacity"] as? Number)?.toFloat() ?: 1f,
            )
        }

        private fun cards(raw: Any?): List<HomeCardData> {
            val list = raw as? List<*> ?: return emptyList()
            return list.mapNotNull { entry ->
                val map = entry as? Map<*, *> ?: return@mapNotNull null
                when (map.string("kind", "")) {
                    "provider" -> HomeProviderCard(
                        kind = "provider",
                        label = map.string("label", ""),
                        title = map.string("title", ""),
                        subtitle = map.string("subtitle", ""),
                    )
                    "resolution" -> HomeResolutionCard(
                        kind = "resolution",
                        label = map.string("label", ""),
                        title = map.string("title", ""),
                        modeLabel = map.string("modeLabel", ""),
                        description = map.string("description", ""),
                        lines = (map["lines"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                        selected = map.string("selected", ""),
                        options = (map["options"] as? List<*>)?.mapNotNull { option ->
                            val item = option as? Map<*, *> ?: return@mapNotNull null
                            HomeResolutionOption(
                                id = item.string("id", ""),
                                label = item.string("label", ""),
                            )
                        } ?: emptyList(),
                    )
                    "status" -> HomeStatusCard(
                        kind = "status",
                        label = map.string("label", ""),
                        title = map.string("title", ""),
                        running = map["running"] == true,
                        chipLabel = map.string("chipLabel", ""),
                        chipTone = map.string("chipTone", "idle"),
                        uptime = (map["uptime"] as? String)?.takeIf { it.isNotEmpty() },
                        cells = (map["cells"] as? List<*>)?.mapNotNull { cell ->
                            val item = cell as? Map<*, *> ?: return@mapNotNull null
                            HomeStatusCell(
                                label = item.string("label", ""),
                                value = item.string("value", ""),
                                hint = (item["hint"] as? String)?.takeIf { it.isNotEmpty() },
                            )
                        } ?: emptyList(),
                    )
                    "networkSpeed" -> HomeSpeedCard(
                        kind = "networkSpeed",
                        label = map.string("label", ""),
                        title = map.string("title", ""),
                        unsupported = map["unsupported"] == true,
                        noChannel = map.string("noChannel", ""),
                        tiles = (map["tiles"] as? List<*>)?.mapNotNull { tile ->
                            val item = tile as? Map<*, *> ?: return@mapNotNull null
                            HomeSpeedTile(
                                label = item.string("label", ""),
                                glyph = (item["glyph"] as? Number)?.toInt() ?: 0,
                                color = (item["color"] as? Number)?.toInt() ?: 0,
                                value = item.string("value", ""),
                                unit = item.string("unit", ""),
                                total = item.string("total", ""),
                                values = (item["values"] as? List<*>)?.mapNotNull {
                                    (it as? Number)?.toDouble()
                                } ?: emptyList(),
                            )
                        } ?: emptyList(),
                    )
                    "siteLatency" -> HomeLatencyCard(
                        kind = "siteLatency",
                        label = map.string("label", ""),
                        title = map.string("title", ""),
                        chipLabel = map.string("chipLabel", ""),
                        chipTone = map.string("chipTone", "idle"),
                        probing = map["probing"] == true,
                        cells = (map["cells"] as? List<*>)?.mapNotNull { cell ->
                            val item = cell as? Map<*, *> ?: return@mapNotNull null
                            HomeSiteCell(
                                name = item.string("name", ""),
                                host = item.string("host", ""),
                                glyph = (item["glyph"] as? Number)?.toInt(),
                                brandPath = (item["brandPath"] as? String)?.takeIf { it.isNotEmpty() },
                                status = item.string("status", ""),
                                statusTone = item.string("statusTone", "muted"),
                                dotTone = item.string("dotTone", "outline"),
                            )
                        } ?: emptyList(),
                        lastRun = map.string("lastRun", ""),
                    )
                    "memoryInfo" -> HomeMemoryCard(
                        kind = "memoryInfo",
                        label = map.string("label", ""),
                        title = map.string("title", ""),
                        available = map["available"] == true,
                        pss = map.string("pss", ""),
                        segments = (map["segments"] as? List<*>)?.mapNotNull { segment ->
                            val item = segment as? Map<*, *> ?: return@mapNotNull null
                            HomeMemorySegment(
                                value = (item["value"] as? Number)?.toLong() ?: 0L,
                                color = (item["color"] as? Number)?.toInt() ?: 0,
                            )
                        } ?: emptyList(),
                        legends = (map["legends"] as? List<*>)?.mapNotNull { legend ->
                            val item = legend as? Map<*, *> ?: return@mapNotNull null
                            HomeMemoryLegend(
                                label = item.string("label", ""),
                                value = item.string("value", ""),
                                color = (item["color"] as? Number)?.toInt() ?: 0,
                            )
                        } ?: emptyList(),
                    )
                    "intranetIp" -> HomeIntranetCard(
                        kind = "intranetIp",
                        label = map.string("label", ""),
                        title = map.string("title", ""),
                        hasAddress = map["hasAddress"] == true,
                        address = map.string("address", ""),
                        lanGlyph = (map["lanGlyph"] as? Number)?.toInt() ?: 0,
                        lanTitle = map.string("lanTitle", ""),
                        lanHint = map.string("lanHint", ""),
                        interfaceLine = (map["interfaceLine"] as? String)?.takeIf { it.isNotEmpty() },
                    )
                    else -> null
                }
            }
        }

        private fun available(raw: Any?): List<HomeAvailableCard> {
            val list = raw as? List<*> ?: return emptyList()
            return list.mapNotNull { entry ->
                val map = entry as? Map<*, *> ?: return@mapNotNull null
                HomeAvailableCard(kind = map.string("kind", ""), label = map.string("label", ""))
            }
        }

        private fun providerSheet(raw: Map<*, *>?): HomeProviderSheetData {
            val map = raw ?: emptyMap<String, Any?>()
            val strings = map["strings"] as? Map<*, *> ?: emptyMap<String, Any?>()
            val routes = map["routes"] as? Map<*, *> ?: emptyMap<String, Any?>()
            return HomeProviderSheetData(
                single = map["single"] != false,
                selectedId = map.string("selectedId", ""),
                raceIds = (map["raceIds"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                protocols = (map["protocols"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                providers = (map["providers"] as? List<*>)?.mapNotNull { entry ->
                    val item = entry as? Map<*, *> ?: return@mapNotNull null
                    HomeProviderOption(
                        id = item.string("id", ""),
                        name = item.string("name", ""),
                        address = item.string("address", ""),
                        protocol = item.string("protocol", ""),
                        latency = (item["latency"] as? String)?.takeIf { it.isNotEmpty() },
                    )
                } ?: emptyList(),
                manageRoute = routes.string("manage", ""),
                visibilityRoute = routes.string("visibility", ""),
                strings = HomeProviderSheetStrings(
                    singleTitle = strings.string("singleTitle", ""),
                    raceTitle = strings.string("raceTitle", ""),
                    searchHint = strings.string("searchHint", ""),
                    noProviders = strings.string("noProviders", ""),
                    noResults = strings.string("noResults", ""),
                    actions = strings.string("actions", ""),
                    manage = strings.string("manage", ""),
                    visibility = strings.string("visibility", ""),
                    done = strings.string("done", ""),
                    minProviders = strings.string("minProviders", ""),
                    raceHint = strings.string("raceHint", ""),
                    ready = strings.string("ready", ""),
                    pending = strings.string("pending", ""),
                ),
            )
        }

        private fun strings(raw: Map<*, *>?): HomeStrings {
            val map = raw ?: emptyMap<String, Any?>()
            return HomeStrings(
                editHint = map.string("editHint", ""),
                addCard = map.string("addCard", ""),
                detailTooltip = map.string("detailTooltip", ""),
                uptime = map.string("uptime", ""),
                activeProvider = map.string("activeProvider", ""),
                notSelected = map.string("notSelected", ""),
                todayQueries = map.string("todayQueries", ""),
                upload = map.string("upload", ""),
                download = map.string("download", ""),
                retest = map.string("retest", ""),
                allRemovedLabel = map.string("allRemovedLabel", ""),
                allRemovedDescription = map.string("allRemovedDescription", ""),
                availableCards = map.string("availableCards", ""),
                restoreDefaults = map.string("restoreDefaults", ""),
                allCardsAdded = map.string("allCardsAdded", ""),
                allCardsAddedDescription = map.string("allCardsAddedDescription", ""),
                copy = map.string("copy", ""),
                copied = map.string("copied", ""),
                gotIt = map.string("gotIt", ""),
                bannerInfo = map.string("bannerInfo", ""),
                bannerSuccess = map.string("bannerSuccess", ""),
                bannerWarning = map.string("bannerWarning", ""),
                bannerError = map.string("bannerError", ""),
            )
        }

        private fun dock(raw: Any?): List<ComposeDockDestination> {
            val list = raw as? List<*> ?: return emptyList()
            return list.mapNotNull { entry ->
                val item = entry as? Map<*, *> ?: return@mapNotNull null
                ComposeDockDestination(
                    key = item.string("key", ""),
                    label = item.string("label", ""),
                    glyph = (item["glyph"] as? Number)?.toInt() ?: 0,
                    filledGlyph = (item["filledGlyph"] as? Number)?.toInt(),
                )
            }
        }

        private fun selectedIndex(rawDock: Any?, selectedKey: Any?): Int {
            val key = selectedKey as? String ?: return -1
            val list = rawDock as? List<*> ?: return -1
            return list.indexOfFirst { entry ->
                (entry as? Map<*, *>)?.string("key", "") == key
            }
        }
    }
}
