package com.haoze.diting

import android.app.Activity
import com.haoze.diting.vpn.VpnModeProfile
import com.haoze.diting.vpn.VpnServiceApi
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

internal class VpnBridge(
    activity: Activity,
    messenger: BinaryMessenger,
) : VpnBridgeBase(activity, messenger, CHANNEL, REQUEST_PREPARE, VpnModeProfile.NORMAL) {

    override fun applyDnsConfig(config: String): String? =
        RuntimeDnsConfig.applyNormal(activity, config)

    override fun handleUpdateIpv6Mode(call: MethodCall, result: MethodChannel.Result) {
        VpnServiceApi.requestIpv6Mode(
            activity,
            profile,
            call.argument<String>("ipv6Mode").orEmpty(),
        )
        result.success(true)
    }

    companion object {
        const val CHANNEL = "com.haoze.diting/vpn"
        const val REQUEST_PREPARE = 0x5650
    }
}
