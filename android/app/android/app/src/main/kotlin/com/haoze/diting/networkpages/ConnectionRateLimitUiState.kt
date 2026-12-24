package com.haoze.diting.networkpages

import com.haoze.diting.composeshared.ComposePageChrome
import com.haoze.diting.composeshared.bool
import com.haoze.diting.composeshared.string

internal data class ConnectionRateLimitUiState(
    val chrome: ComposePageChrome,
    val strings: Strings,
    val presetProviders: List<PresetProvider>,
    val presetBootstrap: List<PresetBootstrap>,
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
        val title: String = "连接限速",
        val sectionSwitch: String = "限速开关",
        val sectionParameters: String = "速率与突发",
        val enable: String = "启用连接限速",
        val rate: String = "每秒请求数",
        val burst: String = "突发上限",
        val notifModeSingle: String = "单一服务",
        val notifModeSmart: String = "智能选择",
        val notifModeParallel: String = "最快响应",
        val notifModeBackup: String = "依次尝试",
        val notifRunningModeTemplate: String = "运行中 · [{mode}] {count} 个服务商",
        val notifRunningProviderTemplate: String = "运行中 · {name}",
        val stateRunning: String = "运行中",
        val noticeError: String = "错误",
        val gotIt: String = "知道了",
    ) {
        fun notificationStrings() = NotificationStrings(
            modeSingle = notifModeSingle,
            modeSmart = notifModeSmart,
            modeParallel = notifModeParallel,
            modeBackup = notifModeBackup,
            runningModeTemplate = notifRunningModeTemplate,
            runningProviderTemplate = notifRunningProviderTemplate,
            stateRunning = stateRunning,
        )
    }

    companion object {
        fun default(): ConnectionRateLimitUiState = ConnectionRateLimitUiState(
            chrome = ComposePageChrome.fromPayload(null),
            strings = Strings(),
            presetProviders = emptyList(),
            presetBootstrap = emptyList(),
        )

        fun fromPayload(payload: Map<*, *>?): ConnectionRateLimitUiState {
            val fallback = default()
            if (payload == null) return fallback
            val base = fallback.strings
            return ConnectionRateLimitUiState(
                chrome = ComposePageChrome.fromPayload(payload),
                strings = Strings(
                    title = payload.string(KEY_TITLE, base.title),
                    sectionSwitch = payload.string(KEY_SECTION_SWITCH, base.sectionSwitch),
                    sectionParameters = payload.string(KEY_SECTION_PARAMETERS, base.sectionParameters),
                    enable = payload.string(KEY_ENABLE, base.enable),
                    rate = payload.string(KEY_RATE, base.rate),
                    burst = payload.string(KEY_BURST, base.burst),
                    notifModeSingle = payload.string(KEY_NOTIF_MODE_SINGLE, base.notifModeSingle),
                    notifModeSmart = payload.string(KEY_NOTIF_MODE_SMART, base.notifModeSmart),
                    notifModeParallel = payload.string(KEY_NOTIF_MODE_PARALLEL, base.notifModeParallel),
                    notifModeBackup = payload.string(KEY_NOTIF_MODE_BACKUP, base.notifModeBackup),
                    notifRunningModeTemplate = payload.string(
                        KEY_NOTIF_RUNNING_MODE_TEMPLATE,
                        base.notifRunningModeTemplate,
                    ),
                    notifRunningProviderTemplate = payload.string(
                        KEY_NOTIF_RUNNING_PROVIDER_TEMPLATE,
                        base.notifRunningProviderTemplate,
                    ),
                    stateRunning = payload.string(KEY_STATE_RUNNING, base.stateRunning),
                    noticeError = payload.string(KEY_NOTICE_ERROR, base.noticeError),
                    gotIt = payload.string(KEY_GOT_IT, base.gotIt),
                ),
                presetProviders = parsePresetProviders(payload[KEY_PRESET_PROVIDERS] as? String),
                presetBootstrap = parsePresetBootstrap(payload[KEY_PRESET_BOOTSTRAP] as? String),
            )
        }

        const val KEY_TITLE = "title"
        const val KEY_SECTION_SWITCH = "sectionSwitch"
        const val KEY_SECTION_PARAMETERS = "sectionParameters"
        const val KEY_ENABLE = "enable"
        const val KEY_RATE = "rate"
        const val KEY_BURST = "burst"
        const val KEY_NOTIF_MODE_SINGLE = "notifModeSingle"
        const val KEY_NOTIF_MODE_SMART = "notifModeSmart"
        const val KEY_NOTIF_MODE_PARALLEL = "notifModeParallel"
        const val KEY_NOTIF_MODE_BACKUP = "notifModeBackup"
        const val KEY_NOTIF_RUNNING_MODE_TEMPLATE = "notifRunningModeTemplate"
        const val KEY_NOTIF_RUNNING_PROVIDER_TEMPLATE = "notifRunningProviderTemplate"
        const val KEY_STATE_RUNNING = "stateRunning"
        const val KEY_PRESET_PROVIDERS = "presetProviders"
        const val KEY_PRESET_BOOTSTRAP = "presetBootstrap"
        const val KEY_NOTICE_ERROR = "noticeError"
        const val KEY_GOT_IT = "gotIt"
    }
}
