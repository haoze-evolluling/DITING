package com.haoze.diting.net

import android.content.Context
import com.haoze.diting.control.DataPlaneControl
import com.haoze.diting.engine.TunnelEngine
import com.haoze.diting.express.ExpressVpnService
import com.haoze.diting.normal.DitingVpnService
import com.haoze.diting.vpn.VpnModeProfile

internal object EngineAccess {

    fun current(context: Context? = null): TunnelEngine? {
        val preferred: TunnelEngine? = when (context?.let(DataPlaneControl::workMode)) {
            DataPlaneControl.WORK_MODE_NORMAL ->
                runningEngine(VpnModeProfile.NORMAL)
            DataPlaneControl.WORK_MODE_EXPRESS ->
                runningEngine(VpnModeProfile.EXPRESS)
            else -> null
        }
        return preferred
            ?: runningEngine(VpnModeProfile.NORMAL)
            ?: runningEngine(VpnModeProfile.EXPRESS)
            ?: DitingVpnService.engineForDiagnostics()
            ?: ExpressVpnService.engineForDiagnostics()
    }

    private fun runningEngine(profile: VpnModeProfile): TunnelEngine? =
        profile.runtime.engine?.takeIf { profile.runtime.isRunning }
}
