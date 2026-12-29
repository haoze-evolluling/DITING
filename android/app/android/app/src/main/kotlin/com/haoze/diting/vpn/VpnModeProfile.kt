package com.haoze.diting.vpn

import com.haoze.diting.R
import com.haoze.diting.core.rule.RuleDataset
import com.haoze.diting.express.ExpressVpnService
import com.haoze.diting.normal.DitingVpnService
import com.haoze.diting.platform.NotificationMode

internal class VpnModeProfile(
    val workMode: String,
    val eventDomain: String,
    val dataset: RuleDataset,
    val serviceClass: Class<out FullTunnelVpnService>,
    val runtime: VpnRuntime,
    val channelId: String,
    val channelNameRes: Int,
    val channelDescriptionRes: Int,
    val notificationId: Int,
    val modeTitleRes: Int,
    val notificationMode: NotificationMode,
    val startAction: String,
    val stopAction: String,
    val reloadAction: String,
    val ipv6ModeAction: String,
    val statePrefs: String,
    val settingsPrefs: String,
    val logTag: String,
    val tunnelThreadName: String,
    val teardownThreadName: String,
    val reloadThreadName: String,
    val showSpeedLine: Boolean = true,
    val pauseAction: Boolean = true,
    val dnsOnly: Boolean = false,
) {
    val startConfig = VpnStartConfigStore(runtime.mode, statePrefs)

    companion object {
        val NORMAL = VpnModeProfile(
            workMode = "normal",
            eventDomain = "vpn",
            dataset = RuleDataset.NORMAL,
            serviceClass = DitingVpnService::class.java,
            runtime = VpnRuntime.NORMAL,
            channelId = "diting_vpn",
            channelNameRes = R.string.vpn_channel_name_normal,
            channelDescriptionRes = R.string.vpn_channel_description_normal,
            notificationId = 1001,
            modeTitleRes = R.string.vpn_mode_title_normal,
            notificationMode = NotificationMode.NORMAL,
            startAction = "com.haoze.diting.START_VPN",
            stopAction = "com.haoze.diting.STOP_VPN",
            reloadAction = "com.haoze.diting.RELOAD_RULES",
            ipv6ModeAction = "com.haoze.diting.UPDATE_IPV6_MODE",
            statePrefs = VpnRuntime.NORMAL_PREFS,
            settingsPrefs = VpnRuntime.NORMAL_PREFS,
            logTag = "DitingVpnService",
            tunnelThreadName = "diting-tunnel",
            teardownThreadName = "diting-teardown",
            reloadThreadName = "diting-rule-reload",
        )

        val EXPRESS = VpnModeProfile(
            workMode = "express",
            eventDomain = "express",
            dataset = RuleDataset.EXPRESS,
            serviceClass = ExpressVpnService::class.java,
            runtime = VpnRuntime.EXPRESS,
            channelId = "channel_express",
            channelNameRes = R.string.vpn_channel_name_express,
            channelDescriptionRes = R.string.vpn_channel_description_express,
            notificationId = 2003,
            modeTitleRes = R.string.vpn_mode_title_express,
            notificationMode = NotificationMode.EXPRESS,
            startAction = "com.haoze.diting.express.START_VPN",
            stopAction = "com.haoze.diting.express.STOP_VPN",
            reloadAction = "com.haoze.diting.express.RELOAD_RULES",
            ipv6ModeAction = "com.haoze.diting.express.UPDATE_IPV6_MODE",
            statePrefs = VpnRuntime.EXPRESS_PREFS,
            settingsPrefs = RuleDataset.EXPRESS.prefsName(),
            logTag = "ExpressVpnService",
            tunnelThreadName = "diting-express-tunnel",
            teardownThreadName = "diting-express-teardown",
            reloadThreadName = "diting-express-rule-reload",
            showSpeedLine = false,
            dnsOnly = true,
        )
    }
}
