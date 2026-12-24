package com.haoze.diting.networkpages

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string

internal data class ConnectionMonitorUiState(
    val chrome: ComposePageChrome,
    val strings: Strings,
) {
    val colors get() = chrome.colors
    val textScale get() = chrome.textScale
    val topInset get() = chrome.topInset
    val listTopPadding get() = chrome.listTopPadding
    val bottomInset get() = chrome.bottomInset
    val showBack get() = chrome.showBack
    val fontFamily get() = chrome.fontFamily
    val fontPath get() = chrome.fontPath
    val locale get() = chrome.locale

    data class Strings(
        val title: String = "连接监控",
        val liveTab: String = "实时连接",
        val insightsTab: String = "应用洞察",
        val refresh: String = "刷新",
        val appsSection: String = "应用",
        val reports: String = "应用报告卡",
        val noDomains: String = "暂无域名",
        val statTemplate: String = "{connections} 连接 · {blocked} 拦截 · {bytes}",
        val statusActive: String = "活跃",
        val statusFailed: String = "已拦截",
        val statusClosed: String = "已结束",
    ) {
        fun stat(connections: Int, blocked: Int, bytes: String): String = statTemplate
            .replace("{connections}", connections.toString())
            .replace("{blocked}", blocked.toString())
            .replace("{bytes}", bytes)
    }

    companion object {
        fun default(): ConnectionMonitorUiState = ConnectionMonitorUiState(
            chrome = ComposePageChrome.fromPayload(null),
            strings = Strings(),
        )

        fun fromPayload(payload: Map<*, *>?): ConnectionMonitorUiState {
            val fallback = default()
            if (payload == null) return fallback
            val base = fallback.strings
            return ConnectionMonitorUiState(
                chrome = ComposePageChrome.fromPayload(payload),
                strings = Strings(
                    title = payload.string(KEY_TITLE, base.title),
                    liveTab = payload.string(KEY_LIVE_TAB, base.liveTab),
                    insightsTab = payload.string(KEY_INSIGHTS_TAB, base.insightsTab),
                    refresh = payload.string(KEY_REFRESH, base.refresh),
                    appsSection = payload.string(KEY_APPS_SECTION, base.appsSection),
                    reports = payload.string(KEY_REPORTS, base.reports),
                    noDomains = payload.string(KEY_NO_DOMAINS, base.noDomains),
                    statTemplate = payload.string(KEY_STAT_TEMPLATE, base.statTemplate),
                    statusActive = payload.string(KEY_STATUS_ACTIVE, base.statusActive),
                    statusFailed = payload.string(KEY_STATUS_FAILED, base.statusFailed),
                    statusClosed = payload.string(KEY_STATUS_CLOSED, base.statusClosed),
                ),
            )
        }

        const val KEY_TITLE = "title"
        const val KEY_LIVE_TAB = "liveTab"
        const val KEY_INSIGHTS_TAB = "insightsTab"
        const val KEY_REFRESH = "refresh"
        const val KEY_APPS_SECTION = "appsSection"
        const val KEY_REPORTS = "reports"
        const val KEY_NO_DOMAINS = "noDomains"
        const val KEY_STAT_TEMPLATE = "statTemplate"
        const val KEY_STATUS_ACTIVE = "statusActive"
        const val KEY_STATUS_FAILED = "statusFailed"
        const val KEY_STATUS_CLOSED = "statusClosed"
    }
}
