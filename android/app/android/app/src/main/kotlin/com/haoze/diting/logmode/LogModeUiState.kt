package com.haoze.diting.logmode

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string
import com.haoze.diting.log.AutoCleanupCategory
import com.haoze.diting.log.AutoCleanupPolicy

internal data class LogModeUiState(
    val chrome: ComposePageChrome,
    val screen: String,
    val categoryId: String,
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
        val title: String = "日志模式",
        val dnsLogs: String = "DNS 请求日志",
        val overlay: String = "悬浮窗",
        val overlayLogs: String = "悬浮窗日志",
        val cleanup: String = "自动清理",
        val autoCleanup: String = "自动清理设置",
        val modeAll: String = "记录全部",
        val modeBlocked: String = "仅拦截与错误",
        val modeOff: String = "关闭日志",
        val sizeTitle: String = "面板大小",
        val sizeSmall: String = "小",
        val sizeMedium: String = "中",
        val sizeLarge: String = "大",
        val opacity: String = "面板不透明度",
        val permissionTitle: String = "悬浮窗权限",
        val permissionGranted: String = "已授予",
        val permissionMissing: String = "未授予，点按前往系统设置开启",
        val autoTitle: String = "自动清理",
        val categoriesSection: String = "数据类别",
        val disabled: String = "已关闭",
        val everyDay: String = "每天",
        val cycle: String = "每 {days} 天",
        val cycleTitle: String = "清理周期",
        val time: String = "清理时间",
        val policy: String = "清理策略",
        val enabled: String = "启用自动清理",
        val useDays: String = "按保留天数清理",
        val keepDays: String = "保留天数",
        val daysUnit: String = "天",
        val useMaxRows: String = "按记录数量上限清理",
        val useMaxFiles: String = "按文件数量上限清理",
        val maxRows: String = "最多保留记录",
        val maxFiles: String = "最多保留文件",
        val rowsUnit: String = "条",
        val filesUnit: String = "个",
        val policyDays: String = "删除 {days} 天前的记录",
        val policyDaysFiles: String = "删除 {days} 天前的文件",
        val policyRows: String = "最多 {count} 条",
        val policyFiles: String = "最多 {count} 个文件",
        val summary: String = "{schedule} · {policy}",
        val policyRequired: String = "至少开启一种清理条件",
        val range: String = "请输入 {min}–{max} 之间的数字",
        val fileNote: String = "日志模式关闭时不会写入新记录，但已有记录仍会按这里的策略清理。",
        val interval: String = "清理间隔",
        val categoryDnsLogs: String = "DNS 请求日志",
        val categoryHttpLogs: String = "HTTP 请求日志",
        val categoryRaceLogs: String = "DNS 竞速日志",
        val categoryBootstrapLogs: String = "引导解析日志",
        val categoryTrafficStats: String = "流量统计",
        val categoryRuntimeLogs: String = "运行日志",
        val categoryCrashLogs: String = "崩溃日志",
        val categoryDnsCache: String = "DNS 缓存",
        val commonConfirm: String = "确定",
        val commonCancel: String = "取消",
    )

    fun logModeLabel(mode: String): String = when (mode) {
        "blocked_and_errors" -> strings.modeBlocked
        "off" -> strings.modeOff
        else -> strings.modeAll
    }

    fun sizeLabel(size: Int): String = when (size) {
        0 -> strings.sizeSmall
        1 -> strings.sizeMedium
        else -> strings.sizeLarge
    }

    fun cycleLabel(days: Int): String =
        if (days == 1) strings.everyDay else strings.cycle.replace("{days}", days.toString())

    fun categoryTitle(category: AutoCleanupCategory): String = when (category) {
        AutoCleanupCategory.dnsLogs -> strings.categoryDnsLogs
        AutoCleanupCategory.httpLogs -> strings.categoryHttpLogs
        AutoCleanupCategory.raceLogs -> strings.categoryRaceLogs
        AutoCleanupCategory.bootstrapLogs -> strings.categoryBootstrapLogs
        AutoCleanupCategory.trafficStats -> strings.categoryTrafficStats
        AutoCleanupCategory.runtimeLogs -> strings.categoryRuntimeLogs
        AutoCleanupCategory.crashLogs -> strings.categoryCrashLogs
        AutoCleanupCategory.dnsCache -> strings.categoryDnsCache
    }

    fun retentionPolicy(category: AutoCleanupCategory, days: Int): String =
        if (category.isFileBased) {
            strings.policyDaysFiles.replace("{days}", days.toString())
        } else {
            strings.policyDays.replace("{days}", days.toString())
        }

    fun maxRowsPolicy(category: AutoCleanupCategory, count: Int): String =
        if (category.isFileBased) {
            strings.policyFiles.replace("{count}", count.toString())
        } else {
            strings.policyRows.replace("{count}", count.toString())
        }

    fun maxRowsToggleLabel(category: AutoCleanupCategory): String =
        if (category.isFileBased) strings.useMaxFiles else strings.useMaxRows

    fun maxRowsLabel(category: AutoCleanupCategory): String =
        if (category.isFileBased) strings.maxFiles else strings.maxRows

    fun unitLabel(category: AutoCleanupCategory): String =
        if (category.isFileBased) strings.filesUnit else strings.rowsUnit

    fun policySummary(category: AutoCleanupCategory, policy: AutoCleanupPolicy): String {
        if (!policy.enabled) return strings.disabled
        val schedule = "${cycleLabel(policy.intervalDays)} ${autoCleanupClock(policy.timeMinutes)}"
        val parts = buildList {
            if (policy.useDays) add(retentionPolicy(category, policy.keepDays))
            if (policy.useMaxRows) add(maxRowsPolicy(category, policy.maxRows))
        }
        if (parts.isEmpty()) return strings.policyRequired
        return strings.summary
            .replace("{schedule}", schedule)
            .replace("{policy}", parts.joinToString(" · "))
    }

    fun rangeError(min: Int, max: Int): String =
        strings.range.replace("{min}", min.toString()).replace("{max}", max.toString())

    companion object {
        fun fromPayload(payload: Map<*, *>?): LogModeUiState {
            val p = payload ?: emptyMap<String, Any?>()
            val raw = p["strings"] as? Map<*, *> ?: emptyMap<String, Any?>()
            val defaults = Strings()
            val s = Strings(
                title = raw.string("title", defaults.title),
                dnsLogs = raw.string("dnsLogs", defaults.dnsLogs),
                overlay = raw.string("overlay", defaults.overlay),
                overlayLogs = raw.string("overlayLogs", defaults.overlayLogs),
                cleanup = raw.string("cleanup", defaults.cleanup),
                autoCleanup = raw.string("autoCleanup", defaults.autoCleanup),
                modeAll = raw.string("modeAll", defaults.modeAll),
                modeBlocked = raw.string("modeBlocked", defaults.modeBlocked),
                modeOff = raw.string("modeOff", defaults.modeOff),
                sizeTitle = raw.string("sizeTitle", defaults.sizeTitle),
                sizeSmall = raw.string("sizeSmall", defaults.sizeSmall),
                sizeMedium = raw.string("sizeMedium", defaults.sizeMedium),
                sizeLarge = raw.string("sizeLarge", defaults.sizeLarge),
                opacity = raw.string("opacity", defaults.opacity),
                permissionTitle = raw.string("permissionTitle", defaults.permissionTitle),
                permissionGranted = raw.string("permissionGranted", defaults.permissionGranted),
                permissionMissing = raw.string("permissionMissing", defaults.permissionMissing),
                autoTitle = raw.string("autoTitle", defaults.autoTitle),
                categoriesSection = raw.string("categoriesSection", defaults.categoriesSection),
                disabled = raw.string("disabled", defaults.disabled),
                everyDay = raw.string("everyDay", defaults.everyDay),
                cycle = raw.string("cycle", defaults.cycle),
                cycleTitle = raw.string("cycleTitle", defaults.cycleTitle),
                time = raw.string("time", defaults.time),
                policy = raw.string("policy", defaults.policy),
                enabled = raw.string("enabled", defaults.enabled),
                useDays = raw.string("useDays", defaults.useDays),
                keepDays = raw.string("keepDays", defaults.keepDays),
                daysUnit = raw.string("daysUnit", defaults.daysUnit),
                useMaxRows = raw.string("useMaxRows", defaults.useMaxRows),
                useMaxFiles = raw.string("useMaxFiles", defaults.useMaxFiles),
                maxRows = raw.string("maxRows", defaults.maxRows),
                maxFiles = raw.string("maxFiles", defaults.maxFiles),
                rowsUnit = raw.string("rowsUnit", defaults.rowsUnit),
                filesUnit = raw.string("filesUnit", defaults.filesUnit),
                policyDays = raw.string("policyDays", defaults.policyDays),
                policyDaysFiles = raw.string("policyDaysFiles", defaults.policyDaysFiles),
                policyRows = raw.string("policyRows", defaults.policyRows),
                policyFiles = raw.string("policyFiles", defaults.policyFiles),
                summary = raw.string("summary", defaults.summary),
                policyRequired = raw.string("policyRequired", defaults.policyRequired),
                range = raw.string("range", defaults.range),
                fileNote = raw.string("fileNote", defaults.fileNote),
                interval = raw.string("interval", defaults.interval),
                categoryDnsLogs = raw.string("categoryDnsLogs", defaults.categoryDnsLogs),
                categoryHttpLogs = raw.string("categoryHttpLogs", defaults.categoryHttpLogs),
                categoryRaceLogs = raw.string("categoryRaceLogs", defaults.categoryRaceLogs),
                categoryBootstrapLogs = raw.string("categoryBootstrapLogs", defaults.categoryBootstrapLogs),
                categoryTrafficStats = raw.string("categoryTrafficStats", defaults.categoryTrafficStats),
                categoryRuntimeLogs = raw.string("categoryRuntimeLogs", defaults.categoryRuntimeLogs),
                categoryCrashLogs = raw.string("categoryCrashLogs", defaults.categoryCrashLogs),
                categoryDnsCache = raw.string("categoryDnsCache", defaults.categoryDnsCache),
                commonConfirm = raw.string("commonConfirm", defaults.commonConfirm),
                commonCancel = raw.string("commonCancel", defaults.commonCancel),
            )
            return LogModeUiState(
                chrome = ComposePageChrome.fromPayload(p),
                screen = p.string("screen", "main"),
                categoryId = p.string("categoryId", "dnsLogs"),
                strings = s,
            )
        }
    }
}

internal fun autoCleanupClock(minutes: Int): String {
    val h = (minutes / 60).toString().padStart(2, '0')
    val m = (minutes % 60).toString().padStart(2, '0')
    return "$h:$m"
}
