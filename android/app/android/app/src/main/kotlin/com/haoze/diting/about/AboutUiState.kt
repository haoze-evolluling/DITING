package com.haoze.diting.about

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.string
import org.json.JSONArray

internal data class AboutUpdateState(
    val stage: String = "idle",
    val progress: Float = 0f,
    val infoVersion: String? = null,
    val currentVersion: String? = null,
    val error: String? = null,
    val apkPath: String? = null,
) {
    val isBusy: Boolean get() = stage == "checking" || stage == "downloading"
    val infoAvailable: Boolean get() = infoVersion != null

    companion object {
        fun fromMap(map: Map<*, *>?): AboutUpdateState {
            if (map == null) return AboutUpdateState()
            return AboutUpdateState(
                stage = (map["stage"] as? String) ?: "idle",
                progress = (map["progress"] as? Number)?.toFloat() ?: 0f,
                infoVersion = map["infoVersion"] as? String,
                currentVersion = map["currentVersion"] as? String,
                error = map["error"] as? String,
                apkPath = map["apkPath"] as? String,
            )
        }
    }
}

internal data class AboutDisclaimerTerm(
    val title: String,
    val content: String,
)

internal data class AboutUiState(
    val chrome: ComposePageChrome,
    val strings: AboutStrings,
    val version: String,
    val projectRepositoryUrl: String,
    val qqGroupUri: String,
    val sponsorReadmeUrl: String,
    val flClashRepositoryUrl: String,
    val blockAdsRepositoryUrl: String,
    val bettboxRepositoryUrl: String,
    val userAgent: String,
    val initialScreen: String,
    val update: AboutUpdateState,
    val disclaimerTerms: List<AboutDisclaimerTerm>,
) {
    val colors get() = chrome.colors
    val textScale get() = chrome.textScale
    val topInset get() = chrome.topInset
    val listTopPadding get() = chrome.listTopPadding
    val bottomInset get() = chrome.bottomInset
    val fontFamily get() = chrome.fontFamily
    val fontPath get() = chrome.fontPath
    val locale get() = chrome.locale

    companion object {
        fun default(): AboutUiState = AboutUiState(
            chrome = ComposePageChrome.fromPayload(null),
            strings = AboutStrings(),
            version = "",
            projectRepositoryUrl = "https://github.com/haoze-evolluling/DITING",
            qqGroupUri = "mqqapi://card/show_pslcard?src_type=internal&version=1",
            sponsorReadmeUrl = "https://github.com/haoze-evolluling/DITING#sponsorship",
            flClashRepositoryUrl = "https://github.com/concord-net/FlClash",
            blockAdsRepositoryUrl = "https://github.com/pass-with-high-score/blockads-android",
            bettboxRepositoryUrl = "https://github.com/appshubcc/Bettbox",
            userAgent = "DITING-Android",
            initialScreen = "main",
            update = AboutUpdateState(),
            disclaimerTerms = emptyList(),
        )

        fun fromPayload(payload: Map<*, *>?): AboutUiState {
            val fallback = default()
            if (payload == null) return fallback
            val base = fallback.strings
            val strings = AboutStrings(
                titleAbout = payload.string("titleAbout", base.titleAbout),
                titleSponsor = payload.string("titleSponsor", base.titleSponsor),
                titleCredits = payload.string("titleCredits", base.titleCredits),
                titleUpdateSettings = payload.string("titleUpdateSettings", base.titleUpdateSettings),
                titleDisclaimer = payload.string("titleDisclaimer", base.titleDisclaimer),
                titleSponsorList = payload.string("titleSponsorList", base.titleSponsorList),
                appName = payload.string("appName", base.appName),
                tagline = payload.string("tagline", base.tagline),
                aboutMore = payload.string("aboutMore", base.aboutMore),
                aboutProject = payload.string("aboutProject", base.aboutProject),
                aboutJoinQq = payload.string("aboutJoinQq", base.aboutJoinQq),
                qqGroupLabel = payload.string("qqGroupLabel", base.qqGroupLabel),
                aboutSupport = payload.string("aboutSupport", base.aboutSupport),
                hubSponsor = payload.string("hubSponsor", base.hubSponsor),
                aboutSponsorList = payload.string("aboutSponsorList", base.aboutSponsorList),
                aboutCreditsSection = payload.string("aboutCreditsSection", base.aboutCreditsSection),
                aboutCreditsEntry = payload.string("aboutCreditsEntry", base.aboutCreditsEntry),
                aboutLegal = payload.string("aboutLegal", base.aboutLegal),
                aboutDisclaimerEntry = payload.string("aboutDisclaimerEntry", base.aboutDisclaimerEntry),
                aboutCreditsProjects = payload.string("aboutCreditsProjects", base.aboutCreditsProjects),
                aboutCreditsUi = payload.string("aboutCreditsUi", base.aboutCreditsUi),
                aboutCreditsCore = payload.string("aboutCreditsCore", base.aboutCreditsCore),
                aboutCreditsBettbox = payload.string("aboutCreditsBettbox", base.aboutCreditsBettbox),
                aboutUpdateSection = payload.string("aboutUpdateSection", base.aboutUpdateSection),
                aboutAutoUpdate = payload.string("aboutAutoUpdate", base.aboutAutoUpdate),
                aboutAutoUpdateOn = payload.string("aboutAutoUpdateOn", base.aboutAutoUpdateOn),
                aboutAutoUpdateOff = payload.string("aboutAutoUpdateOff", base.aboutAutoUpdateOff),
                aboutChecking = payload.string("aboutChecking", base.aboutChecking),
                aboutCheckUpdate = payload.string("aboutCheckUpdate", base.aboutCheckUpdate),
                aboutDownloading = payload.string("aboutDownloading", base.aboutDownloading),
                aboutInstall = payload.string("aboutInstall", base.aboutInstall),
                aboutDownload = payload.string("aboutDownload", base.aboutDownload),
                aboutCheckingRelease = payload.string("aboutCheckingRelease", base.aboutCheckingRelease),
                aboutUpToDateTemplate = payload.string("aboutUpToDateTemplate", base.aboutUpToDateTemplate),
                versionSuffixTemplate = payload.string("versionSuffixTemplate", base.versionSuffixTemplate),
                foundVersionTemplate = payload.string("foundVersionTemplate", base.foundVersionTemplate),
                currentSuffixTemplate = payload.string("currentSuffixTemplate", base.currentSuffixTemplate),
                aboutNew = payload.string("aboutNew", base.aboutNew),
                aboutNewVersion = payload.string("aboutNewVersion", base.aboutNewVersion),
                updatePackageTemplate = payload.string("updatePackageTemplate", base.updatePackageTemplate),
                linkCopyFallbackTemplate = payload.string("linkCopyFallbackTemplate", base.linkCopyFallbackTemplate),
                aboutInstallerFailed = payload.string("aboutInstallerFailed", base.aboutInstallerFailed),
                genericRetry = payload.string("genericRetry", base.genericRetry),
                sponsorGithub = payload.string("sponsorGithub", base.sponsorGithub),
                sponsorReadme = payload.string("sponsorReadme", base.sponsorReadme),
                sponsorReadmeCopied = payload.string("sponsorReadmeCopied", base.sponsorReadmeCopied),
                sponsorUsage = payload.string("sponsorUsage", base.sponsorUsage),
                sponsorUsageNewFeatures = payload.string("sponsorUsageNewFeatures", base.sponsorUsageNewFeatures),
                sponsorUsageBugs = payload.string("sponsorUsageBugs", base.sponsorUsageBugs),
                sponsorUsageTokens = payload.string("sponsorUsageTokens", base.sponsorUsageTokens),
                sponsorFreeWays = payload.string("sponsorFreeWays", base.sponsorFreeWays),
                sponsorFreeStar = payload.string("sponsorFreeStar", base.sponsorFreeStar),
                sponsorFreeIssue = payload.string("sponsorFreeIssue", base.sponsorFreeIssue),
                sponsorFreePr = payload.string("sponsorFreePr", base.sponsorFreePr),
                sponsorFreeShare = payload.string("sponsorFreeShare", base.sponsorFreeShare),
                sponsorBuyDrink = payload.string("sponsorBuyDrink", base.sponsorBuyDrink),
                sponsorSupportKicker = payload.string("sponsorSupportKicker", base.sponsorSupportKicker),
                sponsorNote = payload.string("sponsorNote", base.sponsorNote),
                sponsorAlipay = payload.string("sponsorAlipay", base.sponsorAlipay),
                sponsorWechat = payload.string("sponsorWechat", base.sponsorWechat),
                sponsorNickname = payload.string("sponsorNickname", base.sponsorNickname),
                sponsorScan = payload.string("sponsorScan", base.sponsorScan),
                sponsorQrCodeTemplate = payload.string("sponsorQrCodeTemplate", base.sponsorQrCodeTemplate),
                sponsorClose = payload.string("sponsorClose", base.sponsorClose),
                sponsorNoteShort = payload.string("sponsorNoteShort", base.sponsorNoteShort),
                disclaimerTerms = payload.string("disclaimerTerms", base.disclaimerTerms),
                disclaimerSource = payload.string("disclaimerSource", base.disclaimerSource),
                disclaimerReadFirst = payload.string("disclaimerReadFirst", base.disclaimerReadFirst),
                disclaimerIntro = payload.string("disclaimerIntro", base.disclaimerIntro),
                disclaimerLawful = payload.string("disclaimerLawful", base.disclaimerLawful),
                disclaimerFirstRun = payload.string("disclaimerFirstRun", base.disclaimerFirstRun),
                disclaimerImmutable = payload.string("disclaimerImmutable", base.disclaimerImmutable),
                agreementMessage = payload.string("agreementMessage", base.agreementMessage),
                recognitionSponsorSection = payload.string(
                    "recognitionSponsorSection",
                    base.recognitionSponsorSection,
                ),
                recognitionUpdated = payload.string("recognitionUpdated", base.recognitionUpdated),
                recognitionRefresh = payload.string("recognitionRefresh", base.recognitionRefresh),
                recognitionSortAsc = payload.string("recognitionSortAsc", base.recognitionSortAsc),
                recognitionSortDesc = payload.string("recognitionSortDesc", base.recognitionSortDesc),
                recognitionEmpty = payload.string("recognitionEmpty", base.recognitionEmpty),
                recognitionLoadFailed = payload.string(
                    "recognitionLoadFailed",
                    base.recognitionLoadFailed,
                ),
                recognitionEmptyBody = payload.string("recognitionEmptyBody", base.recognitionEmptyBody),
                recognitionLoad = payload.string("recognitionLoad", base.recognitionLoad),
                recognitionRetry = payload.string("recognitionRetry", base.recognitionRetry),
                recognitionNoMembers = payload.string(
                    "recognitionNoMembers",
                    base.recognitionNoMembers,
                ),
                recognitionNoMembersBody = payload.string(
                    "recognitionNoMembersBody",
                    base.recognitionNoMembersBody,
                ),
                recognitionRefreshShort = payload.string(
                    "recognitionRefreshShort",
                    base.recognitionRefreshShort,
                ),
                recognitionCached = payload.string("recognitionCached", base.recognitionCached),
                recognitionLastUpdateTemplate = payload.string(
                    "recognitionLastUpdateTemplate",
                    base.recognitionLastUpdateTemplate,
                ),
                recognitionCloudNote = payload.string(
                    "recognitionCloudNote",
                    base.recognitionCloudNote,
                ),
                recognitionGithubInterrupted = payload.string(
                    "recognitionGithubInterrupted",
                    base.recognitionGithubInterrupted,
                ),
                recognitionGithubTimeout = payload.string(
                    "recognitionGithubTimeout",
                    base.recognitionGithubTimeout,
                ),
                recognitionNetworkUnavailable = payload.string(
                    "recognitionNetworkUnavailable",
                    base.recognitionNetworkUnavailable,
                ),
                recognitionInvalidConfigKeptTemplate = payload.string(
                    "recognitionInvalidConfigKeptTemplate",
                    base.recognitionInvalidConfigKeptTemplate,
                ),
                recognitionAvatarTooLarge = payload.string(
                    "recognitionAvatarTooLarge",
                    base.recognitionAvatarTooLarge,
                ),
                recognitionConfigTooLarge = payload.string(
                    "recognitionConfigTooLarge",
                    base.recognitionConfigTooLarge,
                ),
                noticeInfo = payload.string("noticeInfo", base.noticeInfo),
                noticeSuccess = payload.string("noticeSuccess", base.noticeSuccess),
                noticeWarning = payload.string("noticeWarning", base.noticeWarning),
                noticeError = payload.string("noticeError", base.noticeError),
                gotIt = payload.string("gotIt", base.gotIt),
            )
            return fallback.copy(
                chrome = ComposePageChrome.fromPayload(payload),
                strings = strings,
                version = payload.string("version", fallback.version),
                projectRepositoryUrl = payload.string(
                    "projectRepositoryUrl",
                    fallback.projectRepositoryUrl,
                ),
                qqGroupUri = payload.string("qqGroupUri", fallback.qqGroupUri),
                sponsorReadmeUrl = payload.string("sponsorReadmeUrl", fallback.sponsorReadmeUrl),
                flClashRepositoryUrl = payload.string(
                    "flClashRepositoryUrl",
                    fallback.flClashRepositoryUrl,
                ),
                blockAdsRepositoryUrl = payload.string(
                    "blockAdsRepositoryUrl",
                    fallback.blockAdsRepositoryUrl,
                ),
                bettboxRepositoryUrl = payload.string(
                    "bettboxRepositoryUrl",
                    fallback.bettboxRepositoryUrl,
                ),
                userAgent = payload.string("userAgent", fallback.userAgent),
                initialScreen = payload.string("initialScreen", fallback.initialScreen),
                update = AboutUpdateState.fromMap(payload),
                disclaimerTerms = parseDisclaimerTerms(
                    (payload["disclaimerTermsJson"] as? String) ?: "",
                ),
            )
        }
    }
}

