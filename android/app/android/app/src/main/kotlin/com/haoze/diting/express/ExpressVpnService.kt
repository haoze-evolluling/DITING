package com.haoze.diting.express

import com.haoze.diting.vpn.FullTunnelVpnService
import com.haoze.diting.vpn.VpnModeProfile
import com.haoze.diting.vpn.VpnModeService

internal class ExpressVpnService : FullTunnelVpnService() {
    override fun modeProfile(): VpnModeProfile = VpnModeProfile.EXPRESS

    companion object : VpnModeService {
        override val profile: VpnModeProfile get() = VpnModeProfile.EXPRESS
    }
}
