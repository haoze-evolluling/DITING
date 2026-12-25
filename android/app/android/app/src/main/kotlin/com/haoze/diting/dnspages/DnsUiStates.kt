package com.haoze.diting.dnspages

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string
import com.haoze.diting.networkpages.PresetBootstrap
import com.haoze.diting.networkpages.PresetProvider
import com.haoze.diting.networkpages.parsePresetBootstrap
import com.haoze.diting.networkpages.parsePresetProviders

internal data class DnsResolutionUiState(
    val chrome: ComposePageChrome,
    val strings: Strings,
    val presetProviders: List<PresetProvider>,
    val presetBootstrap: List<PresetBootstrap>,
    val initialModeId: String?,
) {
    val colors get() = chrome.colors
    val textScale get() = chrome.textScale
    val topInset get() = chrome.topInset
    val listTopPadding get() = chrome.listTopPadding
    val bottomInset get() = chrome.bottomInset
    val fontFamily get() = chrome.fontFamily
    val fontPath get() = chrome.fontPath
    val locale get() = chrome.locale

    data class Strings(
        val title: String = "解析策略",
        val modeTitle: String = "解析模式",
        val modeSingle: String = "单服务商",
        val modeSmart: String = "智能选择",
        val modeParallel: String = "并行竞速",
        val modePrimaryBackup: String = "主备切换",
        val currentSection: String = "当前设置",
        val builtinSection: String = "内置协议",
        val builtinProtocol: String = "内置服务协议",
        val configSection: String = "模式配置",
        val notConfigured: String = "未配置",
        val providerCount: String = "{count} 个服务商",
        val minProviders: String = "至少保留 2 家服务商",
        val singleHint: String = "选择一个服务商作为唯一查询出口。",
        val raceHint: String = "已选 {count} 家服务商，至少需要 2 家。",
        val ready: String = "已就绪",
        val pending: String = "待配置",
        val sectionSingle: String = "查询服务",
        val sectionSmart: String = "候选服务",
        val sectionParallel: String = "同时查询的服务",
        val sectionBackup: String = "依次尝试的服务",
        val noProviders: String = "暂无此协议的服务商",
        val moveUp: String = "上移",
        val moveDown: String = "下移",
        val moduleMore: String = "更多功能",
        val dns64Title: String = "DNS64",
        val notifModeSingle: String = "单一服务",
        val notifModeSmart: String = "智能选择",
        val notifModeParallel: String = "最快响应",
        val notifModeBackup: String = "依次尝试",
        val notifRunningMode: String = "运行中 · [{mode}] {count} 个服务商",
        val notifRunningProvider: String = "运行中 · {name}",
        val stateRunning: String = "运行中",
        val noticeInfo: String = "提示",
        val noticeSuccess: String = "成功",
        val noticeWarning: String = "警告",
        val noticeError: String = "错误",
        val gotIt: String = "知道了",
    )

    fun modeLabel(mode: ResolutionMode): String = when (mode) {
        ResolutionMode.SINGLE -> strings.modeSingle
        ResolutionMode.SMART -> strings.modeSmart
        ResolutionMode.PARALLEL -> strings.modeParallel
        ResolutionMode.PRIMARY_BACKUP -> strings.modePrimaryBackup
    }

    fun sectionTitle(mode: ResolutionMode): String = when (mode) {
        ResolutionMode.SINGLE -> strings.sectionSingle
        ResolutionMode.SMART -> strings.sectionSmart
        ResolutionMode.PARALLEL -> strings.sectionParallel
        ResolutionMode.PRIMARY_BACKUP -> strings.sectionBackup
    }

    companion object {
        fun fromPayload(payload: Map<*, *>?): DnsResolutionUiState {
            val p = payload ?: emptyMap<String, Any?>()
            val s = Strings(
                title = p.string("title", "解析策略"),
                modeTitle = p.string("modeTitle", "解析模式"),
                modeSingle = p.string("modeSingle", "单服务商"),
                modeSmart = p.string("modeSmart", "智能选择"),
                modeParallel = p.string("modeParallel", "并行竞速"),
                modePrimaryBackup = p.string("modePrimaryBackup", "主备切换"),
                currentSection = p.string("currentSection", "当前设置"),
                builtinSection = p.string("builtinSection", "内置协议"),
                builtinProtocol = p.string("builtinProtocol", "内置服务协议"),
                configSection = p.string("configSection", "模式配置"),
                notConfigured = p.string("notConfigured", "未配置"),
                providerCount = p.string("providerCount", "{count} 个服务商"),
                minProviders = p.string("minProviders", "至少保留 2 家服务商"),
                singleHint = p.string("singleHint", "选择一个服务商作为唯一查询出口。"),
                raceHint = p.string("raceHint", "已选 {count} 家服务商，至少需要 2 家。"),
                ready = p.string("ready", "已就绪"),
                pending = p.string("pending", "待配置"),
                sectionSingle = p.string("sectionSingle", "查询服务"),
                sectionSmart = p.string("sectionSmart", "候选服务"),
                sectionParallel = p.string("sectionParallel", "同时查询的服务"),
                sectionBackup = p.string("sectionBackup", "依次尝试的服务"),
                noProviders = p.string("noProviders", "暂无此协议的服务商"),
                moveUp = p.string("moveUp", "上移"),
                moveDown = p.string("moveDown", "下移"),
                moduleMore = p.string("moduleMore", "更多功能"),
                dns64Title = p.string("dns64Title", "DNS64"),
                notifModeSingle = p.string("notifModeSingle", "单一服务"),
                notifModeSmart = p.string("notifModeSmart", "智能选择"),
                notifModeParallel = p.string("notifModeParallel", "最快响应"),
                notifModeBackup = p.string("notifModeBackup", "依次尝试"),
                notifRunningMode = p.string("notifRunningMode", "运行中 · [{mode}] {count} 个服务商"),
                notifRunningProvider = p.string("notifRunningProvider", "运行中 · {name}"),
                stateRunning = p.string("stateRunning", "运行中"),
                noticeInfo = p.string("noticeInfo", "提示"),
                noticeSuccess = p.string("noticeSuccess", "成功"),
                noticeWarning = p.string("noticeWarning", "警告"),
                noticeError = p.string("noticeError", "错误"),
                gotIt = p.string("gotIt", "知道了"),
            )
            return DnsResolutionUiState(
                chrome = ComposePageChrome.fromPayload(p),
                strings = s,
                presetProviders = parsePresetProviders(p["presetProviders"] as? String),
                presetBootstrap = parsePresetBootstrap(p["presetBootstrap"] as? String),
                initialModeId = (p["modeId"] as? String)?.takeIf { it.isNotEmpty() },
            )
        }
    }
}

