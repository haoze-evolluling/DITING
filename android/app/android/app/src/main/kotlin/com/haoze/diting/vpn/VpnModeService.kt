package com.haoze.diting.vpn

import android.content.Context
import android.content.Intent
import com.haoze.diting.engine.Engine

internal interface VpnModeService {
    val profile: VpnModeProfile

    val isRunning: Boolean get() = profile.runtime.isRunning

    fun status(context: Context): Map<String, Any?> = VpnServiceApi.status(context, profile)

    fun trafficRates(): Map<String, Any?> = VpnServiceApi.trafficRates(profile)

    fun isPersistedRunning(context: Context): Boolean =
        profile.runtime.isPersistedRunning(context)

    fun setPersistedRunning(context: Context, value: Boolean) =
        profile.runtime.setPersistedRunning(context, value)

    fun refreshNotification(context: Context): Boolean =
        VpnServiceApi.refreshNotification(context, profile)

    fun engineForDiagnostics(): Engine? = profile.runtime.engine

    fun startIntent(context: Context, args: TunnelStartArgs): Intent =
        VpnServiceApi.startIntent(context, profile, args)

    fun stopIntent(context: Context): Intent = VpnServiceApi.stopIntent(context, profile)

    fun reloadIntent(context: Context): Intent = VpnServiceApi.reloadIntent(context, profile)

    fun requestReload(context: Context) = VpnServiceApi.requestReload(context, profile)

    fun restoreIntent(context: Context): Intent? = VpnServiceApi.restoreIntent(context, profile)
}
