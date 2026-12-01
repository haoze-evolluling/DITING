package com.haoze.diting.express

import com.haoze.diting.vpn.FullTunnelVpnService
import com.haoze.diting.vpn.VpnModeProfile
import com.haoze.diting.vpn.VpnModeService

/**
 * 简洁模式（纯 DNS），与普通模式共用 [FullTunnelVpnService]。
 *
 * 只把 DNS 查询路由进 TUN，其余流量直连；规则库、日志库与偏好容器独立存放。
 */
internal class ExpressVpnService : FullTunnelVpnService() {
    override fun modeProfile(): VpnModeProfile = VpnModeProfile.EXPRESS

    companion object : VpnModeService {
        override val profile: VpnModeProfile get() = VpnModeProfile.EXPRESS
    }
}