internal data class DnsCacheUiState(
    val chrome: ComposePageChrome,
    val strings: Strings,
) {
    val colors get() = chrome.colors
    val textScale get() = chrome.textScale
    val topInset get() = chrome.topInset
    val listTopPadding get() = chrome.listTopPadding
    val bottomInset get() = chrome.bottomInset
    val fontFamily get() = chrome.fontFamily
    val fontPath get() = chrome.fontPath
    val locale get() = chrome.locale

    data class Strings(
        val title: String = "缓存设置",
        val section: String = "缓存",
        val localDns: String = "本地 DNS 缓存",
        val presetSection: String = "缓存档位",
        val conservativeName: String = "保守",
        val conservativeSummary: String = "缓存时间为上游 TTL 的一半",
        val standardName: String = "标准",
        val standardSummary: String = "与上游 TTL 保持一致",
        val aggressiveName: String = "激进",
        val aggressiveSummary: String = "缓存时间为上游 TTL 的两倍",
        val customName: String = "自定义",
        val customSummary: String = "手动设置缓存时长倍率",
        val multiplier: String = "{value}×",
        val example: String = "上游 {upstream} 秒 → 缓存 {cached} 秒",
        val recommended: String = "推荐",
        val customScaleLabel: String = "TTL 倍率",
        val customScaleHint: String = "0.1×–5×，步进 0.1×",
    )

    fun tierName(tier: CacheTier): String = when (tier) {
        CacheTier.CONSERVATIVE -> strings.conservativeName
        CacheTier.STANDARD -> strings.standardName
        CacheTier.AGGRESSIVE -> strings.aggressiveName
        CacheTier.CUSTOM -> strings.customName
    }

    fun tierSummary(tier: CacheTier): String = when (tier) {
        CacheTier.CONSERVATIVE -> strings.conservativeSummary
        CacheTier.STANDARD -> strings.standardSummary
        CacheTier.AGGRESSIVE -> strings.aggressiveSummary
        CacheTier.CUSTOM -> strings.customSummary
    }

    fun multiplierText(percent: Int): String =
        strings.multiplier.replace("{value}", CachePolicy.formatScale(percent))

    fun exampleText(scalePercent: Int): String {
        val cached = CachePolicy.effectiveTtl(CachePolicy.SAMPLE_UPSTREAM_SECONDS, scalePercent)
        return strings.example
            .replace("{upstream}", CachePolicy.SAMPLE_UPSTREAM_SECONDS.toString())
            .replace("{cached}", cached.toString())
    }

    fun policySummary(policy: CachePolicy): String =
        "${tierName(policy.tier)} · ${multiplierText(policy.scalePercent)}"

    companion object {
        fun fromPayload(payload: Map<*, *>?): DnsCacheUiState {
            val p = payload ?: emptyMap<String, Any?>()
            val s = Strings(
                title = p.string("title", "缓存设置"),
                section = p.string("section", "缓存"),
                localDns = p.string("localDns", "本地 DNS 缓存"),
                presetSection = p.string("presetSection", "缓存档位"),
                conservativeName = p.string("conservativeName", "保守"),
                conservativeSummary = p.string("conservativeSummary", "缓存时间为上游 TTL 的一半"),
                standardName = p.string("standardName", "标准"),
                standardSummary = p.string("standardSummary", "与上游 TTL 保持一致"),
                aggressiveName = p.string("aggressiveName", "激进"),
                aggressiveSummary = p.string("aggressiveSummary", "缓存时间为上游 TTL 的两倍"),
                customName = p.string("customName", "自定义"),
                customSummary = p.string("customSummary", "手动设置缓存时长倍率"),
                multiplier = p.string("multiplier", "{value}×"),
                example = p.string("example", "上游 {upstream} 秒 → 缓存 {cached} 秒"),
                recommended = p.string("recommended", "推荐"),
                customScaleLabel = p.string("customScaleLabel", "TTL 倍率"),
                customScaleHint = p.string("customScaleHint", "0.1×–5×，步进 0.1×"),
            )
            return DnsCacheUiState(
                chrome = ComposePageChrome.fromPayload(p),
                strings = s,
            )
        }
    }
}

