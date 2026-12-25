package com.haoze.diting.troubleshooting

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string

internal data class TroubleshootingUiState(
    val chrome: ComposePageChrome,
    val screen: String,
    val initialTab: String,
    val code: String,
    val logKind: String,
    val logName: String,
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
    val zh: Boolean get() = locale?.startsWith("zh", ignoreCase = true) ?: true

    class Strings(private val map: Map<*, *> = emptyMap<String, Any?>()) {
        private fun s(key: String, default: String): String = map.string(key, default)

        val title get() = s("title", "故障排查")
        val tabEvents get() = s("tabEvents", "运行事件")
        val tabCodes get() = s("tabCodes", "错误码")
        val tabLogs get() = s("tabLogs", "日志管理")
        val menuRefresh get() = s("menuRefresh", "刷新")
        val menuExportEvents get() = s("menuExportEvents", "导出当前筛选")
        val menuExportReport get() = s("menuExportReport", "导出诊断报告")
        val menuShareAll get() = s("menuShareAll", "分享全部")
        val menuDownloadAll get() = s("menuDownloadAll", "下载全部")
        val menuClearAll get() = s("menuClearAll", "清空全部")
        val commonCancel get() = s("commonCancel", "取消")
        val commonDelete get() = s("commonDelete", "删除")
        val commonConfirm get() = s("commonConfirm", "确定")
        val gotIt get() = s("gotIt", "知道了")
        val infoTitle get() = s("infoTitle", "提示")
        val successTitle get() = s("successTitle", "成功")
        val warningTitle get() = s("warningTitle", "警告")
        val errorTitle get() = s("errorTitle", "错误")

        val logsShare get() = s("logsShare", "分享")
        val logsShared get() = s("logsShared", "已打开系统分享")
        val logsShareFailed get() = s("logsShareFailed", "分享失败")
        val logsDeleted get() = s("logsDeleted", "已删除该日志")
        val logsDeleteFailed get() = s("logsDeleteFailed", "删除失败")
        val logsDeleteTitle get() = s("logsDeleteTitle", "删除日志")
        val logsDeleteBody get() = s("logsDeleteBody", "确认删除“{name}”吗？该操作不可恢复。")
        val logsClearAllTitle get() = s("logsClearAllTitle", "清空全部日志")
        val logsClearAllBody get() = s("logsClearAllBody", "确认删除全部运行日志与崩溃日志吗？该操作不可恢复。")
        val logsClearedAll get() = s("logsClearedAll", "已清空 {runtime} 个运行日志与 {crash} 份崩溃日志")
        val logsEmpty get() = s("logsEmpty", "当前设备没有日志")
        val logsEmptyBody get() = s("logsEmptyBody", "开启运行日志记录或发生崩溃后，日志会出现在这里。")
        val logsReading get() = s("logsReading", "正在读取日志…")
        val logsAll get() = s("logsAll", "全部日志")
        val logsCount get() = s("logsCount", "共 {count} 个日志文件")
        val logsKindRuntime get() = s("logsKindRuntime", "运行日志")
        val logsKindCrash get() = s("logsKindCrash", "崩溃日志")
        val logsDetailInfo get() = s("logsDetailInfo", "日志信息")
        val logsActions get() = s("logsActions", "文件操作")
        val logsFileName get() = s("logsFileName", "文件名")
        val logsFileType get() = s("logsFileType", "类型")
        val logsFileSize get() = s("logsFileSize", "大小")
        val logsModifiedAt get() = s("logsModifiedAt", "修改时间")
        val logsLogContent get() = s("logsLogContent", "日志内容")
        val logsViewContent get() = s("logsViewContent", "查看日志内容")
        val logsViewContentBody get() = s("logsViewContentBody", "进入下一层查看完整日志")
        val logsEmptyContent get() = s("logsEmptyContent", "无法读取该日志内容")
        val logsTruncated get() = s("logsTruncated", "内容过长，仅显示开头部分")
        val logsDownload get() = s("logsDownload", "下载")
        val logsDownloadAll get() = s("logsDownloadAll", "下载全部")
        val logsDownloadsDir get() = s("logsDownloadsDir", "下载目录")
        val logsDownloaded get() = s("logsDownloaded", "已保存到 {path}")
        val logsDownloadedCount get() = s("logsDownloadedCount", "已保存 {count} 个日志到下载目录")
        val logsDownloadFailed get() = s("logsDownloadFailed", "下载失败")

        val recordLogs get() = s("recordLogs", "记录运行日志")
        val detailMode get() = s("detailMode", "详细模式")
        val readingStatus get() = s("readingStatus", "正在读取抓取状态…")
        val recording get() = s("recording", "正在记录，已占用 {size}，再次点击可关闭")
        val stoppedWithLogs get() = s("stoppedWithLogs", "已关闭，本地已有 {size} 日志可导出")
        val stoppedNoLogs get() = s("stoppedNoLogs", "已关闭，开启后才会记录运行日志")
        val stoppedToast get() = s("stoppedToast", "已停止记录运行日志")
        val startTitle get() = s("startTitle", "开启运行日志抓取")
        val confirmStart get() = s("confirmStart", "确定开启")
        val startBody get() = s(
            "startBody",
            "该功能主要用于协助开发者排查问题，开启后会开始记录软件的运行日志，并持续写入本机存储。\n\n" +
                "抓取期间可能导致功耗升高、存储占用增加，或产生其他未知影响。如非排查问题所需，建议用完即关。\n\n" +
                "日志只保存在本机，关闭后停止记录；导出后你可以自行发送给开发者。",
        )
        val startedToast get() = s("startedToast", "已开始记录运行日志")
        val startFailedToast get() = s("startFailedToast", "无法开启日志抓取，请稍后重试")

        val localDb get() = s("localDb", "本地数据库")
        val writeStatus get() = s("writeStatus", "日志写入状态")
        val readingHealth get() = s("readingHealth", "正在读取写入状态…")
        val healthy get() = s("healthy", "正常，没有日志被丢弃")
        val healthyDetail get() = s("healthyDetail", "正常，没有日志被丢弃（{mode} · {detail}）")
        val dropped get() = s("dropped", "已丢弃 {dropped} 条日志{split}，打开失败 {failed} 次{reason}")
        val overflow get() = s("overflow", "队列溢出")
        val tableMissing get() = s("tableMissing", "表缺失")
        val noDatabase get() = s("noDatabase", "无数据库")
        val closed get() = s("closed", "停止时未写完")
        val captureWarning get() = s(
            "captureWarning",
            "抓取运行日志会持续读写少量文件，可能导致功耗升高、存储占用增加或产生其他未知影响，不需要时请及时关闭。" +
                "导出的文件可发送给开发者，配合问题现象与发生时间能更快定位原因。",
        )

        val eventsRecentTitle get() = s("eventsRecentTitle", "最近运行事件")
        val eventsEmpty get() = s("eventsEmpty", "暂无运行事件")
        val eventsEmptyBody get() = s("eventsEmptyBody", "应用启动、服务或引擎发生异常时会自动记录。")
        val eventsAll get() = s("eventsAll", "全部")
        val eventsWarnPlus get() = s("eventsWarnPlus", "警告及以上")
        val eventsErrorOnly get() = s("eventsErrorOnly", "仅错误")
        val eventsModuleAll get() = s("eventsModuleAll", "全部模块")
        val eventsCount get() = s("eventsCount", "共 {count} 条")
        val eventsAnomaly get() = s("eventsAnomaly", "检测到 {count} 条异常")
        val eventsStatTotal get() = s("eventsStatTotal", "事件总数")
        val eventsStatError get() = s("eventsStatError", "错误")
        val eventsNoMatch get() = s("eventsNoMatch", "没有符合筛选条件的事件")
        val eventsLevel get() = s("eventsLevel", "级别")
        val eventsModule get() = s("eventsModule", "模块")

        val codesSearchHint get() = s("codesSearchHint", "输入错误码或关键词")
        val codesAll get() = s("codesAll", "全部")
        val codesRegistered get() = s("codesRegistered", "已注册")
        val errorRecentTitle get() = s("errorRecentTitle", "近期异常")
        val codesCatalog get() = s("codesCatalog", "错误码目录")
        val codesCount get() = s("codesCount", "共 {count} 个错误码，编码发布后不会复用")
        val codesNoMatch get() = s("codesNoMatch", "没有匹配的错误码")
        val codesNoMatchBody get() = s("codesNoMatchBody", "请检查四位编码，或尝试其他关键词。")
        val detailsTitle get() = s("detailsTitle", "错误详情")
        val codeUnknown get() = s("codeUnknown", "未注册的错误码")
        val codeUnknownBody get() = s("codeUnknownBody", "该编码不存在或来自其他版本，请检查输入或更新应用。")
        val errorCode get() = s("errorCode", "错误码")
        val errorModule get() = s("errorModule", "功能模块")
        val errorReason get() = s("errorReason", "原因标识")
        val errorSeverity get() = s("errorSeverity", "严重级别")
        val errorRetryable get() = s("errorRetryable", "是否可重试")
        val retryableYes get() = s("retryableYes", "可以，处理后重试")
        val retryableNo get() = s("retryableNo", "不建议直接重试")
        val errorMeaning get() = s("errorMeaning", "含义")
        val errorAction get() = s("errorAction", "排查建议")
        val errorActions get() = s("errorActions", "操作")
        val copyCode get() = s("copyCode", "复制错误码")
        val codeCopied get() = s("codeCopied", "错误码已复制")
        val domainDns get() = s("domainDns", "DNS 解析")
        val domainNetwork get() = s("domainNetwork", "网络连接")
        val domainRules get() = s("domainRules", "规则处理")
        val domainDatabase get() = s("domainDatabase", "本地存储")
        val domainSystem get() = s("domainSystem", "系统服务")
        val domainConfig get() = s("domainConfig", "配置与备份")
        val domainAgent get() = s("domainAgent", "AI 分析")
        val domainUpdate get() = s("domainUpdate", "应用更新")
        val domainUi get() = s("domainUi", "应用界面")
        val domainUnknown get() = s("domainUnknown", "未知模块")
        val severityInfo get() = s("severityInfo", "提示")
        val severityWarning get() = s("severityWarning", "警告")
        val severityError get() = s("severityError", "错误")
        val severityFatal get() = s("severityFatal", "严重")

        val reportTitle get() = s("reportTitle", "诊断报告")
        val reportIntro get() = s(
            "reportIntro",
            "报告包含错误码、时间、版本和近期异常索引，不包含原始异常或运行日志。需要时请明确勾选附加日志。",
        )
        val reportDescription get() = s("reportDescription", "问题描述")
        val reportDescriptionHint get() = s("reportDescriptionHint", "可选：发生问题前的操作、复现步骤等")
        val reportIncludeEvents get() = s("reportIncludeEvents", "附加近期运行事件")
        val reportExport get() = s("reportExport", "导出诊断报告")
        val reportExported get() = s("reportExported", "已调起系统分享，请选择保存或发送位置")
        val reportFailed get() = s("reportFailed", "诊断报告导出失败，请稍后重试")

        fun logsCountText(count: Int) = logsCount.replace("{count}", count.toString())
        fun logsDeleteBodyText(name: String) = logsDeleteBody.replace("{name}", name)
        fun logsClearedAllText(runtime: Int, crash: Int) =
            logsClearedAll.replace("{runtime}", runtime.toString()).replace("{crash}", crash.toString())
        fun logsDownloadedText(path: String) = logsDownloaded.replace("{path}", path)
        fun logsDownloadedCountText(count: Int) = logsDownloadedCount.replace("{count}", count.toString())
        fun recordingText(size: String) = recording.replace("{size}", size)
        fun stoppedWithLogsText(size: String) = stoppedWithLogs.replace("{size}", size)
        fun healthyDetailText(mode: String, detail: String) =
            healthyDetail.replace("{mode}", mode).replace("{detail}", detail)
        fun droppedText(droppedCount: Int, split: String, failed: Int, reason: String) =
            dropped.replace("{dropped}", droppedCount.toString())
                .replace("{split}", split)
                .replace("{failed}", failed.toString())
                .replace("{reason}", reason)
        fun eventsCountText(count: Int) = eventsCount.replace("{count}", count.toString())
        fun eventsAnomalyText(count: Int) = eventsAnomaly.replace("{count}", count.toString())
        fun codesCountText(count: Int) = codesCount.replace("{count}", count.toString())

        fun domainLabel(domain: String): String = when (domain) {
            "DN" -> domainDns
            "NW" -> domainNetwork
            "RU" -> domainRules
            "DB" -> domainDatabase
            "SY" -> domainSystem
            "CF" -> domainConfig
            "AI" -> domainAgent
            "UP" -> domainUpdate
            "UI" -> domainUi
            else -> domainUnknown
        }

        fun severityLabel(severity: ErrorSeverity): String = when (severity) {
            ErrorSeverity.INFO -> severityInfo
            ErrorSeverity.WARNING -> severityWarning
            ErrorSeverity.ERROR -> severityError
            ErrorSeverity.FATAL -> severityFatal
        }
    }

    companion object {
        fun fromPayload(payload: Map<*, *>?): TroubleshootingUiState {
            val p = payload ?: emptyMap<String, Any?>()
            val raw = p["strings"] as? Map<*, *> ?: emptyMap<String, Any?>()
            return TroubleshootingUiState(
                chrome = ComposePageChrome.fromPayload(p),
                screen = p.string("screen", "main"),
                initialTab = p.string("initialTab", "issues"),
                code = p.string("code", ""),
                logKind = p.string("logKind", "runtime"),
                logName = p.string("logName", ""),
                strings = Strings(raw),
            )
        }
    }
}
