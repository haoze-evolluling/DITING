package com.haoze.diting.normal

import android.content.Context
import com.haoze.diting.vpn.FullTunnelVpnService
import com.haoze.diting.vpn.VpnModeProfile
import com.haoze.diting.vpn.VpnModeService
import com.haoze.diting.vpn.VpnServiceApi

/** 普通模式（全隧道），与简洁模式共用 [FullTunnelVpnService]。 */
internal class DitingVpnService : FullTunnelVpnService() {
    override fun modeProfile(): VpnModeProfile = VpnModeProfile.NORMAL

    companion object : VpnModeService {
        override val profile: VpnModeProfile get() = VpnModeProfile.NORMAL

        /** 运行中切换 IPv6 模式；未运行时由下一次启动参数生效。 */
        fun requestIpv6ModeUpdate(context: Context, mode: String) =
            VpnServiceApi.requestIpv6Mode(context, profile, mode)
    }
}
