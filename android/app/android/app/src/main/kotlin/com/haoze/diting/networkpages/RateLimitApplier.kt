package com.haoze.diting.networkpages

import android.content.Context
import com.haoze.diting.dataplane.RuntimeDnsConfig

internal data class NotificationStrings(
    val modeSingle: String,
    val modeSmart: String,
    val modeParallel: String,
    val modeBackup: String,
    val runningModeTemplate: String,
    val runningProviderTemplate: String,
    val stateRunning: String,
)

internal interface RateLimitApplier {
    /** 与原 Flutter 侧 `applyDnsConfigIfRunning` 一致：未运行返回 null，运行中返回错误文案。 */
    fun applyIfRunning(): String?
}

/**
 * 复刻 Flutter 侧 `PowerNotifier.applyDnsConfigIfRunning`：运行中时重新构建 DNS 配置、
 * 刷新通知默认文案，并把新配置热应用到当前模式的数据面。
 */
internal class NativeRateLimitApplier(
    context: Context,
    private val presetProviders: List<PresetProvider>,
    private val presetBootstrap: List<PresetBootstrap>,
    private val notificationStrings: NotificationStrings,
) : RateLimitApplier {
    private val appContext = context.applicationContext

    override fun applyIfRunning(): String? {
        val express = WorkModePrefs.isExpress(appContext)
        if (!WorkModePrefs.isRunning(appContext, express)) return null
        return runCatching {
            val container = WorkModePrefs.datasetContainer(appContext)
            val dataset = appContext.getSharedPreferences(container, Context.MODE_PRIVATE)
            val ui = appContext.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            val packed = DnsConfigPacker(dataset, ui, presetProviders, presetBootstrap).pack()
            val config = DnsConfigNative.buildDocument(packed)
                ?: return@runCatching "无法构建 DNS 配置"
            refreshNotificationText(config, express)
            if (express) {
                RuntimeDnsConfig.applyExpress(appContext, config.document)
            } else {
                RuntimeDnsConfig.applyNormal(appContext, config.document)
            }
        }.getOrElse { error -> error.message ?: error.toString() }
    }

    private fun refreshNotificationText(config: DnsConfigResult, express: Boolean) {
        val text = runningNotificationText(config, notificationStrings)
        val key = if (express) "default_express_text" else "default_running_text"
        appContext.getSharedPreferences(NOTIFICATION_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(key, text)
            .apply()
    }
}

/** 与 Flutter 侧 `defaultRunningNotificationText` 相同的通知文案选择。 */
internal fun runningNotificationText(
    config: DnsConfigResult,
    strings: NotificationStrings,
): String {
    val providers = config.providers
    return when {
        providers.size > 1 -> {
            val modeLabel = when (config.mode) {
                "single" -> strings.modeSingle
                "smart_prediction" -> strings.modeSmart
                "parallel_race" -> strings.modeParallel
                "primary_backup" -> strings.modeBackup
                else -> config.mode
            }
            strings.runningModeTemplate
                .replace("{mode}", modeLabel)
                .replace("{count}", providers.size.toString())
        }
        providers.isNotEmpty() -> strings.runningProviderTemplate
            .replace("{name}", providers.first().name)
        else -> strings.stateRunning
    }
}
