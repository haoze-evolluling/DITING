package com.haoze.diting.normal

import android.content.Context
import com.haoze.diting.vpn.FullTunnelVpnService
import com.haoze.diting.vpn.VpnModeProfile
import com.haoze.diting.vpn.VpnModeService
import com.haoze.diting.vpn.VpnServiceApi

internal class DitingVpnService : FullTunnelVpnService() {
    override fun modeProfile(): VpnModeProfile = VpnModeProfile.NORMAL

    companion object : VpnModeService {
        override val profile: VpnModeProfile get() = VpnModeProfile.NORMAL

        fun requestIpv6ModeUpdate(context: Context, mode: String) =
            VpnServiceApi.requestIpv6Mode(context, profile, mode)
    }
}
