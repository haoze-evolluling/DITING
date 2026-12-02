package com.haoze.diting.express

import android.app.Activity
import com.haoze.diting.dataplane.RuntimeDnsConfig
import com.haoze.diting.vpn.VpnBridgeBase
import com.haoze.diting.vpn.VpnModeProfile
import io.flutter.plugin.common.BinaryMessenger

internal class ExpressVpnBridge(
    activity: Activity,
    messenger: BinaryMessenger,
) : VpnBridgeBase(activity, messenger, CHANNEL, REQUEST_PREPARE, VpnModeProfile.EXPRESS) {

    override fun applyDnsConfig(config: String): String? =
        RuntimeDnsConfig.applyExpress(activity, config)

    companion object {
        const val CHANNEL = "com.haoze.diting/express_vpn"
        const val REQUEST_PREPARE = 0x5651
    }
}
