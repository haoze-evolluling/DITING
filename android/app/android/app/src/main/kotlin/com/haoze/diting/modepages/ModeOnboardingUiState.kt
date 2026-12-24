package com.haoze.diting.modepages

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.bool
import com.haoze.diting.composeshared.string
import org.json.JSONArray

internal data class OnboardingModeData(
    val key: String,
    val title: String,
    val chosenTitle: String,
    val summary: String,
    val glyphName: String,
    val tips: List<String>,
    val vpnBody: String,
    val hasVpn: Boolean,
)

internal data class ModeOnboardingUiState(
    val chrome: ComposePageChrome,
    val strings: Strings,
    val modes: Map<String, OnboardingModeData>,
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

    fun modeData(key: String): OnboardingModeData =
        modes[key] ?: modes["normal"] ?: OnboardingModeData(
            key = "normal",
            title = "普通模式",
            chosenTitle = "你选择了普通模式",
            summary = "",
            glyphName = "stack2",
            tips = emptyList(),
            vpnBody = "",
            hasVpn = true,
        )

    data class Strings(
        val title: String = "引导",
        val skip: String = "跳过引导",
        val prev: String = "上一步",
        val next: String = "下一步",
        val start: String = "开始使用",
        val changeable: String = "之后还能改",
        val changeableBody: String = "",
        val sharedRules: String = "规则与缓存独立",
        val sharedRulesBody: String = "",
        val exclusive: String = "模式互斥",
        val exclusiveBody: String = "",
        val permNeeded: String = "需要这些权限",
        val permAllLocal: String = "",
        val permGrantedCountTemplate: String = "已授予 {granted} / {total} 项",
        val permVpn: String = "VPN 连接",
        val permRequired: String = "必需",
        val permNotification: String = "通知",
        val permNotificationBody: String = "",
        val permAppList: String = "应用列表",
        val permOptional: String = "可选",
        val permAppListBody: String = "",
        val permBattery: String = "忽略电池优化",
        val permBatteryBody: String = "",
        val permVpnNormalBody: String = "",
        val permVpnExpressBody: String = "",
        val permGrant: String = "去授予",
        val permGranted: String = "已授予",
        val permDenied: String = "未授予",
        val permUnknown: String = "状态未知",
        val permStillDeniedTemplate: String = "{name} 仍未授予，请在系统设置里允许后返回本页",
        val ready: String = "可以开始了",
        val readyBody: String = "",
        val tipIndexTemplate: String = "第 {index} 条",
        val noticeInfo: String = "提示",
        val noticeSuccess: String = "成功",
        val noticeWarning: String = "警告",
        val noticeError: String = "错误",
        val gotIt: String = "知道了",
    )

    companion object {
        fun default(): ModeOnboardingUiState = ModeOnboardingUiState(
            chrome = ComposePageChrome.fromPayload(null),
            strings = Strings(),
            modes = emptyMap(),
        )

        fun fromPayload(payload: Map<*, *>?): ModeOnboardingUiState {
            val fallback = default()
            if (payload == null) return fallback
            val base = fallback.strings
            return ModeOnboardingUiState(
                chrome = ComposePageChrome.fromPayload(payload),
                strings = Strings(
                    title = payload.string(KEY_TITLE, base.title),
                    skip = payload.string(KEY_SKIP, base.skip),
                    prev = payload.string(KEY_PREV, base.prev),
                    next = payload.string(KEY_NEXT, base.next),
                    start = payload.string(KEY_START, base.start),
                    changeable = payload.string(KEY_CHANGEABLE, base.changeable),
                    changeableBody = payload.string(KEY_CHANGEABLE_BODY, base.changeableBody),
                    sharedRules = payload.string(KEY_SHARED_RULES, base.sharedRules),
                    sharedRulesBody = payload.string(KEY_SHARED_RULES_BODY, base.sharedRulesBody),
                    exclusive = payload.string(KEY_EXCLUSIVE, base.exclusive),
                    exclusiveBody = payload.string(KEY_EXCLUSIVE_BODY, base.exclusiveBody),
                    permNeeded = payload.string(KEY_PERM_NEEDED, base.permNeeded),
                    permAllLocal = payload.string(KEY_PERM_ALL_LOCAL, base.permAllLocal),
                    permGrantedCountTemplate = payload.string(
                        KEY_PERM_GRANTED_COUNT_TEMPLATE,
                        base.permGrantedCountTemplate,
                    ),
                    permVpn = payload.string(KEY_PERM_VPN, base.permVpn),
                    permRequired = payload.string(KEY_PERM_REQUIRED, base.permRequired),
                    permNotification = payload.string(KEY_PERM_NOTIFICATION, base.permNotification),
                    permNotificationBody = payload.string(
                        KEY_PERM_NOTIFICATION_BODY,
                        base.permNotificationBody,
                    ),
                    permAppList = payload.string(KEY_PERM_APP_LIST, base.permAppList),
                    permOptional = payload.string(KEY_PERM_OPTIONAL, base.permOptional),
                    permAppListBody = payload.string(KEY_PERM_APP_LIST_BODY, base.permAppListBody),
                    permBattery = payload.string(KEY_PERM_BATTERY, base.permBattery),
                    permBatteryBody = payload.string(KEY_PERM_BATTERY_BODY, base.permBatteryBody),
                    permVpnNormalBody = payload.string(
                        KEY_PERM_VPN_NORMAL_BODY,
                        base.permVpnNormalBody,
                    ),
                    permVpnExpressBody = payload.string(
                        KEY_PERM_VPN_EXPRESS_BODY,
                        base.permVpnExpressBody,
                    ),
                    permGrant = payload.string(KEY_PERM_GRANT, base.permGrant),
                    permGranted = payload.string(KEY_PERM_GRANTED, base.permGranted),
                    permDenied = payload.string(KEY_PERM_DENIED, base.permDenied),
                    permUnknown = payload.string(KEY_PERM_UNKNOWN, base.permUnknown),
                    permStillDeniedTemplate = payload.string(
                        KEY_PERM_STILL_DENIED_TEMPLATE,
                        base.permStillDeniedTemplate,
                    ),
                    ready = payload.string(KEY_READY, base.ready),
                    readyBody = payload.string(KEY_READY_BODY, base.readyBody),
                    tipIndexTemplate = payload.string(KEY_TIP_INDEX_TEMPLATE, base.tipIndexTemplate),
                    noticeInfo = payload.string(KEY_NOTICE_INFO, base.noticeInfo),
                    noticeSuccess = payload.string(KEY_NOTICE_SUCCESS, base.noticeSuccess),
                    noticeWarning = payload.string(KEY_NOTICE_WARNING, base.noticeWarning),
                    noticeError = payload.string(KEY_NOTICE_ERROR, base.noticeError),
                    gotIt = payload.string(KEY_GOT_IT, base.gotIt),
                ),
                modes = parseOnboardingModes(payload[KEY_MODES] as? String),
            )
        }

        const val KEY_TITLE = "title"
        const val KEY_SKIP = "skip"
        const val KEY_PREV = "prev"
        const val KEY_NEXT = "next"
        const val KEY_START = "start"
        const val KEY_CHANGEABLE = "changeable"
        const val KEY_CHANGEABLE_BODY = "changeableBody"
        const val KEY_SHARED_RULES = "sharedRules"
        const val KEY_SHARED_RULES_BODY = "sharedRulesBody"
        const val KEY_EXCLUSIVE = "exclusive"
        const val KEY_EXCLUSIVE_BODY = "exclusiveBody"
        const val KEY_PERM_NEEDED = "permNeeded"
        const val KEY_PERM_ALL_LOCAL = "permAllLocal"
        const val KEY_PERM_GRANTED_COUNT_TEMPLATE = "permGrantedCountTemplate"
        const val KEY_PERM_VPN = "permVpn"
        const val KEY_PERM_REQUIRED = "permRequired"
        const val KEY_PERM_NOTIFICATION = "permNotification"
        const val KEY_PERM_NOTIFICATION_BODY = "permNotificationBody"
        const val KEY_PERM_APP_LIST = "permAppList"
        const val KEY_PERM_OPTIONAL = "permOptional"
        const val KEY_PERM_APP_LIST_BODY = "permAppListBody"
        const val KEY_PERM_BATTERY = "permBattery"
        const val KEY_PERM_BATTERY_BODY = "permBatteryBody"
        const val KEY_PERM_VPN_NORMAL_BODY = "permVpnNormalBody"
        const val KEY_PERM_VPN_EXPRESS_BODY = "permVpnExpressBody"
        const val KEY_PERM_GRANT = "permGrant"
        const val KEY_PERM_GRANTED = "permGranted"
        const val KEY_PERM_DENIED = "permDenied"
        const val KEY_PERM_UNKNOWN = "permUnknown"
        const val KEY_PERM_STILL_DENIED_TEMPLATE = "permStillDeniedTemplate"
        const val KEY_READY = "ready"
        const val KEY_READY_BODY = "readyBody"
        const val KEY_TIP_INDEX_TEMPLATE = "tipIndexTemplate"
        const val KEY_NOTICE_INFO = "noticeInfo"
        const val KEY_NOTICE_SUCCESS = "noticeSuccess"
        const val KEY_NOTICE_WARNING = "noticeWarning"
        const val KEY_NOTICE_ERROR = "noticeError"
        const val KEY_GOT_IT = "gotIt"
        const val KEY_MODES = "modes"
    }
}

internal fun parseOnboardingModes(raw: String?): Map<String, OnboardingModeData> {
    if (raw.isNullOrEmpty()) return emptyMap()
    return runCatching {
        val array = JSONArray(raw)
        buildMap {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val key = item.optString("key")
                if (key.isEmpty()) continue
                val tipsArray = item.optJSONArray("tips") ?: JSONArray()
                val tips = buildList {
                    for (tipIndex in 0 until tipsArray.length()) {
                        val tip = tipsArray.optString(tipIndex)
                        if (tip.isNotEmpty()) add(tip)
                    }
                }
                put(
                    key,
                    OnboardingModeData(
                        key = key,
                        title = item.optString("title"),
                        chosenTitle = item.optString("chosenTitle"),
                        summary = item.optString("summary"),
                        glyphName = item.optString("glyph"),
                        tips = tips,
                        vpnBody = item.optString("vpnBody"),
                        hasVpn = item.optBoolean("hasVpn", true),
                    ),
                )
            }
        }
    }.getOrDefault(emptyMap())
}