internal data class ProviderVisibilityUiState(
    val chrome: ComposePageChrome,
    val strings: Strings,
    val presetProviders: List<PresetProvider>,
) {
    val colors get() = chrome.colors
    val textScale get() = chrome.textScale
    val topInset get() = chrome.topInset
    val listTopPadding get() = chrome.listTopPadding
    val bottomInset get() = chrome.bottomInset
    val fontFamily get() = chrome.fontFamily
    val fontPath get() = chrome.fontPath
    val locale get() = chrome.locale

    data class Strings(
        val title: String = "服务显示",
        val protocol: String = "{protocol} 服务",
        val all: String = "全部 {protocol} 服务",
        val none: String = "不显示该类型的服务",
        val allOn: String = "显示该类型的全部服务",
        val count: String = "已选择 {count} 个服务",
    )

    companion object {
        fun fromPayload(payload: Map<*, *>?): ProviderVisibilityUiState {
            val p = payload ?: emptyMap<String, Any?>()
            val s = Strings(
                title = p.string("title", "服务显示"),
                protocol = p.string("protocol", "{protocol} 服务"),
                all = p.string("all", "全部 {protocol} 服务"),
                none = p.string("none", "不显示该类型的服务"),
                allOn = p.string("allOn", "显示该类型的全部服务"),
                count = p.string("count", "已选择 {count} 个服务"),
            )
            return ProviderVisibilityUiState(
                chrome = ComposePageChrome.fromPayload(p),
                strings = s,
                presetProviders = parsePresetProviders(p["presetProviders"] as? String),
            )
        }
    }
}