internal data class AboutStrings(
    val titleAbout: String = "关于",
    val titleSponsor: String = "赞助",
    val titleCredits: String = "开源项目致谢",
    val titleUpdateSettings: String = "更新设置",
    val titleDisclaimer: String = "免责声明",
    val titleSponsorList: String = "赞助者名单",
    val appName: String = "谛听",
    val tagline: String = "基于 Android VpnService 的本地优先 DNS 加速与流量过滤工具，简单易用，开源无广告。",
    val aboutMore: String = "更多",
    val aboutProject: String = "项目",
    val aboutJoinQq: String = "加入 QQ 群",
    val qqGroupLabel: String = "群号 1078502371",
    val aboutSupport: String = "支持谛听",
    val hubSponsor: String = "赞助",
    val aboutSponsorList: String = "赞助者名单",
    val aboutCreditsSection: String = "开源项目",
    val aboutCreditsEntry: String = "FlClash、BlockAds、Bettbox",
    val aboutLegal: String = "法律与声明",
    val aboutDisclaimerEntry: String = "使用须知与免责声明",
    val aboutCreditsProjects: String = "致谢项目",
    val aboutCreditsUi: String = "界面组件与交互实现复用自该项目",
    val aboutCreditsCore: String = "早期隧道内核魔改自该项目",
    val aboutCreditsBettbox: String = "壁纸、页面背景与滑块等界面实现参考自该项目",
    val aboutUpdateSection: String = "更新",
    val aboutAutoUpdate: String = "自动更新",
    val aboutAutoUpdateOn: String = "应用启动时自动检查新版本",
    val aboutAutoUpdateOff: String = "应用启动时不自动检查，可随时手动检查",
    val aboutChecking: String = "检查中…",
    val aboutCheckUpdate: String = "检查更新",
    val aboutDownloading: String = "下载中…",
    val aboutInstall: String = "安装",
    val aboutDownload: String = "下载",
    val aboutCheckingRelease: String = "正在检查 GitHub Release",
    val aboutUpToDateTemplate: String = "当前已是最新版本{version}",
    val versionSuffixTemplate: String = "（{version}）",
    val foundVersionTemplate: String = "发现 {version}版本",
    val currentSuffixTemplate: String = "（当前 {version}）",
    val aboutNew: String = "新",
    val aboutNewVersion: String = "新版本",
    val updatePackageTemplate: String = "{version} 更新包",
    val linkCopyFallbackTemplate: String = "未能打开浏览器，链接已复制：{url}",
    val aboutInstallerFailed: String = "无法调起系统安装器",
    val genericRetry: String = "操作失败，请稍后重试",
    val sponsorGithub: String = "在 GitHub 查看赞助方式",
    val sponsorReadme: String = "查看 README 中的赞助说明",
    val sponsorReadmeCopied: String = "未能打开浏览器，README 地址已复制",
    val sponsorUsage: String = "你的每一笔支持都会用于",
    val sponsorUsageNewFeatures: String = "持续开发新功能",
    val sponsorUsageBugs: String = "修复 Bug",
    val sponsorUsageTokens: String = "购买词元",
    val sponsorFreeWays: String = "即使不捐赠，也欢迎",
    val sponsorFreeStar: String = "点一个 Star⭐",
    val sponsorFreeIssue: String = "提交 Issue",
    val sponsorFreePr: String = "提交 PR",
    val sponsorFreeShare: String = "分享给更多人",
    val sponsorBuyDrink: String = "请作者喝杯蜜雪 🧋",
    val sponsorSupportKicker: String = "// 支持项目",
    val sponsorNote: String = "如果这个项目帮助到了你，欢迎请作者喝杯蜜雪。付款时请备注昵称，以便同步加入赞助者名单。",
    val sponsorAlipay: String = "支付宝",
    val sponsorWechat: String = "微信支付",
    val sponsorNickname: String = "备注昵称",
    val sponsorScan: String = "扫码赞助",
    val sponsorQrCodeTemplate: String = "{label} 收款码",
    val sponsorClose: String = "关闭",
    val sponsorNoteShort: String = "付款时请备注昵称，以便同步加入赞助者名单。",
    val disclaimerTerms: String = "条款全文",
    val disclaimerSource: String = "正式条款以仓库 NOTICE.md 与随包 LICENSE 为准。",
    val disclaimerReadFirst: String = "使用前请阅读",
    val disclaimerIntro: String = "谛听是一款开源的本地域名解析与流量观测工具。软件本身不提供、不代理、也不转发任何网络接入服务，全部数据都在本机处理。",
    val disclaimerLawful: String = "请在遵守所在地法律法规的前提下使用本软件。将本软件用于任何未经授权的网络环境，后果由使用者自行承担。",
    val disclaimerFirstRun: String = "首次启动时确认的文本",
    val disclaimerImmutable: String = "不可修改",
    val agreementMessage: String = "",
    val recognitionSponsorSection: String = "赞助者",
    val recognitionUpdated: String = "名单已更新",
    val recognitionRefresh: String = "刷新名单",
    val recognitionSortAsc: String = "切换为由早到晚",
    val recognitionSortDesc: String = "切换为由晚到早",
    val recognitionEmpty: String = "暂时没有名单",
    val recognitionLoadFailed: String = "名单加载失败",
    val recognitionEmptyBody: String = "名单由云端下发，点这里拉取一次。",
    val recognitionLoad: String = "加载名单",
    val recognitionRetry: String = "重试",
    val recognitionNoMembers: String = "暂时还没有成员",
    val recognitionNoMembersBody: String = "名单会随云端配置更新，稍后再来看看。",
    val recognitionRefreshShort: String = "刷新",
    val recognitionCached: String = "正在显示本地缓存的名单",
    val recognitionLastUpdateTemplate: String = "上次更新：{time}",
    val recognitionCloudNote: String = "名单由云端下发，进入页面时自动检查更新",
    val recognitionGithubInterrupted: String = "与 GitHub 的连接被中断，请稍后重试",
    val recognitionGithubTimeout: String = "连接 GitHub 超时，请检查网络后重试",
    val recognitionNetworkUnavailable: String = "网络不可用，无法更新名单",
    val recognitionInvalidConfigKeptTemplate: String = "云端名单配置无效（{detail}），已保留本地缓存",
    val recognitionAvatarTooLarge: String = "头像体积超限",
    val recognitionConfigTooLarge: String = "名单配置过大",
    val noticeInfo: String = "提示",
    val noticeSuccess: String = "成功",
    val noticeWarning: String = "警告",
    val noticeError: String = "错误",
    val gotIt: String = "知道了",
)

private fun parseDisclaimerTerms(raw: String): List<AboutDisclaimerTerm> {
    if (raw.isEmpty()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val title = item.optString("title")
                val content = item.optString("content")
                if (title.isNotEmpty() || content.isNotEmpty()) {
                    add(AboutDisclaimerTerm(title = title, content = content))
                }
            }
        }
    }.getOrDefault(emptyList())
}
